package com.example.ui.orb

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Shared Glass Core presentation for the floating assistant overlay.
 * Voice state and level are supplied by the real VoiceAssistantEngine flows.
 */
@Composable
fun AuroraGlassCoreOverlayOrb(
    voiceState: String,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 148.dp
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val glassView = remember(context) { AuroraGlassCoreView(context) }

    DisposableEffect(lifecycleOwner, glassView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glassView.onResume()
                Lifecycle.Event.ON_PAUSE -> glassView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            glassView.onResume()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glassView.onPause()
        }
    }

    Box(
        modifier = modifier
            .size(diameter)
            .clickable(onClick = onClick)
    ) {
        AndroidView(
            factory = { glassView },
            modifier = Modifier.fillMaxSize(),
            update = { view -> view.setAudioState(voiceState, audioLevel) }
        )
    }
}
