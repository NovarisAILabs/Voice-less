package com.example.ui.overlay

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.DynamicLiveCard
import com.example.domain.model.LiveCardKind
import com.example.domain.model.OrbState
import com.example.domain.model.PinnedUtilityTemplate
import com.example.domain.model.UtilityCategory
import com.example.ui.theme.AuroraColors
import com.example.ui.theme.MonoTextStyle

/**
 * Full-screen Siri / Apple Intelligence-style animated rainbow iridescent edge glow.
 * Non-touch-consuming overlay around the display perimeter.
 */
@Composable
fun AuroraEdgeGlowFrame(
    orbState: OrbState,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "edge_glow")
    val spinDuration = when (orbState) {
        OrbState.IDLE -> 11_000
        OrbState.LISTENING -> 3_400
        OrbState.THINKING -> 1_300
        OrbState.SPEAKING -> 2_400
    }
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = spinDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "edge_angle"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (orbState == OrbState.IDLE) 2_600 else 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "edge_pulse"
    )

    val rainbowStops = listOf(
        Color(0xFF38BDF8), // Cyan
        Color(0xFF2563EB), // Cobalt
        Color(0xFF8B5CF6), // Violet
        Color(0xFFEC4899), // Magenta
        Color(0xFFFB923C), // Warm Amber
        Color(0xFF2DD4BF), // Teal
        Color(0xFF38BDF8)  // Loop Cyan
    )

    val baseIntensity = when (orbState) {
        OrbState.IDLE -> 0.56f * pulse
        OrbState.LISTENING -> (0.72f + audioLevel * 0.28f).coerceAtMost(1f)
        OrbState.THINKING -> 0.94f * pulse
        OrbState.SPEAKING -> (0.78f + audioLevel * 0.22f).coerceAtMost(1f)
    }

    val strokeMultiplier = when (orbState) {
        OrbState.IDLE -> 1.0f
        OrbState.LISTENING -> 1.15f + audioLevel * 0.35f
        OrbState.THINKING -> 1.35f
        OrbState.SPEAKING -> 1.20f + audioLevel * 0.25f
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Soft blurred perimeter bloom
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .blur(12.dp)
        ) {
            val outerStroke = 14.dp.toPx() * strokeMultiplier
            val corner = CornerRadius(30.dp.toPx(), 30.dp.toPx())
            val inset = 2.dp.toPx()
            rotate(degrees = angle, pivot = Offset(size.width / 2f, size.height / 2f)) {
                drawRoundRect(
                    brush = Brush.sweepGradient(rainbowStops.map { it.copy(alpha = 0.85f * baseIntensity) }),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2f, size.height - inset * 2f),
                    cornerRadius = corner,
                    style = Stroke(width = outerStroke)
                )
            }
        }

        // Crisp inner iridescent edge ribbon
        Canvas(modifier = Modifier.fillMaxSize()) {
            val innerStroke = 4.2.dp.toPx() * strokeMultiplier
            val corner = CornerRadius(26.dp.toPx(), 26.dp.toPx())
            val inset = innerStroke / 2f
            rotate(degrees = angle, pivot = Offset(size.width / 2f, size.height / 2f)) {
                drawRoundRect(
                    brush = Brush.sweepGradient(rainbowStops.map { it.copy(alpha = (0.95f * baseIntensity).coerceIn(0f, 1f)) }),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - innerStroke, size.height - innerStroke),
                    cornerRadius = corner,
                    style = Stroke(width = innerStroke)
                )
            }
        }
    }
}

/**
 * Categorized "Pin Anything" Drawer allowing users to pin/unpin utilities
 * and tap any card to launch it onto the single-card Presenter Stage.
 */
