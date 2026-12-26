package com.example.ui.components

import android.media.RingtoneManager
import android.net.Uri

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.OrbState
import com.example.domain.model.VoiceCallSession
import com.example.domain.model.VoiceCallStatus
import com.example.ui.overlay.AuroraEdgeGlowFrame
import com.example.ui.theme.LocalAuroraColors
import com.example.ui.theme.MonoTextStyle
import java.util.Locale

/**
 * Full-screen holographic Incoming Voice Call & Connected In-Call Reminder Stage.
 * Features Apple Intelligence iridescent edge glow, acoustic pulsing rings,
 * live TTS spoken message cards, and tactile Answer/Decline/Snooze controls.
 */
@Composable
fun AuroraCallReminderStage(
    session: VoiceCallSession,
    audioLevel: Float,
    isMuted: Boolean,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onSnooze: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAuroraColors.current
    val context = LocalContext.current
    val isRinging = session.status == VoiceCallStatus.RINGING

    // Use the phone's selected ringtone while this incoming reminder call is ringing.
    // Stop it as soon as the call is answered, declined, or the stage leaves composition.
    DisposableEffect(isRinging) {
        val savedTone = context.getSharedPreferences("aurora_reminder_audio", android.content.Context.MODE_PRIVATE)
            .getString("ringtone_uri", null)
            ?.let(Uri::parse)
        val ringtoneUri = savedTone
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val ringtone = ringtoneUri?.let { runCatching { RingtoneManager.getRingtone(context, it) }.getOrNull() }
        if (isRinging) runCatching { ringtone?.play() }
        onDispose { runCatching { ringtone?.stop() } }
    }

    val orbState = when {
        isRinging -> OrbState.LISTENING
        session.status == VoiceCallStatus.CONNECTED -> OrbState.SPEAKING
        else -> OrbState.IDLE
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xF2080B14))
            .testTag("aurora_call_reminder_stage")
    ) {
        // Siri / Apple Intelligence animated rainbow edge glow
        AuroraEdgeGlowFrame(
            orbState = orbState,
            audioLevel = audioLevel
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Seasonal AURORA Christmas call styling
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Text(
                    text = "❄  MERRY CHRISTMAS  ✦  🎄",
                    style = MonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                    color = Color(0xFFE7C77A)
                )
                Text(
                    text = "AURORA · WINTER CALL",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF9BD9CE),
                    letterSpacing = 2.sp
                )
            }

            // iPhone-inspired caller identity stage with a festive glass avatar.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF18263A),
                    border = BorderStroke(2.dp, Color(0x99D6C18A)),
                    modifier = Modifier.size(88.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = session.callerName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A",
                            color = Color(0xFFF8E7B0),
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Light
                        )
                        Text(
                            text = "✦",
                            color = Color(0xFF9BD9CE),
                            fontSize = 13.sp,
                            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                        )
                    }
                }
            }

            // Top Call Header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isRinging) Color(0xFFF59E0B) else Color(0xFF10B981))
                        )
                        Text(
                            text = if (isRinging) "INCOMING REMINDER CALL" else "CALL ACTIVE",
                            style = MonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = Color.White.copy(alpha = 0.94f)
                        )
                    }
                }

                Text(
                    text = session.callerName,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = if (isRinging) {
                        "Ringing..."
                    } else {
                        val mins = session.durationSeconds / 60
                        val secs = session.durationSeconds % 60
                        String.format(Locale.US, "Connected · %02d:%02d", mins, secs)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isRinging) Color(0xFF93C5FD) else Color(0xFF34D399),
                    textAlign = TextAlign.Center
                )
            }

            // Central Visual Stage: Pulsing Rings + Fluid Orb + Reminder Topic
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(190.dp)
                ) {
                    if (isRinging) {
                        AcousticRingingPulsar()
                    }
                    FluidAuroraOrb(
                        orbState = orbState,
                        audioLevel = if (isRinging) 0.65f else audioLevel,
                        onClick = if (isRinging) onAnswer else onToggleMute,
                        modifier = Modifier.size(116.dp)
                    )
                }

                // Reminder Content Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xEC111827),
                    border = BorderStroke(1.dp, Color(0x3338BDF8)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "SCHEDULED REMINDER",
                                style = MonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = Color(0xFFFBBF24)
                            )
                        }

                        Text(
                            text = session.reminderMessage.ifBlank { "Important task reminder" },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (!isRinging) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = null,
                                    tint = Color(0xFF60A5FA),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "AURORA speaking reminder aloud via neural TTS...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF93C5FD)
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Action Controllers
            if (isRinging) {
                // Ringing Call Actions: Decline & Answer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 380.dp)
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Decline Button
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFDC2626),
                            border = BorderStroke(2.dp, Color(0xFFEF4444)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(64.dp)
                                .clip(CircleShape)
                                .clickable { onDecline() }
                                .testTag("decline_call_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CallEnd,
                                    contentDescription = "Decline Call",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Text(
                            text = "Decline",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.94f)
                        )
                    }

                    // Answer Button (with pulsating green glow)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF059669),
                            border = BorderStroke(2.dp, Color(0xFF34D399)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(64.dp)
                                .clip(CircleShape)
                                .clickable { onAnswer() }
                                .testTag("answer_call_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Call,
                                    contentDescription = "Answer Call",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Text(
                            text = "Answer",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF34D399)
                        )
                    }
                }
            } else {
                // Connected In-Call Actions: Mute, Snooze, End Call
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 380.dp)
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Mute Toggle
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isMuted) Color(0xFFEF4444) else Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(56.dp)
                                .clip(CircleShape)
                                .clickable { onToggleMute() }
                                .testTag("mute_call_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                    contentDescription = if (isMuted) "Unmute Mic" else "Mute Mic",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Text(
                            text = if (isMuted) "Muted" else "Mute",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }

                    // Snooze (+5m)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(56.dp)
                                .clip(CircleShape)
                                .clickable { onSnooze() }
                                .testTag("snooze_call_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Snooze,
                                    contentDescription = "Snooze 5 Minutes",
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Text(
                            text = "+5m Snooze",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }

                    // End Call
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFDC2626),
                            border = BorderStroke(2.dp, Color(0xFFEF4444)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(56.dp)
                                .clip(CircleShape)
                                .clickable { onEndCall() }
                                .testTag("end_call_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CallEnd,
                                    contentDescription = "End Call",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Text(
                            text = "End Call",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFFFCA5A5)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Animated concentric acoustic pulse rings when the call is ringing.
 */
@Composable
private fun AcousticRingingPulsar() {
    val transition = rememberInfiniteTransition(label = "ringing_pulsar")

    val pulse1 by transition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_1"
    )

    val alpha1 by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "alpha_1"
    )

    val pulse2 by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, delayMillis = 400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_2"
    )

    val alpha2 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, delayMillis = 400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "alpha_2"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val baseRadius = size.minDimension * 0.35f

        drawCircle(
            color = Color(0xFF38BDF8).copy(alpha = alpha1),
            radius = baseRadius * pulse1,
            style = Stroke(width = 3.dp.toPx())
        )

        drawCircle(
            color = Color(0xFF34D399).copy(alpha = alpha2),
            radius = baseRadius * pulse2,
            style = Stroke(width = 2.dp.toPx())
        )
    }
}
