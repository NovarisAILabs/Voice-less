package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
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
    AuroraMapLibreGlobeView(
        modifier = modifier,
        initialLonRad = initialLonRad,
        initialLatRad = initialLatRad,
        flyZoom = flyZoom,
        cities = cities,
        routeArc = routeArc,
        autoRotate = autoRotate
    )
}

@Composable
fun Aurora3DFallbackCanvas(
    modifier: Modifier = Modifier,
    initialLonRad: Float = 0.08f,
    initialLatRad: Float = 0.15f,
    flyZoom: Float = 1.65f,
    cities: List<GlobeCityPin> = defaultGlobeCities,
    routeArc: Pair<MapPoint, MapPoint>? = null,
    autoRotate: Boolean = true
) {
    val animBaseLon by animateFloatAsState(
        targetValue = initialLonRad,
        animationSpec = tween(950),
        label = "globe_base_lon"
    )
    val animBaseLat by animateFloatAsState(
        targetValue = initialLatRad,
        animationSpec = tween(950),
        label = "globe_base_lat"
    )
    val targetZoomScale = remember(flyZoom) {
        (1.0f + ((flyZoom - 1.65f).coerceIn(0f, 8f) * 0.055f)).coerceIn(1.0f, 1.38f)
    }
    val zoomScale by animateFloatAsState(
        targetValue = targetZoomScale,
        animationSpec = tween(950),
        label = "globe_zoom"
    )

    var dragLonOffset by remember { mutableFloatStateOf(0f) }
    var dragLatOffset by remember { mutableFloatStateOf(0f) }
    var autoSpinOffset by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(initialLonRad, initialLatRad) {
        dragLonOffset = 0f
        dragLatOffset = 0f
        autoSpinOffset = 0f
    }

    LaunchedEffect(autoRotate) {
        while (autoRotate) {
            if (isDragging == 0f) {
                autoSpinOffset += 0.006f
            }
            delay(20)
        }
    }

    val rotLon = animBaseLon + dragLonOffset + autoSpinOffset
    val rotLat = (animBaseLat + dragLatOffset).coerceIn(-1.1f, 1.1f)

    Canvas(
        modifier = modifier
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0A1633), Color(0xFF040814), Color(0xFF02040A))
                )
            )
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { isDragging = 1f },
                    onDragEnd = { isDragging = 0f },
                    onDragCancel = { isDragging = 0f }
                ) { change, dragAmount ->
                    change.consume()
                    dragLonOffset -= dragAmount.x * 0.007f
                    dragLatOffset = (dragLatOffset + dragAmount.y * 0.007f).coerceIn(-1.0f, 1.0f)
                }
            }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = min(size.width, size.height) * 0.43f * zoomScale

        // Subtle deep-space starfield
        globeStars.forEach { (sx, sy, sr, alpha) ->
            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = sr,
                center = Offset(size.width * sx, size.height * sy)
            )
        }

        // Rayleigh atmospheric outer halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x6638BDF8), Color(0x222563EB), Color.Transparent),
                center = Offset(cx, cy),
                radius = r * 1.28f
            ),
            radius = r * 1.28f,
            center = Offset(cx, cy)
        )

        // Sunlit 3D Ocean sphere with atmospheric limb darkening
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF38BDF8).copy(alpha = 0.28f),
                    Color(0xFF1D4ED8),
                    Color(0xFF0F2D6B),
                    Color(0xFF061539)
                ),
                center = Offset(cx - r * 0.30f, cy - r * 0.28f),
                radius = r * 1.25f
            ),
            radius = r,
            center = Offset(cx, cy)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF2563EB), Color(0xFF0D2862), Color(0xFF050F2B)),
                center = Offset(cx - r * 0.25f, cy - r * 0.22f),
                radius = r * 1.08f
            ),
            radius = r,
            center = Offset(cx, cy)
        )

        fun project(latDeg: Double, lonDeg: Double): Triple<Float, Float, Float> {
            val lat = latDeg * PI / 180.0
            val lon = lonDeg * PI / 180.0 - rotLon.toDouble()
            val cosLat = cos(lat)
            val x = cosLat * sin(lon)
            val y = sin(lat) * cos(rotLat.toDouble()) - cosLat * cos(lon) * sin(rotLat.toDouble())
            val z = sin(lat) * sin(rotLat.toDouble()) + cosLat * cos(lon) * cos(rotLat.toDouble())
            return Triple((cx + x * r).toFloat(), (cy - y * r).toFloat(), z.toFloat())
        }

        fun projectClamped(latDeg: Double, lonDeg: Double): Pair<Offset, Float> {
            val (px, py, pz) = project(latDeg, lonDeg)
            return if (pz >= 0f) {
                Offset(px, py) to pz
            } else {
                val dx = px - cx
                val dy = py - cy
                val d = hypot(dx, dy).coerceAtLeast(0.001f)
                Offset(cx + (dx / d) * r * 0.995f, cy + (dy / d) * r * 0.995f) to pz
            }
        }

        // Latitude parallels & longitude meridians
        for (lat in -60..60 step 30) {
            val path = Path()
            var started = false
            for (lon in -180..180 step 10) {
                val (px, py, pz) = project(lat.toDouble(), lon.toDouble())
                if (pz > 0f) {
                    if (!started) {
                        path.moveTo(px, py)
                        started = true
                    } else {
                        path.lineTo(px, py)
                    }
                } else {
                    started = false
                }
            }
            drawPath(path, color = Color(0x2893C5FD), style = Stroke(width = 1.1f))
        }
        for (lon in -150..180 step 30) {
            val path = Path()
            var started = false
            for (lat in -80..80 step 10) {
                val (px, py, pz) = project(lat.toDouble(), lon.toDouble())
                if (pz > 0f) {
                    if (!started) {
                        path.moveTo(px, py)
                        started = true
                    } else {
                        path.lineTo(px, py)
                    }
                } else {
                    started = false
                }
            }
            drawPath(path, color = Color(0x2493C5FD), style = Stroke(width = 1.1f))
        }

        // Terrestrial green/emerald continents projected strictly onto the front hemisphere
        for (poly in globeContinents) {
            val path = Path()
            var frontPoints = 0
            poly.forEachIndexed { idx, (lon, lat) ->
                val (pt, pz) = projectClamped(lat, lon)
                if (pz > 0.02f) frontPoints++
                if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
            }
            if (frontPoints >= 2) {
                path.close()
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xD934D399), Color(0xCC10B981), Color(0xBF059669)),
                        start = Offset(cx - r, cy - r),
                        end = Offset(cx + r, cy + r)
                    )
                )
                drawPath(
                    path = path,
                    color = Color(0xBB6EE7B7),
                    style = Stroke(width = 1.6f, join = StrokeJoin.Round)
                )
            }
        }

        // Atmospheric drifting cloud bands
        for (cloudBand in globeClouds) {
            val cloudPath = Path()
            var started = false
            cloudBand.forEach { (lon, lat) ->
                val (px, py, pz) = project(lat, lon)
                if (pz > 0.05f) {
                    if (!started) {
                        cloudPath.moveTo(px, py)
                        started = true
                    } else {
                        cloudPath.lineTo(px, py)
                    }
                } else {
                    started = false
                }
            }
            drawPath(
                path = cloudPath,
                color = Color.White.copy(alpha = 0.22f),
                style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Sunlit specular gloss & night-side terminator vignette
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(cx - r * 0.35f, cy - r * 0.32f),
                radius = r * 0.72f
            ),
            radius = r,
            center = Offset(cx, cy)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color(0x6B020617)),
                center = Offset(cx - r * 0.15f, cy - r * 0.15f),
                radius = r * 1.05f
            ),
            radius = r,
            center = Offset(cx, cy)
        )

        // Optional 3D Route Arc
        if (routeArc != null) {
            val (a, b) = routeArc
            val arcPath = Path()
            var started = false
            for (step in 0..24) {
                val t = step / 24.0
                val lat = a.lat + (b.lat - a.lat) * t
                val lon = a.lon + (b.lon - a.lon) * t
                val lift = 1.0 + sin(t * PI) * 0.11
                val (px, py, pz) = project(lat, lon)
                val lx = cx + (px - cx) * lift.toFloat()
                val ly = cy + (py - cy) * lift.toFloat()
                if (pz > -0.1f) {
                    if (!started) {
                        arcPath.moveTo(lx, ly)
                        started = true
                    } else {
                        arcPath.lineTo(lx, ly)
                    }
                }
            }
            drawPath(
                path = arcPath,
                color = AuroraColors.OrbCyan,
                style = Stroke(width = 4.5f, cap = StrokeCap.Round)
            )
        }

        // Glowing city pins on visible front hemisphere
        cities.forEach { city ->
            val (px, py, pz) = project(city.lat, city.lon)
            if (pz > 0.04f) {
                drawCircle(color = city.color.copy(alpha = 0.35f), radius = 15f, center = Offset(px, py))
                drawCircle(color = city.color, radius = 7.5f, center = Offset(px, py))
                drawCircle(
                    color = Color.White.copy(alpha = 0.95f),
                    radius = 7.5f,
                    center = Offset(px, py),
                    style = Stroke(width = 2.2f)
                )
            }
        }

        // Crisp atmospheric rim highlight
        drawCircle(
            color = Color(0x8C7DD3FC),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 2.2f)
        )
    }
}

