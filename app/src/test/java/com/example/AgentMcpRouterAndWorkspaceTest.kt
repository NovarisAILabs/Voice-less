package com.example

import com.example.data.mcp.AgentSkillPack
import com.example.data.mcp.AuroraAgentToolRouter
import com.example.data.mcp.AuroraCodingWorkspace
import com.example.data.mcp.AuroraMcpBackendProxyClient
import com.example.data.mcp.AuroraMcpOAuthManager
import com.example.data.mcp.AuroraMcpSecrets
import com.example.data.mcp.EssentialMcpCatalog
import com.example.data.mcp.McpConfigCodec
import com.example.data.mcp.McpConnectionState
import com.example.data.mcp.McpLoadingMode
import com.example.data.mcp.McpOAuthCrypto
import com.example.data.mcp.McpOAuthDiscoveryParser
import com.example.data.mcp.McpSecretCipher
import com.example.data.mcp.McpServerRecord
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.Base64

class AgentMcpRouterAndWorkspaceTest {

    @Test
    fun `dynamic tool router keeps casual chat lean and activates skills on demand`() {
        val casual = AuroraAgentToolRouter.classifyPromptSkills("Hey Aurora, how are you today?")
        assertEquals(setOf(AgentSkillPack.CORE_DOCS), casual)
        assertFalse(AuroraAgentToolRouter.isAgenticPrompt(casual))

        val blender = AuroraAgentToolRouter.classifyPromptSkills("Create a 3D Blender scene with metallic torus and studio lighting")
        assertTrue(blender.contains(AgentSkillPack.CORE_DOCS))
        assertTrue(blender.contains(AgentSkillPack.BLENDER_3D))
        assertTrue(blender.contains(AgentSkillPack.CODING_WORKSPACE))
        assertFalse(blender.contains(AgentSkillPack.BROWSER_TEST))

        val earthOnly = AuroraAgentToolRouter.classifyPromptSkills("Show me Tokyo on the 3D Earth globe")
        assertTrue(earthOnly.contains(AgentSkillPack.SPATIAL_DEVICE))
        assertFalse(earthOnly.contains(AgentSkillPack.BLENDER_3D))

        val cloudflare = AuroraAgentToolRouter.classifyPromptSkills("Deploy a Cloudflare Worker using D1 database and Wrangler")
        assertTrue(cloudflare.contains(AgentSkillPack.CLOUDFLARE_EDGE))
        assertTrue(cloudflare.contains(AgentSkillPack.CODING_WORKSPACE))

        val playwright = AuroraAgentToolRouter.classifyPromptSkills("Run a Playwright browser test and capture screenshot of the UI")
        assertTrue(playwright.contains(AgentSkillPack.BROWSER_TEST))

        val slides = AuroraAgentToolRouter.classifyPromptSkills("/slides Build a 5-slide product pitch deck")
        assertTrue(slides.contains(AgentSkillPack.SLIDES_DECK))
    }

    @Test
    fun `named remote MCP server dynamically triggers its skill pack when mentioned`() {
        val customServer = McpServerRecord(
            id = "mcp_custom_1",
            name = "LinearTracker",
            endpointUrl = "https://mcp.example.com/linear",
            enabled = true,
            status = McpConnectionState.CONNECTED,
            skillPack = AgentSkillPack.GITHUB_VCS,
            loadingMode = McpLoadingMode.ON_DEMAND
        )
        val matched = AuroraAgentToolRouter.classifyPromptSkills(
            prompt = "Check my open sprint tasks in LinearTracker",
            remoteServers = listOf(customServer)
        )
        assertTrue(matched.contains(AgentSkillPack.GITHUB_VCS))
    }

