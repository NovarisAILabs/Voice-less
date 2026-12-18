package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.domain.model.ChartSeries
import com.example.domain.model.MapPoint
import com.example.domain.model.OrbState
import com.example.domain.model.SpatialMapData
import com.example.ui.theme.AuroraColors
import com.example.ui.theme.LocalAuroraColors
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

data class GlobeCityPin(
    val name: String,
    val lat: Double,
    val lon: Double,
    val color: Color
)

@Composable
fun Aurora3DGlobeCanvas(
    modifier: Modifier = Modifier,
    initialLonRad: Float = 0.08f,
    initialLatRad: Float = 0.15f,
    flyZoom: Float = 1.65f,
    cities: List<GlobeCityPin> = defaultGlobeCities,
    routeArc: Pair<MapPoint, MapPoint>? = null,
    autoRotate: Boolean = true
) {
    AuroraCesiumEarthView(
        initialLonRad = initialLonRad,
        initialLatRad = initialLatRad,
        flyZoom = flyZoom,
        cities = cities,
        routeArc = routeArc,
        autoRotate = autoRotate,
        compactControls = true,
        modifier = modifier
    )
}

internal val defaultGlobeCities = listOf(
    GlobeCityPin("Benin City", 6.33, 5.60, AuroraColors.OrbCyan),
    GlobeCityPin("Lagos", 6.43, 3.42, AuroraColors.OrbEmerald),
    GlobeCityPin("London", 51.5, -0.12, AuroraColors.OrbViolet),
    GlobeCityPin("New York", 40.71, -74.0, AuroraColors.OrbCobalt),
    GlobeCityPin("Tokyo", 35.67, 139.65, AuroraColors.OrbMagenta)
)

@Composable
fun Aurora2DMapCanvas(
    mapData: SpatialMapData,
    activeStepId: Int,
    tilted: Boolean = false,
    simProgress: Float = 0f,
    isSimulating: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.background(Color(0xFF16202E))) {
        val w = size.width
        val h = size.height
        val tiltScale = if (tilted) 0.85f else 1f

        // Grid streets
        val stepPx = 36.dp.toPx()
        var x = 0f
        while (x < w) {
            drawLine(Color(0x1E94A3B8), Offset(x, 0f), Offset(x, h), strokeWidth = 1.2f)
            x += stepPx
        }
        var y = 0f
        while (y < h) {
            drawLine(Color(0x1E94A3B8), Offset(0f, y), Offset(w, y), strokeWidth = 1.2f)
            y += stepPx * tiltScale
        }

        // Arterial roads
        drawLine(Color(0x3094A3B8), Offset(w * 0.22f, 0f), Offset(w * 0.32f, h), strokeWidth = 7f)
        drawLine(Color(0x3094A3B8), Offset(w * 0.65f, 0f), Offset(w * 0.58f, h), strokeWidth = 5f)

        // Route curve
        val start = Offset(w * 0.14f, h * 0.74f)
        val c1 = Offset(w * 0.36f, h * 0.56f)
        val c2 = Offset(w * 0.64f, h * 0.44f)
        val end = Offset(w * 0.86f, h * 0.26f)

        val routePath = Path().apply {
            moveTo(start.x, start.y)
            cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
        }
        drawPath(routePath, color = AuroraColors.OrbCobalt, style = Stroke(width = 10f, cap = StrokeCap.Round))
        drawPath(routePath, color = Color(0xFF93C5FD), style = Stroke(width = 4f, cap = StrokeCap.Round))

        // Waypoint pins
        mapData.pins.forEachIndexed { idx, pin ->
            val px = w * pin.xFraction
            val py = h * pin.yFraction
            val highlighted = activeStepId == idx + 2
            drawCircle(
                color = if (highlighted) Color(0xFFF59E0B) else Color(0xFF94A3B8),
                radius = if (highlighted) 11f else 7f,
                center = Offset(px, py)
            )
            drawCircle(
                color = Color(0xFF0F172A),
                radius = if (highlighted) 11f else 7f,
                center = Offset(px, py),
                style = Stroke(width = 2.5f)
            )
        }

        // Origin & Destination markers
        drawCircle(AuroraColors.OrbCyan, radius = 12f, center = start)
        drawCircle(Color.White, radius = 12f, center = start, style = Stroke(width = 3.5f))
        drawCircle(AuroraColors.OrbEmerald, radius = 13f, center = end)
        drawCircle(Color.White, radius = 13f, center = end, style = Stroke(width = 3.5f))

        // Live simulated vehicle dot
        if (isSimulating) {
            val t = simProgress.coerceIn(0f, 1f)
            val vx = start.x + (end.x - start.x) * t
            val vy = start.y + (end.y - start.y) * t
            drawCircle(Color(0x403B82F6), radius = 22f, center = Offset(vx, vy))
            drawCircle(Color.White, radius = 10f, center = Offset(vx, vy))
            drawCircle(AuroraColors.OrbCobalt, radius = 6f, center = Offset(vx, vy))
        }
    }
}

