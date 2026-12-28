package com.example

import com.example.assistant.ActionWeaveEngine
import com.example.assistant.ActionWeaveCapability
import com.example.assistant.ActionWeaveRisk
import com.example.assistant.ActionWeaveRunStatus
import com.example.assistant.ActionWeaveStep
import com.example.assistant.ActionWeaveStepStatus
import com.example.assistant.ActionWeaveThread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionWeaveEngineTest {
    private fun sample() = ActionWeaveThread(
        id = "thread-1",
        goal = "Prepare for tomorrow",
        steps = listOf(
            ActionWeaveStep("calendar", "calendar.create", "Review calendar"),
            ActionWeaveStep("note", "notes.create", "Prepare checklist", dependsOn = setOf("calendar")),
            ActionWeaveStep("share", "messages.compose", "Share checklist", dependsOn = setOf("note"), requiresApproval = true)
        )
    )

    @Test fun `createThread derives approval gates from live capabilities`() {
        val capabilities = listOf(
            ActionWeaveCapability("local", "Read status", "Read device status", "Android", ActionWeaveRisk.LOCAL),
            ActionWeaveCapability("external", "Open app", "Launch an app", "Android", ActionWeaveRisk.EXTERNAL)
        )
        val thread = ActionWeaveEngine.createThread(
            goal = "Check status and open an app",
            threadId = "derived-1",
            capabilities = capabilities,
            steps = listOf(
                ActionWeaveStep("read", "local", "Read status"),
                ActionWeaveStep("launch", "external", "Open app", dependsOn = setOf("read"))
            )
        )
        assertEquals(ActionWeaveStepStatus.READY, thread.steps[0].status)
        assertEquals(ActionWeaveStepStatus.BLOCKED, thread.steps[1].status)
        assertTrue(thread.steps[1].requiresApproval)
    }

    @Test fun `createThread rejects capabilities not in the live catalogue`() {
        val result = runCatching {
            ActionWeaveEngine.createThread(
                goal = "Open an unavailable app",
                threadId = "missing-capability",
                capabilities = emptyList(),
                steps = listOf(ActionWeaveStep("open", "not-found", "Open app"))
            )
        }
        assertTrue(result.isFailure)
    }

    @Test fun `refresh unlocks only dependency-ready steps`() {
        val ready = ActionWeaveEngine.refresh(sample())
        assertEquals(ActionWeaveStepStatus.READY, ready.steps[0].status)
        assertEquals(ActionWeaveStepStatus.BLOCKED, ready.steps[1].status)
        assertEquals(ActionWeaveRunStatus.READY, ready.status)
    }

    @Test fun `successful checkpoints unlock the next step and preserve output`() {
        val started = ActionWeaveEngine.startStep(ActionWeaveEngine.refresh(sample()), "calendar")
        val done = ActionWeaveEngine.completeStep(started, "calendar", "Calendar reviewed")
        assertEquals(ActionWeaveStepStatus.SUCCEEDED, done.steps[0].status)
        assertEquals("Calendar reviewed", done.steps[0].resultSummary)
        assertEquals(ActionWeaveStepStatus.READY, done.steps[1].status)
    }

    @Test fun `approval gated step waits for user approval`() {
        var thread = ActionWeaveEngine.refresh(sample())
        thread = ActionWeaveEngine.startStep(thread, "calendar")
        thread = ActionWeaveEngine.completeStep(thread, "calendar", "Done")
        thread = ActionWeaveEngine.startStep(thread, "note")
        thread = ActionWeaveEngine.completeStep(thread, "note", "Checklist ready")
        assertEquals(ActionWeaveStepStatus.AWAITING_APPROVAL, thread.steps[2].status)
        thread = ActionWeaveEngine.approveStep(thread, "share")
        assertEquals(ActionWeaveStepStatus.RUNNING, thread.steps[2].status)
    }

    @Test fun `failed step can retry without replaying completed work`() {
        var thread = ActionWeaveEngine.refresh(sample())
        thread = ActionWeaveEngine.startStep(thread, "calendar")
        thread = ActionWeaveEngine.completeStep(thread, "calendar", "Done")
        thread = ActionWeaveEngine.startStep(thread, "note")
        thread = ActionWeaveEngine.failStep(thread, "note", "Provider unavailable")
        assertEquals(ActionWeaveRunStatus.FAILED, thread.status)
        thread = ActionWeaveEngine.retryStep(thread, "note")
        assertEquals(ActionWeaveStepStatus.SUCCEEDED, thread.steps[0].status)
        assertEquals(ActionWeaveStepStatus.READY, thread.steps[1].status)
    }

    @Test fun `validation rejects dependency cycles and missing steps`() {
        val cyclic = sample().copy(steps = listOf(
            ActionWeaveStep("a", "x", "A", dependsOn = setOf("b")),
            ActionWeaveStep("b", "y", "B", dependsOn = setOf("a"))
        ))
        assertFalse(ActionWeaveEngine.validate(cyclic).isValid)
        val missing = sample().copy(steps = listOf(
            ActionWeaveStep("a", "x", "A", dependsOn = setOf("absent"))
        ))
        assertFalse(ActionWeaveEngine.validate(missing).isValid)
    }

    @Test fun `pause and resume preserve step checkpoints`() {
        var thread = ActionWeaveEngine.refresh(sample())
        thread = ActionWeaveEngine.startStep(thread, "calendar")
        thread = ActionWeaveEngine.completeStep(thread, "calendar", "Done")
        thread = ActionWeaveEngine.pause(thread)
        assertEquals(ActionWeaveRunStatus.PAUSED, thread.status)
        thread = ActionWeaveEngine.resume(thread)
        assertEquals(ActionWeaveStepStatus.READY, thread.steps[1].status)
        assertEquals(ActionWeaveStepStatus.SUCCEEDED, thread.steps[0].status)
    }
}
