package com.example

import com.example.assistant.AuroraActionRegistry
import com.example.assistant.AuroraActionRisk
import com.example.assistant.PhoneActionRequest
import com.example.assistant.PhoneActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuroraActionRegistryTest {
    @Test
    fun `every native action has a policy and local controls stay frictionless`() {
        PhoneActionType.values().forEach { type ->
            val policy = AuroraActionRegistry.policyFor(PhoneActionRequest(type))
            assertEquals(type, policy.type)
            assertTrue(policy.label.isNotBlank())
        }
        assertFalse(AuroraActionRegistry.policyFor(
            PhoneActionRequest(PhoneActionType.FLASHLIGHT_TOGGLE)
        ).requiresConfirmation)
        assertFalse(AuroraActionRegistry.policyFor(
            PhoneActionRequest(PhoneActionType.VOLUME_UP)
        ).requiresConfirmation)
    }

    @Test
    fun `external and sensitive actions require explicit approval`() {
        val gated = listOf(
            PhoneActionType.OPEN_CAMERA,
            PhoneActionType.SET_ALARM,
            PhoneActionType.DIAL_NUMBER,
            PhoneActionType.COMPOSE_SMS,
            PhoneActionType.CREATE_CALENDAR_EVENT,
            PhoneActionType.LAUNCH_APP,
            PhoneActionType.OPEN_URL,
            PhoneActionType.TRIGGER_CALL_REMINDER
        )
        gated.forEach { type ->
            assertTrue("${type.name} must require approval",
                AuroraActionRegistry.policyFor(PhoneActionRequest(type)).requiresConfirmation)
        }
        assertEquals(AuroraActionRisk.SENSITIVE, AuroraActionRegistry.policyFor(
            PhoneActionRequest(PhoneActionType.DIAL_NUMBER)
        ).risk)
        assertEquals(AuroraActionRisk.SENSITIVE, AuroraActionRegistry.policyFor(
            PhoneActionRequest(PhoneActionType.COMPOSE_SMS)
        ).risk)
    }

    @Test
    fun `message approval preview identifies recipient and draft without sending`() {
        val request = PhoneActionRequest(
            type = PhoneActionType.COMPOSE_SMS,
            stringParam = "+2348000000000|Running five minutes late"
        )
        val preview = AuroraActionRegistry.detailsFor(request)
        assertTrue(preview.contains("To: +2348000000000"))
        assertTrue(preview.contains("Running five minutes late"))
        assertTrue(AuroraActionRegistry.policyFor(request).confirmationReason.contains("Nothing is sent automatically"))
    }

    @Test
    fun `voice mode permission is declared centrally and unknown actions request none`() {
        assertEquals(
            "android.permission.RECORD_AUDIO",
            AuroraActionRegistry.requiredAndroidPermissionForAppAction("toggle_voice_mode")
        )
        assertEquals(
            "android.permission.RECORD_AUDIO",
            AuroraActionRegistry.requiredAndroidPermissionForAppAction(" TOGGLE_VOICE_MODE ")
        )
        assertEquals(null, AuroraActionRegistry.requiredAndroidPermissionForAppAction("open_chat"))
    }

    @Test
    fun `dial approval clearly leaves placing the call to the user`() {
        val request = PhoneActionRequest(PhoneActionType.DIAL_NUMBER, stringParam = "+2348000000000")
        assertTrue(AuroraActionRegistry.policyFor(request).confirmationReason.contains("place the call yourself"))
    }
}
