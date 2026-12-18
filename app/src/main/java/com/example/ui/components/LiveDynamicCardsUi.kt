package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.DeviceTelemetryState
import com.example.domain.model.DynamicLiveCard
import com.example.domain.model.LiveCardKind
import com.example.ui.theme.AuroraColors
import com.example.ui.theme.LocalAuroraColors
import com.example.ui.theme.MonoTextStyle

@Composable
fun DynamicLiveCardItem(
    card: DynamicLiveCard,
    telemetry: DeviceTelemetryState,
    focusSecondsRemaining: Int,
    onExecuteAction: (String, String) -> Unit,
    onRefresh: () -> Unit,
    onHandoff: (String) -> Unit,
    darkGlassStyle: Boolean = true,
    isPinned: Boolean? = null,
    onTogglePin: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    onSelectCity: ((String) -> Unit)? = null,
    footerContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val ext = LocalAuroraColors.current
    val context = LocalContext.current
    val cardColor = if (darkGlassStyle) Color(0xDC111524) else ext.surfaceLow.copy(alpha = 0.55f)
    val borderColor = if (darkGlassStyle) Color(0x3D94A3B8) else MaterialTheme.colorScheme.outlineVariant
    val primaryText = if (darkGlassStyle) Color(0xFFFFFFFF) else MaterialTheme.colorScheme.onSurface
    val secondaryText = if (darkGlassStyle) Color(0xFFCBD5E1) else MaterialTheme.colorScheme.onSurfaceVariant
    val tonalChipColor = if (darkGlassStyle) Color.White.copy(alpha = 0.06f) else ext.surfaceHigh.copy(alpha = 0.72f)
    val cardBorder = if (darkGlassStyle) BorderStroke(1.dp, borderColor) else null

    var flashRevealed by remember(card.id) { mutableStateOf(false) }

    val (icon, accentColor) = when (card.kind) {
        LiveCardKind.WEATHER -> Icons.Default.WbSunny to Color(0xFFFBBF24)
        LiveCardKind.MARKET_QUOTE -> {
            val pos = card.market?.isPositive != false
            (if (pos) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown) to
                (if (pos) AuroraColors.OrbEmerald else Color(0xFFF87171))
        }
        LiveCardKind.DEVICE_CONTROL -> Icons.Default.SettingsRemote to AuroraColors.OrbCyan
        LiveCardKind.FOCUS_TIMER -> Icons.Default.Timer to AuroraColors.OrbCobalt
        LiveCardKind.ROUTE_MAP -> Icons.Default.Navigation to AuroraColors.OrbEmerald
        LiveCardKind.FLASHCARD -> Icons.Default.Layers to AuroraColors.OrbViolet
        LiveCardKind.ACTION_SHORTCUT -> Icons.Default.Bolt to AuroraColors.OrbCyan
        LiveCardKind.WEB_INSIGHT -> Icons.Default.Public to AuroraColors.OrbCyan
        LiveCardKind.EARTH_3D -> Icons.Default.Public to AuroraColors.OrbCyan
        LiveCardKind.QUICK_NOTE -> Icons.Default.EditNote to AuroraColors.OrbMagenta
    }

    val ageSec = ((System.currentTimeMillis() - card.updatedAtMillis).coerceAtLeast(0L) / 1000L)
    val freshnessLabel = when {
        !card.isLive -> "CACHED"
        ageSec < 8L -> "LIVE"
        else -> "${ageSec}s"
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cardColor,
        border = cardBorder,
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_card_${card.kind.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(19.dp))
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = card.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (card.subtitle.isNotBlank()) {
                            Text(
                                text = card.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = if (card.isLive) AuroraColors.OrbEmerald.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (card.isLive) AuroraColors.OrbEmerald else secondaryText)
                            )
                            Text(
                                text = freshnessLabel,
                                style = MonoTextStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                color = if (card.isLive) AuroraColors.OrbEmerald else secondaryText
                            )
                        }
                    }

                    if (onTogglePin != null) {
                        val pinned = isPinned == true
                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier.testTag("presenter_pin_button")
                        ) {
                            Icon(
                                imageVector = if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (pinned) "Unpin card from drawer" else "Pin card to drawer",
                                tint = if (pinned) AuroraColors.OrbCyan else secondaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (onDismiss != null) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("presenter_dismiss_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss presenter card",
                                tint = secondaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        IconButton(onClick = onRefresh) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "Refresh ${card.title}",
                                tint = secondaryText,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            // Kind-specific real-time connected body
            when (card.kind) {
                LiveCardKind.MARKET_QUOTE -> {
                    val q = card.market
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = q?.priceFormatted ?: card.primaryValue.ifBlank { "Fetching..." },
                                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = primaryText
                            )
                            Text(
                                text = q?.changePercentFormatted ?: card.secondaryValue,
                                style = MonoTextStyle.copy(fontSize = 12.sp),
                                color = accentColor
                            )
                        }
                        val spark = q?.sparkline ?: listOf(0.55f, 0.48f, 0.50f, 0.40f, 0.35f, 0.25f)
                        Canvas(
                            modifier = Modifier
                                .width(120.dp)
                                .height(46.dp)
                        ) {
                            val path = Path()
                            spark.forEachIndexed { idx, v ->
                                val px = (idx.toFloat() / (spark.size - 1).coerceAtLeast(1)) * size.width
                                val py = size.height * v
                                if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(
                                path = path,
                                color = accentColor,
                                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                }

                LiveCardKind.WEATHER -> {
                    val w = card.weather
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = w?.temperatureText ?: card.primaryValue.ifBlank { "--°" },
                                style = MaterialTheme.typography.displayLarge.copy(fontSize = 42.sp, fontWeight = FontWeight.SemiBold),
                                color = primaryText
                            )
                            Text(
                                text = w?.conditionText ?: card.secondaryValue.ifBlank { "Clear Sky" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = secondaryText
                            )
                        }
                        Canvas(
                            modifier = Modifier
                                .width(150.dp)
                                .height(54.dp)
                        ) {
                            val pts = listOf(0.68f, 0.54f, 0.44f, 0.52f, 0.36f, 0.20f)
                            val strokePath = Path()
                            val fillPath = Path()
                            pts.forEachIndexed { idx, v ->
                                val px = (idx.toFloat() / (pts.size - 1)) * size.width
                                val py = size.height * v
                                if (idx == 0) {
                                    strokePath.moveTo(px, py)
                                    fillPath.moveTo(px, size.height)
                                    fillPath.lineTo(px, py)
                                } else {
                                    val prevX = ((idx - 1).toFloat() / (pts.size - 1)) * size.width
                                    val prevY = size.height * pts[idx - 1]
                                    val cx = (prevX + px) / 2f
                                    strokePath.cubicTo(cx, prevY, cx, py, px, py)
                                    fillPath.cubicTo(cx, prevY, cx, py, px, py)
                                }
                            }
                            fillPath.lineTo(size.width, size.height)
                            fillPath.close()
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color(0x55FB923C), Color.Transparent)
                                )
                            )
                            drawPath(
                                path = strokePath,
                                color = Color(0xFFFBBF24),
                                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WeatherChip(Icons.Default.WaterDrop, "Humidity ${w?.humidityText ?: "--"}", tonalChipColor, cardBorder, primaryText, Modifier.weight(1f))
                        WeatherChip(Icons.Default.Air, "Wind ${w?.windText ?: "--"}", tonalChipColor, cardBorder, primaryText, Modifier.weight(1f))
                        WeatherChip(Icons.Default.WbSunny, w?.airQualityText ?: "AQ Good", tonalChipColor, cardBorder, primaryText, Modifier.weight(1f))
                    }
                }

                LiveCardKind.EARTH_3D -> {
                    val cityKey = card.queryKey.lowercase().ifBlank { card.weather?.cityKey ?: "lagos" }
                    val lonRad = when {
                        cityKey.contains("tokyo") -> 2.437f
                        cityKey.contains("london") -> -0.002f
                        cityKey.contains("new york") -> -1.291f
                        cityKey.contains("paris") -> 0.041f
                        else -> 0.060f
                    }
                    val latRad = when {
                        cityKey.contains("tokyo") -> 0.623f
                        cityKey.contains("london") -> 0.899f
                        cityKey.contains("new york") -> 0.711f
                        cityKey.contains("paris") -> 0.853f
                        else -> 0.112f
                    }
                    val pins = remember {
                        listOf(
                            GlobeCityPin("Lagos", 6.4281, 3.4219, AuroraColors.OrbEmerald),
                            GlobeCityPin("Tokyo", 35.6762, 139.6503, AuroraColors.OrbMagenta),
                            GlobeCityPin("London", 51.5072, -0.1276, AuroraColors.OrbViolet)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF040814))
                    ) {
                        AuroraCesiumEarthView(
                            modifier = Modifier.fillMaxSize(),
                            initialLonRad = lonRad,
                            initialLatRad = latRad,
                            flyZoom = 2.6f,
                            cities = pins,
                            autoRotate = true,
                            compactControls = true
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("lagos" to "Lagos", "tokyo" to "Tokyo", "london" to "London").forEach { (key, label) ->
                                val selected = cityKey.contains(key)
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) AuroraColors.OrbCobalt.copy(alpha = 0.35f) else tonalChipColor,
                                    border = BorderStroke(1.dp, if (selected) AuroraColors.OrbCyan else borderColor),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable {
                                            if (onSelectCity != null) onSelectCity(key) else onHandoff("Show me $label in 3D")
                                        }
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = primaryText,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                        if (card.weather != null) {
                            Text(
                                text = card.weather.temperatureText,
                                style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                color = AuroraColors.OrbCyan
                            )
                        }
                    }
                }

                LiveCardKind.DEVICE_CONTROL -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = if (darkGlassStyle) 0.06f else 0.04f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = AuroraColors.OrbEmerald, modifier = Modifier.size(16.dp))
                                Text("${telemetry.batteryPercent}%", style = MonoTextStyle, color = primaryText)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = if (darkGlassStyle) 0.06f else 0.04f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Wifi, contentDescription = null, tint = AuroraColors.OrbCyan, modifier = Modifier.size(16.dp))
                                Text(telemetry.networkLabel, style = MaterialTheme.typography.labelLarge, color = primaryText, maxLines = 1)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = if (darkGlassStyle) 0.06f else 0.04f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = AuroraColors.OrbViolet, modifier = Modifier.size(16.dp))
                                Text("${telemetry.mediaVolumePercent}%", style = MonoTextStyle, color = primaryText)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onExecuteAction("flashlight_toggle", "") },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (telemetry.flashlightOn) AuroraColors.OrbCyan else AuroraColors.DarkPrimaryContainer,
                                contentColor = if (telemetry.flashlightOn) Color(0xFF06101E) else Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.FlashlightOn, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (telemetry.flashlightOn) "Torch ON" else "Torch OFF", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = { onExecuteAction("volume_down", "") },
                            shape = CircleShape,
                            border = cardBorder,
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = tonalChipColor),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("Vol -", style = MaterialTheme.typography.labelSmall, color = primaryText)
                        }
                        OutlinedButton(
                            onClick = { onExecuteAction("volume_up", "") },
                            shape = CircleShape,
                            border = cardBorder,
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = tonalChipColor),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("Vol +", style = MaterialTheme.typography.labelSmall, color = primaryText)
                        }
                    }
                }

                LiveCardKind.FOCUS_TIMER -> {
                    val activeSecs = if (focusSecondsRemaining > 0) focusSecondsRemaining else card.timerSeconds.coerceAtLeast(300)
                    val mins = (activeSecs / 60).toString().padStart(2, '0')
                    val secs = (activeSecs % 60).toString().padStart(2, '0')
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$mins:$secs",
                            style = MonoTextStyle.copy(fontSize = 34.sp, fontWeight = FontWeight.SemiBold),
                            color = primaryText
                        )
                        Button(
                            onClick = { onExecuteAction("set_timer", activeSecs.toString()) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = AuroraColors.DarkPrimaryContainer, contentColor = Color.White)
                        ) {
                            Text("Sync System Clock", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                LiveCardKind.FLASHCARD -> {
                    val fc = card.flashcard
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (darkGlassStyle) Color.White.copy(alpha = 0.06f) else ext.surfaceContainer.copy(alpha = 0.75f),
                        border = if (darkGlassStyle) BorderStroke(1.dp, AuroraColors.OrbViolet.copy(alpha = 0.4f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { flashRevealed = !flashRevealed }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (flashRevealed) "ANSWER (Tap to hide)" else "QUESTION (Tap to reveal)",
                                style = MonoTextStyle.copy(fontSize = 10.sp),
                                color = AuroraColors.OrbCyan
                            )
                            Text(
                                text = if (flashRevealed) (fc?.back ?: card.secondaryValue) else (fc?.front ?: card.primaryValue),
                                style = MaterialTheme.typography.bodyMedium,
                                color = primaryText
                            )
                        }
                    }
                }

                LiveCardKind.ROUTE_MAP -> {
                    val r = card.route
                    if (r != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF040814))
                        ) {
                            AuroraGoogleMapViewport(
                                mapData = r,
                                activeStepId = 1,
                                tilted = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Text(
                            text = "${r.distance} · ${r.eta} · ${r.traffic}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AuroraColors.OrbEmerald
                        )
                    } else {
                        Text(card.secondaryValue.ifBlank { card.primaryValue }, style = MaterialTheme.typography.bodyMedium, color = primaryText)
                    }
                }

                LiveCardKind.QUICK_NOTE,
                LiveCardKind.ACTION_SHORTCUT,
                LiveCardKind.WEB_INSIGHT -> {
                    if (card.primaryValue.isNotBlank()) {
                        Text(card.primaryValue, style = MaterialTheme.typography.titleMedium, color = primaryText)
                    }
                    if (card.secondaryValue.isNotBlank()) {
                        Text(card.secondaryValue, style = MaterialTheme.typography.bodyMedium, color = secondaryText)
                    }
                    if (card.details.isNotEmpty()) {
                        card.details.forEach { d ->
                            Text("• $d", style = MaterialTheme.typography.labelSmall, color = secondaryText)
                        }
                    }
                }
            }

            // Card Footer Actions
            if (card.actionCommand.isNotBlank() && card.actionCommand != "none" || card.sourceUrl.isNotBlank()) {
                HorizontalDivider(color = borderColor.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (card.actionCommand.isNotBlank() && card.actionCommand != "none") {
                        Button(
                            onClick = { onExecuteAction(card.actionCommand, card.queryKey) },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AuroraColors.DarkPrimaryContainer, contentColor = Color.White)
                        ) {
                            Text(card.actionLabel.ifBlank { "Run Action" }, style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (card.secondaryActionCommand.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onExecuteAction(card.secondaryActionCommand, card.queryKey) },
                                shape = CircleShape,
                                border = cardBorder,
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = tonalChipColor),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(card.secondaryActionLabel.ifBlank { "Settings" }, style = MaterialTheme.typography.labelSmall, color = primaryText)
                            }
                        }
                        if (card.sourceUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(card.sourceUrl))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                shape = CircleShape,
                                border = cardBorder,
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = tonalChipColor),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open source link", tint = AuroraColors.OrbCyan, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Source", style = MaterialTheme.typography.labelSmall, color = AuroraColors.OrbCyan)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onHandoff("Analyze ${card.title} in detail") },
                                shape = CircleShape,
                                border = cardBorder,
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = tonalChipColor),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Deep Dive ↗", style = MaterialTheme.typography.labelSmall, color = AuroraColors.OrbCyan)
                            }
                        }
                    }
                }
            }

            if (footerContent != null) {
                footerContent()
            }
        }
    }
}

@Composable
private fun WeatherChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bgColor: Color,
    border: BorderStroke?,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = bgColor,
        border = border,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = AuroraColors.OrbCyan, modifier = Modifier.size(13.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