private val defaultGlobeCities = listOf(
    GlobeCityPin("Benin City", 6.33, 5.60, AuroraColors.OrbCyan),
    GlobeCityPin("Lagos", 6.43, 3.42, AuroraColors.OrbEmerald),
    GlobeCityPin("London", 51.5, -0.12, AuroraColors.OrbViolet),
    GlobeCityPin("New York", 40.71, -74.0, AuroraColors.OrbCobalt),
    GlobeCityPin("Tokyo", 35.67, 139.65, AuroraColors.OrbMagenta)
)

private data class GlobeStar(val x: Float, val y: Float, val r: Float, val a: Float)

private val globeStars = listOf(
    GlobeStar(0.08f, 0.14f, 1.8f, 0.65f),
    GlobeStar(0.19f, 0.78f, 1.4f, 0.45f),
    GlobeStar(0.28f, 0.22f, 2.0f, 0.55f),
    GlobeStar(0.76f, 0.16f, 1.7f, 0.70f),
    GlobeStar(0.88f, 0.34f, 1.5f, 0.50f),
    GlobeStar(0.83f, 0.81f, 2.1f, 0.60f),
    GlobeStar(0.12f, 0.48f, 1.3f, 0.40f),
    GlobeStar(0.66f, 0.88f, 1.6f, 0.52f),
    GlobeStar(0.92f, 0.66f, 1.4f, 0.48f)
)