@Composable
fun AuroraChartCanvas(
    chartType: String, // "bar", "line", "doughnut"
    labels: List<String>,
    series: List<ChartSeries>,
    modifier: Modifier = Modifier
) {
    val ext = LocalAuroraColors.current
    val gridColor = if (ext.isDark) Color(0x55434655) else Color(0x70C3C6D7)
    val primaryBar = if (ext.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val secondaryBar = if (ext.isDark) Color(0xFF5EEAD4) else Color(0xFF0F766E)
    val donutColors = if (ext.isDark) {
        listOf(Color(0xFF60A5FA), Color(0xFF5EEAD4), Color(0xFFA5B4FC), Color(0xFFFDBA74))
    } else {
        listOf(Color(0xFF2563EB), Color(0xFF0F766E), Color(0xFF7C3AED), Color(0xFFEA580C))
    }

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            val maxVal = (series.flatMap { it.values }.maxOrNull() ?: 1.0).coerceAtLeast(1.0).toFloat()
            val w = size.width
            val h = size.height

            if (chartType == "doughnut") {
                val values = series.firstOrNull()?.values ?: emptyList()
                val total = values.sum().coerceAtLeast(1.0).toFloat()
                val diameter = min(w, h) * 0.85f
                val topLeft = Offset((w - diameter) / 2f, (h - diameter) / 2f)
                var startAngle = -90f
                values.forEachIndexed { idx, v ->
                    val sweep = (v.toFloat() / total) * 360f
                    drawArc(
                        color = donutColors[idx % donutColors.size],
                        startAngle = startAngle,
                        sweepAngle = sweep - 3f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(diameter, diameter),
                        style = Stroke(width = 28.dp.toPx(), cap = StrokeCap.Butt)
                    )
                    startAngle += sweep
                }
            } else {
                // Horizontal grid lines
                for (i in 0..3) {
                    val y = h * (i / 3f)
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.2f)
                }

                val count = labels.size.coerceAtLeast(1)
                if (chartType == "bar") {
                    val groupW = w / count
                    val barW = groupW * 0.26f
                    labels.indices.forEach { idx ->
                        val s0 = series.getOrNull(0)?.values?.getOrNull(idx)?.toFloat() ?: 0f
                        val s1 = series.getOrNull(1)?.values?.getOrNull(idx)?.toFloat() ?: 0f
                        val h0 = (s0 / maxVal) * (h * 0.9f)
                        val h1 = (s1 / maxVal) * (h * 0.9f)
                        val gx = idx * groupW + groupW * 0.2f
                        drawRoundRect(
                            color = primaryBar,
                            topLeft = Offset(gx, h - h0),
                            size = Size(barW, h0),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                        drawRoundRect(
                            color = secondaryBar,
                            topLeft = Offset(gx + barW + 6.dp.toPx(), h - h1),
                            size = Size(barW, h1),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                } else {
                    // Line chart
                    series.forEachIndexed { sIdx, s ->
                        val color = if (sIdx == 0) primaryBar else secondaryBar
                        val path = Path()
                        s.values.forEachIndexed { idx, v ->
                            val px = if (count == 1) w / 2f else (idx.toFloat() / (count - 1)) * (w - 24f) + 12f
                            val py = h - (v.toFloat() / maxVal) * (h * 0.88f)
                            if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            drawCircle(color, radius = 5.dp.toPx(), center = Offset(px, py))
                        }
                        drawPath(path, color = color, style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
                    }
                }
            }
        }

        // X-axis labels + Legend
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            labels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            series.forEachIndexed { idx, s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (idx == 0) primaryBar else secondaryBar)
                    )
                    Text(
                        text = s.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun FluidAuroraOrb(
    orbState: OrbState,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "aurora_orb")
    val spinDuration = when (orbState) {
        OrbState.IDLE -> 9000
        OrbState.LISTENING -> 3200
        OrbState.THINKING -> 1100
        OrbState.SPEAKING -> 2200
    }
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(spinDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_spin"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (orbState == OrbState.IDLE) 2000 else 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breathe"
    )

    val haloColors = when (orbState) {
        OrbState.THINKING -> listOf(AuroraColors.OrbCyan, Color(0xFF6366F1), AuroraColors.OrbViolet, AuroraColors.OrbCyan)
        OrbState.SPEAKING -> listOf(AuroraColors.OrbEmerald, AuroraColors.OrbCyan, Color(0xFF818CF8), AuroraColors.OrbEmerald)
        else -> listOf(AuroraColors.OrbCobalt, AuroraColors.OrbViolet, AuroraColors.OrbMagenta, AuroraColors.OrbTeal, AuroraColors.OrbCobalt)
    }

    val liveScale = breathe + (audioLevel * 0.14f)
    val stateDesc = when (orbState) {
        OrbState.IDLE -> "AURORA orb idle, tap to listen"
        OrbState.LISTENING -> "AURORA orb listening"
        OrbState.THINKING -> "AURORA orb thinking"
        OrbState.SPEAKING -> "AURORA orb speaking"
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Left wave bars
        WaveBarsGroup(orbState = orbState, audioLevel = audioLevel, phaseOffset = 0f)

        // Fluid Orb Shell
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(104.dp)
                .testTag("aurora_orb_button")
                .semantics { contentDescription = stateDesc }
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
        ) {
            // Outer blurred halo
            Canvas(
                modifier = Modifier
                    .size((88 * liveScale).dp)
                    .blur(18.dp)
            ) {
                rotate(rotation) {
                    drawCircle(
                        brush = Brush.sweepGradient(haloColors),
                        alpha = if (orbState == OrbState.IDLE) 0.48f else 0.92f
                    )
                }
            }

            // Core glassmorphic plasma sphere
            Canvas(modifier = Modifier.size((72 * (1f + audioLevel * 0.08f)).dp)) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.92f),
                            Color(0xFF60A5FA).copy(alpha = 0.85f),
                            Color(0xFF8B5CF6).copy(alpha = 0.90f),
                            Color(0xFF0F172A).copy(alpha = 0.95f)
                        ),
                        center = Offset(size.width * 0.32f, size.height * 0.28f),
                        radius = size.minDimension * 0.72f
                    )
                )
                rotate(-rotation * 1.3f) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            haloColors.map { it.copy(alpha = 0.55f) }
                        )
                    )
                }
                drawCircle(
                    color = Color.White.copy(alpha = 0.32f),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }

        // Right wave bars
        WaveBarsGroup(orbState = orbState, audioLevel = audioLevel, phaseOffset = 0.4f)
    }
}

@Composable
private fun WaveBarsGroup(
    orbState: OrbState,
    audioLevel: Float,
    phaseOffset: Float
) {
    val transition = rememberInfiniteTransition(label = "wave_bars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "wave_phase"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(28.dp)
    ) {
        listOf(0f, 1.1f, 2.2f).forEach { barOffset ->
            val h = if (orbState == OrbState.IDLE) {
                5.dp
            } else {
                val factor = (sin((phase + barOffset + phaseOffset).toDouble()) + 1.0) / 2.0
                (6f + (factor.toFloat() * 14f + audioLevel * 10f)).coerceAtMost(26f).dp
            }
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(h)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color.White.copy(alpha = if (orbState == OrbState.IDLE) 0.35f else 0.9f))
            )
        }
    }
}
