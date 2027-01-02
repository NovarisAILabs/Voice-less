package com.example

import com.example.assistant.ActionWeaveAdapterProvisioner
import com.example.assistant.ActionWeavePermissionSnapshot
import com.example.assistant.ActionWeaveProvisioningStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionWeaveProvisioningTest {
    private fun snapshot(
        bundled: Set<String> = setOf("android.audio.capture"),
        declared: Set<String> = setOf(ActionWeaveAdapterProvisioner.RECORD_AUDIO),
        granted: Set<String> = emptySet(),
        consented: Set<String> = emptySet(),
        remote: Set<String> = setOf("aurora_adapter_audio_capture")
    ) = ActionWeavePermissionSnapshot(
        sdkInt = 36,
        bundledAdapterIds = bundled,
        manifestDeclaredPermissions = declared,
        grantedRuntimePermissions = granted,
        grantedSpecialAccess = emptySet(),
        consentedAdapterIds = consented,
        enabledRemoteConfigKeys = remote
    )

    @Test fun `unknown adapter cannot be remotely invented`() {
        val result = ActionWeaveAdapterProvisioner.evaluate("plugin.injected.code", snapshot())
        assertEquals(ActionWeaveProvisioningStatus.UNSUPPORTED, result.status)
    }

    @Test fun `missing adapter code requires an app update`() {
        val result = ActionWeaveAdapterProvisioner.evaluate(
            "android.camera.capture",
            snapshot(bundled = emptySet())
        )
        assertEquals(ActionWeaveProvisioningStatus.NEEDS_APP_UPDATE, result.status)
    }

    @Test fun `missing manifest declaration requires an app update`() {
        val result = ActionWeaveAdapterProvisioner.evaluate(
            "android.audio.capture",
            snapshot(declared = emptySet())
        )
        assertEquals(ActionWeaveProvisioningStatus.NEEDS_APP_UPDATE, result.status)
    }

    @Test fun `camera adapter requires manifest declaration before permission request`() {
        val result = ActionWeaveAdapterProvisioner.evaluate(
            "android.camera.capture",
            snapshot(
                bundled = setOf("android.camera.capture"),
                declared = emptySet(),
                consented = setOf("android.camera.capture"),
                remote = setOf("aurora_adapter_camera_capture")
            )
        )
        assertEquals(ActionWeaveProvisioningStatus.NEEDS_APP_UPDATE, result.status)
    }

    @Test fun `camera adapter requests runtime permission after consent`() {
        val result = ActionWeaveAdapterProvisioner.evaluate(
            "android.camera.capture",
            snapshot(
                bundled = setOf("android.camera.capture"),
                declared = setOf(ActionWeaveAdapterProvisioner.CAMERA),
                consented = setOf("android.camera.capture"),
                remote = setOf("aurora_adapter_camera_capture")
            )
        )
        assertEquals(ActionWeaveProvisioningStatus.NEEDS_RUNTIME_PERMISSION, result.status)
        assertTrue(result.missingRuntimePermissions.contains(ActionWeaveAdapterProvisioner.CAMERA))
    }

    @Test fun `adapter consent comes before Android runtime permission request`() {
        val result = ActionWeaveAdapterProvisioner.evaluate("android.audio.capture", snapshot())
        assertEquals(ActionWeaveProvisioningStatus.NEEDS_USER_CONSENT, result.status)
    }

    @Test fun `runtime permission is requested only after adapter consent`() {
        val result = ActionWeaveAdapterProvisioner.evaluate(
            "android.audio.capture",
            snapshot(consented = setOf("android.audio.capture"))
        )
        assertEquals(ActionWeaveProvisioningStatus.NEEDS_RUNTIME_PERMISSION, result.status)
        assertTrue(result.missingRuntimePermissions.contains(ActionWeaveAdapterProvisioner.RECORD_AUDIO))
    }

    @Test fun `remote config cannot replace runtime permission or user consent`() {
        val result = ActionWeaveAdapterProvisioner.evaluate(
            "android.audio.capture",
            snapshot(
                granted = setOf(ActionWeaveAdapterProvisioner.RECORD_AUDIO),
                consented = setOf("android.audio.capture"),
                remote = emptySet()
            )
        )
        assertEquals(ActionWeaveProvisioningStatus.REMOTE_CONFIG_DISABLED, result.status)
    }

    @Test fun `fully provisioned adapter becomes ready`() {
        val result = ActionWeaveAdapterProvisioner.evaluate(
            "android.audio.capture",
            snapshot(
                granted = setOf(ActionWeaveAdapterProvisioner.RECORD_AUDIO),
                consented = setOf("android.audio.capture")
            )
        )
        assertEquals(ActionWeaveProvisioningStatus.READY, result.status)
    }

    @Test fun `notification reading needs special user enabled access`() {
        val result = ActionWeaveAdapterProvisioner.evaluate(
            "android.notifications.read",
            snapshot(
                bundled = setOf("android.notifications.read"),
                consented = setOf("android.notifications.read"),
                remote = setOf("aurora_adapter_notifications_read")
            )
        )
        assertEquals(ActionWeaveProvisioningStatus.NEEDS_SPECIAL_ACCESS, result.status)
        assertTrue(result.missingSpecialAccess.contains("notification_listener"))
    }
}