private val globeContinents = listOf(
    // Africa
    listOf(-17.0 to 15.0, -13.0 to 28.0, -5.5 to 35.8, 10.5 to 37.0, 22.0 to 32.5, 32.5 to 31.2, 39.0 to 21.0, 43.0 to 12.0, 51.2 to 11.8, 41.0 to -2.0, 40.5 to -11.0, 35.0 to -24.5, 28.0 to -33.0, 18.5 to -34.5, 14.5 to -22.5, 11.5 to -6.0, 9.5 to 4.0, 3.0 to 6.4, -7.5 to 4.5, -13.5 to 8.5),
    // Madagascar
    listOf(44.5 to -25.0, 47.0 to -24.0, 50.0 to -15.5, 49.0 to -12.5, 44.0 to -19.0),
    // Europe
    listOf(-9.2 to 37.0, -9.0 to 43.0, -2.0 to 43.5, -4.5 to 48.3, 2.0 to 51.0, 8.5 to 54.0, 10.0 to 57.5, 5.0 to 60.5, 16.0 to 69.0, 28.0 to 70.5, 32.0 to 66.0, 30.0 to 60.0, 22.0 to 54.5, 19.0 to 49.0, 28.5 to 44.0, 24.0 to 38.0, 16.0 to 38.5, 12.5 to 42.5, 7.0 to 43.5, 3.0 to 42.5),
    // UK & Ireland
    listOf(-5.5 to 50.1, -3.0 to 54.0, -5.0 to 58.5, -1.8 to 57.6, 1.5 to 52.5, 1.2 to 51.1),
    // Asia
    listOf(34.0 to 36.0, 36.0 to 41.5, 45.0 to 43.0, 54.0 to 54.0, 68.0 to 68.0, 104.0 to 75.5, 140.0 to 72.0, 170.0 to 66.0, 162.0 to 56.0, 141.0 to 52.0, 132.0 to 42.5, 124.0 to 38.5, 121.0 to 31.5, 114.0 to 22.3, 108.0 to 16.5, 104.0 to 9.5, 100.5 to 13.5, 96.0 to 16.0, 90.0 to 22.0, 80.5 to 13.0, 77.5 to 8.2, 72.5 to 19.0, 67.0 to 25.0, 56.5 to 26.5, 49.0 to 29.0, 43.5 to 13.0, 35.0 to 29.5),
    // Japan
    listOf(130.5 to 31.5, 135.5 to 34.5, 140.5 to 36.0, 141.5 to 41.0, 145.0 to 43.5, 140.0 to 44.5, 136.5 to 37.5, 131.0 to 34.0),
    // North America
    listOf(-166.0 to 65.0, -156.0 to 71.0, -125.0 to 70.0, -95.0 to 69.0, -64.0 to 62.0, -56.0 to 52.0, -67.0 to 44.5, -75.0 to 35.5, -80.5 to 25.5, -82.5 to 28.5, -90.0 to 29.0, -97.0 to 26.0, -96.0 to 19.0, -87.0 to 21.0, -83.5 to 10.0, -78.5 to 8.5, -85.0 to 11.0, -93.0 to 15.0, -105.0 to 20.0, -112.0 to 28.0, -117.0 to 32.5, -124.5 to 40.5, -124.0 to 49.0, -135.0 to 57.5, -151.0 to 60.0),
    // Greenland
    listOf(-52.0 to 60.5, -43.0 to 60.0, -20.0 to 71.0, -22.0 to 81.5, -55.0 to 81.0, -68.0 to 76.0, -54.0 to 68.0),
    // South America
    listOf(-78.0 to 9.5, -72.0 to 11.5, -62.0 to 10.5, -50.0 to 1.0, -35.0 to -6.0, -38.5 to -13.0, -41.0 to -22.0, -48.5 to -28.0, -54.0 to -34.0, -63.0 to -41.0, -67.5 to -52.5, -72.0 to -54.0, -74.5 to -44.0, -71.5 to -33.0, -70.5 to -18.5, -77.5 to -12.0, -81.0 to -4.5, -79.5 to 2.0),
    // Australia
    listOf(114.0 to -22.0, 122.0 to -17.0, 131.0 to -12.0, 137.0 to -14.5, 142.5 to -11.0, 149.0 to -20.5, 153.5 to -27.5, 150.0 to -37.5, 144.5 to -38.5, 137.0 to -35.5, 129.0 to -31.8, 121.0 to -34.0, 115.0 to -34.0, 113.5 to -26.0)
)

private val globeClouds = listOf(
    listOf(-45.0 to 22.0, -25.0 to 26.0, -5.0 to 21.0, 12.0 to 18.0),
    listOf(65.0 to 12.0, 88.0 to 16.0, 115.0 to 19.0, 138.0 to 26.0),
    listOf(-120.0 to 36.0, -95.0 to 40.0, -72.0 to 34.0),
    listOf(-62.0 to -18.0, -42.0 to -24.0, -18.0 to -28.0),
    listOf(15.0 to -38.0, 42.0 to -42.0, 74.0 to -36.0)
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
    val primaryBar = Color(0xFF2563EB)
    val secondaryBar = if (ext.isDark) Color(0xFF5EEAD4) else Color(0xFF0F766E)
    val donutColors = listOf(Color(0xFF2563EB), Color(0xFF5EEAD4), Color(0xFF8CA8FF), Color(0xFFFFB596))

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
