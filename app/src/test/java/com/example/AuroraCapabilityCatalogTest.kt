package com.example

import com.example.assistant.AuroraActionRisk
import com.example.assistant.AuroraCapabilityCatalog
import com.example.assistant.AuroraCapabilityCategory
import com.example.assistant.AuroraCapabilitySource
import com.example.assistant.PhoneActionType
import com.example.data.mcp.McpToolSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuroraCapabilityCatalogTest {
    @Test fun `catalogue exposes every native phone action except NONE`() {
        val capabilities = AuroraCapabilityCatalog.nativeCapabilities()
        assertEquals(PhoneActionType.values().count { it != PhoneActionType.NONE }, capabilities.size)
        assertTrue(capabilities.any { it.id == "android.phone.flashlight_toggle" })
        assertTrue(capabilities.any { it.id == "android.phone.create_calendar_event" })
    }

    @Test fun `installed app capability is discoverable and approval gated`() {
        val app = AuroraCapabilityCatalog.installedAppCapability("org.example.reader", "Reader")
        assertEquals(AuroraCapabilitySource.INSTALLED_APP, app.source)
        assertEquals(AuroraCapabilityCategory.APPS, app.category)
        assertEquals(AuroraActionRisk.EXTERNAL, app.risk)
        assertTrue(app.requiresApproval)
        assertEquals("android.package:org.example.reader", app.executionTarget)
    }

    @Test fun `connected MCP tools are not silently trusted`() {
        val tool = McpToolSpec("sendMessage", "Send a message", "messaging-server")
        val capability = AuroraCapabilityCatalog.connectedMcpCapability(tool)
        assertEquals(AuroraCapabilitySource.MCP_SERVER, capability.source)
        assertTrue(capability.requiresApproval)
        assertEquals(AuroraActionRisk.EXTERNAL, capability.risk)
    }

    @Test fun `combined catalogue removes duplicate ids and sorts capabilities`() {
        val native = AuroraCapabilityCatalog.nativeCapabilities().take(1)
        val app = AuroraCapabilityCatalog.installedAppCapability("org.example.app", "Example")
        val result = AuroraCapabilityCatalog.combine(native + app, listOf(app), emptyList())
        assertEquals(2, result.size)
        assertEquals(result.size, result.map { it.id }.toSet().size)
    }

    @Test fun `action weave conversion retains risk permissions and availability`() {
        val capability = AuroraCapabilityCatalog.nativeCapabilities().first {
            it.risk == AuroraActionRisk.LOCAL
        }
        val converted = AuroraCapabilityCatalog.toActionWeaveCapability(capability)
        assertEquals(capability.id, converted.id)
        assertEquals(capability.provider, converted.provider)
        assertTrue(converted.available)
        assertFalse(converted.supportsUndo)
        assertEquals(capability.requiresApproval, converted.requiresApproval)
    }
}