@Composable
fun PinnedCardsDrawerSheet(
    utilityCatalog: List<PinnedUtilityTemplate>,
    pinnedUtilityIds: Set<String>,
    customPinnedCards: List<DynamicLiveCard>,
    onToggleUtilityPin: (String) -> Unit,
    onUnpinCustomCard: (DynamicLiveCard) -> Unit,
    onLaunchUtility: (PinnedUtilityTemplate) -> Unit,
    onLaunchCustomCard: (DynamicLiveCard) -> Unit,
    onCloseDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pinnedTemplates = utilityCatalog.filter { it.id in pinnedUtilityIds }
    val primaryText = Color(0xFFF8FAFC)
    val secondaryText = Color(0xFFA8B3CF)
    val borderColor = Color(0x3D94A3B8)

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = Color(0xEC0F1322),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .testTag("pinned_cards_drawer_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Drag pill indicator
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.25f))
            )

            Spacer(Modifier.height(10.dp))

            // Drawer Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = null,
                        tint = AuroraColors.OrbCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Pinned Cards & Utilities",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = primaryText
                        )
                        Text(
                            text = "${pinnedTemplates.size + customPinnedCards.size} pinned · Tap any item to present",
                            style = MonoTextStyle.copy(fontSize = 11.sp),
                            color = AuroraColors.OrbCyan
                        )
                    }
                }
                IconButton(
                    onClick = onCloseDrawer,
                    modifier = Modifier.testTag("close_pinned_drawer_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Pinned Cards Drawer",
                        tint = secondaryText
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = borderColor.copy(alpha = 0.45f))
            Spacer(Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (pinnedTemplates.isNotEmpty() || customPinnedCards.isNotEmpty()) {
                    Text(
                        text = "PINNED FOR QUICK ACCESS",
                        style = MonoTextStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = AuroraColors.OrbCyan
                    )

                    customPinnedCards.forEach { card ->
                        DrawerUtilityRow(
                            title = card.title,
                            subtitle = card.subtitle.ifBlank { card.primaryValue.ifBlank { "Custom AI Card" } },
                            kind = card.kind,
                            isPinned = true,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            borderColor = borderColor,
                            onLaunch = { onLaunchCustomCard(card) },
                            onTogglePin = { onUnpinCustomCard(card) }
                        )
                    }

                    pinnedTemplates.forEach { item ->
                        DrawerUtilityRow(
                            title = item.title,
                            subtitle = item.subtitle,
                            kind = item.card.kind,
                            isPinned = true,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            borderColor = borderColor,
                            onLaunch = { onLaunchUtility(item) },
                            onTogglePin = { onToggleUtilityPin(item.id) }
                        )
                    }

                    HorizontalDivider(color = borderColor.copy(alpha = 0.35f))
                }

                UtilityCategory.entries.forEach { category ->
                    val items = utilityCatalog.filter { it.category == category }
                    if (items.isNotEmpty()) {
                        Text(
                            text = category.label.uppercase(),
                            style = MonoTextStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                            color = secondaryText
                        )
                        items.forEach { item ->
                            val pinned = item.id in pinnedUtilityIds
                            DrawerUtilityRow(
                                title = item.title,
                                subtitle = item.subtitle,
                                kind = item.card.kind,
                                isPinned = pinned,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                borderColor = borderColor,
                                onLaunch = { onLaunchUtility(item) },
                                onTogglePin = { onToggleUtilityPin(item.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerUtilityRow(
    title: String,
    subtitle: String,
    kind: LiveCardKind,
    isPinned: Boolean,
    primaryText: Color,
    secondaryText: Color,
    borderColor: Color,
    onLaunch: () -> Unit,
    onTogglePin: () -> Unit
) {
    val icon = when (kind) {
        LiveCardKind.WEATHER -> Icons.Default.WbSunny
        LiveCardKind.EARTH_3D -> Icons.Default.Public
        LiveCardKind.MARKET_QUOTE -> Icons.AutoMirrored.Filled.TrendingUp
        LiveCardKind.DEVICE_CONTROL -> Icons.Default.SettingsRemote
        LiveCardKind.FOCUS_TIMER -> Icons.Default.Timer
        LiveCardKind.ROUTE_MAP -> Icons.Default.Navigation
        LiveCardKind.FLASHCARD -> Icons.Default.Layers
        LiveCardKind.ACTION_SHORTCUT -> Icons.Default.Bolt
        LiveCardKind.QUICK_NOTE -> Icons.Default.EditNote
        LiveCardKind.WEB_INSIGHT -> Icons.Default.FlashlightOn
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = if (isPinned) 0.08f else 0.04f),
        border = BorderStroke(1.dp, if (isPinned) AuroraColors.OrbCyan.copy(alpha = 0.4f) else borderColor.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onLaunch)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AuroraColors.OrbCobalt.copy(alpha = 0.24f))
            ) {
                Icon(icon, contentDescription = null, tint = AuroraColors.OrbCyan, modifier = Modifier.size(18.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onTogglePin) {
                Icon(
                    imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (isPinned) "Unpin $title" else "Pin $title",
                    tint = if (isPinned) AuroraColors.OrbCyan else secondaryText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