    @Test
    fun `mcpServers JSON parser handles HTTP headers and stdio command configs`() {
        val sample = """
            {
              "mcpServers": {
                "context7": {
                  "url": "https://mcp.context7.com/mcp",
                  "headers": { "Authorization": "Bearer secret-token" },
                  "loadingMode": "ALWAYS_ON"
                },
                "blender": {
                  "command": "uvx",
                  "args": ["mcp-for-blender"],
                  "env": { "BLENDER_PORT": "9876" }
                }
              }
            }
        """.trimIndent()

        val parsed = McpConfigCodec.parseMcpServersJson(sample).getOrThrow()
        assertEquals(2, parsed.size)

        val c7 = parsed.first { it.name == "context7" }
        assertEquals("https://mcp.context7.com/mcp", c7.endpointUrl)
        assertEquals("Bearer secret-token", c7.headers["Authorization"])
        assertEquals(McpLoadingMode.ALWAYS_ON, c7.loadingMode)
        assertEquals(AgentSkillPack.CORE_DOCS, c7.skillPack)

        val blender = parsed.first { it.name == "blender" }
        assertEquals("uvx", blender.command)
        assertEquals(listOf("mcp-for-blender"), blender.args)
        assertEquals("9876", blender.env["BLENDER_PORT"])
        assertEquals(AgentSkillPack.BLENDER_3D, blender.skillPack)
        assertEquals(McpLoadingMode.ON_DEMAND, blender.loadingMode)

        val exported = McpConfigCodec.exportMcpServersJson(
            listOf(
                McpServerRecord(
                    id = "s1",
                    name = "Cloudflare Docs MCP",
                    endpointUrl = "https://docs.mcp.cloudflare.com/mcp",
                    skillPack = AgentSkillPack.CLOUDFLARE_EDGE,
                    loadingMode = McpLoadingMode.ON_DEMAND
                )
            )
        )
        assertTrue(exported.contains("mcpServers"))
        assertTrue(exported.contains("https://docs.mcp.cloudflare.com/mcp"))
    }

