package com.example

import com.example.data.agents.AgencyAgentSyncService
import com.example.data.agents.JarvisAgencyDirector
import com.example.domain.model.AgencyAgent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgencyAgentSyncAndDirectorTest {

    @Test
    fun filtersEligibleAgentMarkdownPathsStrictly() {
        assertTrue(AgencyAgentSyncService.isEligibleAgentMarkdownPath("engineering/frontend-developer.md"))
        assertTrue(AgencyAgentSyncService.isEligibleAgentMarkdownPath("product/product-manager.MD"))
        assertTrue(AgencyAgentSyncService.isEligibleAgentMarkdownPath("qa/reality-checker.md"))

        assertFalse(AgencyAgentSyncService.isEligibleAgentMarkdownPath("README.md"))
        assertFalse(AgencyAgentSyncService.isEligibleAgentMarkdownPath("docs/README.md"))
        assertFalse(AgencyAgentSyncService.isEligibleAgentMarkdownPath("CONTRIBUTING.md"))
        assertFalse(AgencyAgentSyncService.isEligibleAgentMarkdownPath(".github/workflows/ci.md"))
        assertFalse(AgencyAgentSyncService.isEligibleAgentMarkdownPath(".hidden/secret.md"))
        assertFalse(AgencyAgentSyncService.isEligibleAgentMarkdownPath("engineering/../secret.md"))
        assertFalse(AgencyAgentSyncService.isEligibleAgentMarkdownPath("engineering/script.py"))
        assertFalse(AgencyAgentSyncService.isEligibleAgentMarkdownPath("/absolute/path.md"))
    }

    @Test
    fun parsesTreeJsonAndSkipsExcludedEntries() {
        val sampleTree = """
            {
              "tree": [
                {"path": "README.md", "type": "blob"},
                {"path": "CONTRIBUTING.md", "type": "blob"},
                {"path": ".github/PULL_REQUEST_TEMPLATE.md", "type": "blob"},
                {"path": "engineering", "type": "tree"},
                {"path": "engineering/frontend-developer.md", "type": "blob"},
                {"path": "product/product-manager.md", "type": "blob"}
              ]
            }
        """.trimIndent()

        val paths = AgencyAgentSyncService.parseTreePaths(sampleTree)
        assertEquals(
            listOf("engineering/frontend-developer.md", "product/product-manager.md"),
            paths
        )
    }

    @Test
    fun parsesMarkdownMetadataAndCapsSummaryAt250Chars() {
        val longBody = "Role description. " + "Build resilient systems cleanly. ".repeat(30)
        val parsed = AgencyAgentSyncService.parseAgentFromMarkdown(
            path = "engineering/frontend-developer.md",
            rawText = longBody,
            syncedByUid = "uid_123"
        )
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals("engineering_frontend-developer", parsed.id)
        assertEquals("Frontend Developer", parsed.name)
        assertEquals("Engineering", parsed.department)
        assertEquals(true, parsed.isSystemAgent)
        assertEquals("uid_123", parsed.createdBy)
        assertEquals(250, parsed.summary.length)
        assertEquals("engineering/frontend-developer.md", parsed.sourcePath)

        val rejected = AgencyAgentSyncService.parseAgentFromMarkdown(
            path = "README.md",
            rawText = "Repo overview",
            syncedByUid = "uid_123"
        )
        assertNull(rejected)
    }

    @Test
    fun buildsSafeRawGithubUrlAndRejectsTraversal() {
        val url = AgencyAgentSyncService.buildRawGithubUrl("product-team/reality checker.md")
        assertEquals(
            "https://raw.githubusercontent.com/msitarzewski/agency-agents/main/product-team/reality%20checker.md",
            url
        )
        var threw = false
        try {
            AgencyAgentSyncService.buildRawGithubUrl("../etc/passwd.md")
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun directorValidatesDedupesAndOrdersSquadIds() {
        val catalog = listOf(
            AgencyAgent("pm", "Product Manager", "Product", "Defines scope", "Prompt PM", true),
            AgencyAgent("fe", "Frontend Developer", "Engineering", "Builds UI", "Prompt FE", true),
            AgencyAgent("qa", "Reality Checker", "QA", "Reviews quality", "Prompt QA", true),
            AgencyAgent("ops", "DevOps", "Ops", "Deploys", "Prompt Ops", true)
        )

        val rawJson = """
            {
              "agentIds": ["pm", "unknown_id", "fe", "pm", "qa", "ops"],
              "rationale": "Scope first, build UI next, verify last."
            }
        """.trimIndent()
        val parsed = JarvisAgencyDirector.parseRouteJson(rawJson, catalog)
        assertEquals(listOf("pm", "fe", "qa"), parsed.agentIds)
        assertEquals("Scope first, build UI next, verify last.", parsed.rationale)

        val fallback = JarvisAgencyDirector.validateAndOrderSquadAgents(listOf("nonexistent"), catalog)
        assertEquals(listOf("pm"), fallback.map { it.id })
    }
}