    @Test
    fun `coding workspace supports file CRUD patching bundling and blocks path traversal`() {
        val tempDir = Files.createTempDirectory("aurora_ws_test").toFile()
        try {
            val ws = AuroraCodingWorkspace(tempDir)
            ws.writeFile("styles.css", "body { color: cyan; }").getOrThrow()
            ws.writeFile("app.js", "console.log('ready');").getOrThrow()
            ws.writeFile(
                "index.html",
                "<!doctype html><html><head><link rel=\"stylesheet\" href=\"styles.css\"></head><body><h1>Hi</h1><script src=\"app.js\"></script></body></html>"
            ).getOrThrow()

            val files = ws.listFiles()
            assertEquals(3, files.size)
            assertTrue(ws.readFile("app.js").getOrThrow().contains("ready"))

            ws.patchFile("app.js", "ready", "aurora-live").getOrThrow()
            assertTrue(ws.readFile("app.js").getOrThrow().contains("aurora-live"))

            val bundle = ws.collectPreviewBundle("Neon Demo", "index.html")
            assertTrue(bundle.html.contains("color: cyan"))
            assertTrue(bundle.html.contains("aurora-live"))

            val traversal = ws.writeFile("../escape.txt", "blocked")
            assertTrue(traversal.isFailure)

            assertTrue(ws.deleteFile("styles.css").getOrThrow())
            assertEquals(2, ws.listFiles().size)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `essential MCP catalog includes ready-to-connect OAuth services and dev bridges`() {
        val names = EssentialMcpCatalog.presets.map { it.name }
        assertTrue(names.any { it.contains("Context7", ignoreCase = true) })
        assertTrue(names.any { it.equals("Cloudflare", ignoreCase = true) })
        assertTrue(names.any { it.contains("Linear", ignoreCase = true) })
        assertTrue(names.any { it.contains("Notion", ignoreCase = true) })
        assertTrue(names.any { it.contains("Vercel", ignoreCase = true) })
        assertTrue(names.any { it.contains("Supabase", ignoreCase = true) })
        assertTrue(names.any { it.contains("Blender", ignoreCase = true) })
        assertTrue(names.any { it.contains("Desktop Commander", ignoreCase = true) })
        assertTrue(names.any { it.contains("Playwright", ignoreCase = true) })
        assertTrue(names.any { it.contains("GitHub", ignoreCase = true) })

        val cfApi = EssentialMcpCatalog.presets.first { it.id == "preset_cloudflare_api" }
        assertTrue(cfApi.supportsOAuthLogin)
        assertTrue(cfApi.requiresAuth)
        assertTrue(cfApi.starterPrompt.isNotBlank())
    }

    @Test
    fun `oauth discovery parser extracts WWW-Authenticate and validates safe URLs`() {
        val wwwAuth = """Bearer realm="mcp", resource_metadata="https://mcp.cloudflare.com/.well-known/oauth-protected-resource", scope="workers:read d1:read""""
        val parsed = McpOAuthDiscoveryParser.parseWwwAuthenticate(wwwAuth)
        assertEquals("https://mcp.cloudflare.com/.well-known/oauth-protected-resource", parsed.resourceMetadataUrl)
        assertEquals("workers:read d1:read", parsed.scope)

        assertTrue(McpOAuthDiscoveryParser.isSafeEndpointUrl("https://mcp.linear.app/mcp"))
        assertTrue(McpOAuthDiscoveryParser.isSafeEndpointUrl("http://10.0.2.2:3100/mcp", allowLocalHttp = true))
        assertFalse(McpOAuthDiscoveryParser.isSafeEndpointUrl("https://169.254.169.254/latest/meta-data"))
        assertFalse(McpOAuthDiscoveryParser.isSafeEndpointUrl("http://mcp.linear.app/mcp", allowLocalHttp = true))
        assertFalse(McpOAuthDiscoveryParser.isSafeEndpointUrl("javascript:alert(1)"))

        val authMetaJson = """
            {
              "issuer": "https://auth.example.com",
              "authorization_endpoint": "https://auth.example.com/authorize",
              "token_endpoint": "https://auth.example.com/token",
              "registration_endpoint": "https://auth.example.com/register",
              "scopes_supported": ["read", "write"]
            }
        """.trimIndent()
        val authMeta = McpOAuthDiscoveryParser.parseAuthorizationServerMetadata(authMetaJson, allowLocalHttp = false)
        assertNotNull(authMeta)
        assertEquals("https://auth.example.com/authorize", authMeta?.authorizationEndpoint)
        assertEquals("https://auth.example.com/register", authMeta?.registrationEndpoint)

        val unsafeMetaJson = """
            {
              "authorization_endpoint": "http://127.0.0.1/auth",
              "token_endpoint": "https://auth.example.com/token"
            }
        """.trimIndent()
        assertNull(McpOAuthDiscoveryParser.parseAuthorizationServerMetadata(unsafeMetaJson, allowLocalHttp = false))
    }

    @Test
    fun `pkce generator and export token redaction work safely`() {
        val verifier = McpOAuthCrypto.generateCodeVerifier()
        val challenge = McpOAuthCrypto.computeS256Challenge(verifier)
        assertTrue(verifier.length >= 43)
        assertNotEquals(verifier, challenge)
        assertFalse(challenge.contains('='))
        assertTrue(McpOAuthCrypto.constantTimeEquals("abc_123", "abc_123"))
        assertFalse(McpOAuthCrypto.constantTimeEquals("abc_123", "abc_124"))

        val exported = McpConfigCodec.exportMcpServersJson(
            listOf(
                McpServerRecord(
                    id = "preset_cloudflare_api",
                    name = "Cloudflare",
                    endpointUrl = "https://mcp.cloudflare.com/mcp",
                    headers = mapOf("Authorization" to "Bearer super-secret-live-token"),
                    skillPack = AgentSkillPack.CLOUDFLARE_EDGE,
                    loadingMode = McpLoadingMode.ON_DEMAND
                )
            )
        )
        assertFalse(exported.contains("super-secret-live-token"))
        assertTrue(exported.contains("PRESET_CLOUDFLARE_API_TOKEN"))
    }

    @Test
    fun `mcp secrets sanitizer treats sentinel and placeholders as unset`() {
        assertNull(AuroraMcpSecrets.sanitize(null))
        assertNull(AuroraMcpSecrets.sanitize(""))
        assertNull(AuroraMcpSecrets.sanitize("   "))
        assertNull(AuroraMcpSecrets.sanitize("__AURORA_OPTIONAL_EMPTY__"))
        assertNull(AuroraMcpSecrets.sanitize("MY_CLOUDFLARE_TOKEN"))
        assertEquals("tok_abc123", AuroraMcpSecrets.sanitize("Bearer tok_abc123"))
        assertEquals("tok_abc123", AuroraMcpSecrets.sanitize("  tok_abc123  "))
    }

    @Test
    fun `oauth store encrypts persisted tokens, migrates legacy plaintext, and restores client info`() {
        val tempDir = Files.createTempDirectory("aurora_oauth_test").toFile()
        val storeFile = tempDir.resolve("aurora_mcp_oauth.json")
        val fakeCipher = object : McpSecretCipher {
            override fun encrypt(plaintext: String): String =
                "enc:v1:" + Base64.getEncoder().encodeToString(plaintext.toByteArray(Charsets.UTF_8))

            override fun decrypt(payload: String): String? =
                if (payload.startsWith("enc:v1:")) {
                    String(Base64.getDecoder().decode(payload.removePrefix("enc:v1:")), Charsets.UTF_8)
                } else if (payload.trimStart().startsWith("{")) {
                    payload
                } else null
        }

        try {
            // Seed legacy unencrypted file to verify automatic migration
            storeFile.writeText(
                """{"serverTokens":{"preset_notion":{"accessToken":"ntn_secret_123","tokenType":"Bearer"}}}""",
                Charsets.UTF_8
            )
            val manager = AuroraMcpOAuthManager(storeFile, OkHttpClient(), fakeCipher)
            assertTrue(manager.hasStoredTokens("preset_notion"))
            assertEquals("ntn_secret_123", manager.getAccessToken("preset_notion"))
            val onDiskAfterLoad = storeFile.readText(Charsets.UTF_8)
            assertTrue(onDiskAfterLoad.startsWith("enc:v1:"))
            assertFalse(onDiskAfterLoad.contains("ntn_secret_123"))

            val clientInfo = """{"client_id":"dcr_99","registration_endpoint":"https://mcp.linear.app/register","resource_url":"https://mcp.linear.app/mcp"}"""
            manager.restoreClientInfoJson("preset_linear", clientInfo)
            assertEquals(clientInfo, manager.getClientInfoJson("preset_linear"))

            // Reload from encrypted disk to confirm persistence
            val reloaded = AuroraMcpOAuthManager(storeFile, OkHttpClient(), fakeCipher)
            assertEquals("ntn_secret_123", reloaded.getAccessToken("preset_notion"))
            assertEquals(clientInfo, reloaded.getClientInfoJson("preset_linear"))

            reloaded.clearServerAuth("preset_notion")
            assertFalse(reloaded.hasStoredTokens("preset_notion"))
            assertNull(reloaded.getAccessToken("preset_notion"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `backend proxy validates URLs, parses tokenless OAuth callbacks, and keeps GitHub prompt credential-free`() {
        assertNull(AuroraMcpSecrets.sanitizeBackendUrl(null))
        assertNull(AuroraMcpSecrets.sanitizeBackendUrl("__AURORA_OPTIONAL_EMPTY__"))
        assertNull(AuroraMcpSecrets.sanitizeBackendUrl("http://evil.example.com"))
        assertNull(AuroraMcpSecrets.sanitizeBackendUrl("https://169.254.169.254"))
        assertEquals(
            "https://api.example.com",
            AuroraMcpSecrets.sanitizeBackendUrl("https://api.example.com/ ")
        )
        assertEquals(
            "http://10.0.2.2:8787",
            AuroraMcpSecrets.sanitizeBackendUrl("http://10.0.2.2:8787/")
        )

        val okCb = AuroraMcpBackendProxyClient.parseBackendCallback(
            "aurora://mcp-oauth/callback?provider=github&status=connected"
        )
        assertTrue(okCb.isBackendCallback)
        assertEquals("github", okCb.provider)
        assertEquals("connected", okCb.status)
        assertNull(okCb.error)

        val errCb = AuroraMcpBackendProxyClient.parseBackendCallback(
            "aurora://mcp-oauth/callback?provider=github&error=state_mismatch"
        )
        assertTrue(errCb.isBackendCallback)
        assertEquals("state_mismatch", errCb.error)

        // Direct PKCE callback carrying ?code= must NOT be intercepted as a backend callback
        val directCb = AuroraMcpBackendProxyClient.parseBackendCallback(
            "aurora://mcp-oauth/callback?code=abc123&state=xyz"
        )
        assertFalse(directCb.isBackendCallback)

        EssentialMcpCatalog.presets.forEach { preset ->
            assertNull("${preset.id} should not expose a token-page signInAssistUrl", preset.signInAssistUrl)
            assertFalse(
                "${preset.id} description should not ask for tokens",
                preset.description.contains("token", ignoreCase = true)
            )
        }
    }
}
