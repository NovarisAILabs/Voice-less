package com.example.domain.navigation

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/** A road route returned by an OSRM-compatible routing backend. Coordinates are latitude/longitude. */
data class AuroraRoadRoute(
    val distanceMeters: Double,
    val durationSeconds: Double,
    val geometry: List<RouteCoordinate>,
    val steps: List<AuroraRouteStep>
) {
    val distanceLabel: String
        get() = if (distanceMeters >= 1_000) "${"%.1f".format(distanceMeters / 1_000)} km"
        else "${distanceMeters.roundToInt()} m"

    val durationLabel: String
        get() {
            val minutes = (durationSeconds / 60).roundToInt().coerceAtLeast(1)
            val hours = minutes / 60
            return if (hours > 0) "${hours} hr ${minutes % 60} min" else "${minutes} min"
        }
}

data class RouteCoordinate(val latitude: Double, val longitude: Double)

data class AuroraRouteStep(
    val instruction: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val maneuverType: String,
    val modifier: String?,
    val maneuverLocation: RouteCoordinate? = null
)

/**
 * Requests real road-network directions from an OSRM-compatible service.
 *
 * The public OSRM demo endpoint is provided as a development default only. It has
 * no production SLA; deploy a permitted, rate-limited routing backend for production.
 */
class AuroraRoutingClient(
    private val baseUrl: String = "https://router.project-osrm.org"
) {
    suspend fun getDrivingRoute(
        origin: RouteCoordinate,
        destination: RouteCoordinate
    ): Result<AuroraRoadRoute> = withContext(Dispatchers.IO) {
        runCatching {
            require(origin.latitude in -90.0..90.0 && destination.latitude in -90.0..90.0)
            require(origin.longitude in -180.0..180.0 && destination.longitude in -180.0..180.0)

            val coordinates = "${origin.longitude},${origin.latitude};${destination.longitude},${destination.latitude}"
            val uri = Uri.parse(baseUrl.trimEnd('/') + "/route/v1/driving/" + coordinates)
                .buildUpon()
                .appendQueryParameter("overview", "full")
                .appendQueryParameter("geometries", "geojson")
                .appendQueryParameter("steps", "true")
                .appendQueryParameter("alternatives", "true")
                .appendQueryParameter("continue_straight", "default")
                .build()

            val connection = (URL(uri.toString()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "AURORA-Android/1.0")
            }

            try {
                val status = connection.responseCode
                val body = (if (status in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                check(status in 200..299) { "Routing service returned HTTP $status" }

                val root = JSONObject(body)
                check(root.optString("code") == "Ok") {
                    when (root.optString("code")) {
                        "NoRoute" -> "No drivable route was found between these locations."
                        "NoSegment" -> "One of the locations is too far from a routable road."
                        else -> root.optString("message", "The routing service could not calculate this route.")
                    }
                }
                val routes = root.getJSONArray("routes")
                check(routes.length() > 0) { "No route alternatives were returned." }
                val route = routes.getJSONObject(0)
                val geometry = route.getJSONObject("geometry").getJSONArray("coordinates")
                val points = buildList {
                    for (index in 0 until geometry.length()) {
                        val point = geometry.getJSONArray(index)
                        add(RouteCoordinate(point.getDouble(1), point.getDouble(0)))
                    }
                }
                check(points.size >= 2) { "The routing service returned incomplete route geometry." }

                val steps = buildList {
                    val legs = route.getJSONArray("legs")
                    for (legIndex in 0 until legs.length()) {
                        val legSteps = legs.getJSONObject(legIndex).getJSONArray("steps")
                        for (stepIndex in 0 until legSteps.length()) {
                            val step = legSteps.getJSONObject(stepIndex)
                            val maneuver = step.optJSONObject("maneuver") ?: JSONObject()
                            val type = maneuver.optString("type", "continue")
                            val modifier = maneuver.optString("modifier").takeIf { it.isNotBlank() }
                            val name = step.optString("name").ifBlank { "the road" }
                            val instruction = when (type) {
                                "depart" -> "Start on $name"
                                "arrive" -> "You have arrived at your destination"
                                "turn" -> "Turn ${modifier ?: "ahead"} onto $name"
                                "roundabout", "rotary" -> "Enter the roundabout and continue onto $name"
                                "merge" -> "Merge ${modifier ?: "ahead"} onto $name"
                                "on ramp" -> "Take the ramp onto $name"
                                "off ramp" -> "Take the exit onto $name"
                                "fork" -> "Keep ${modifier ?: "ahead"} at the fork"
                                "end of road" -> "At the end of the road, turn ${modifier ?: "ahead"}"
                                else -> if (modifier != null) "Continue $modifier on $name" else "Continue on $name"
                            }
                            add(
                                AuroraRouteStep(
                                    instruction = instruction,
                                    distanceMeters = step.optDouble("distance", 0.0),
                                    durationSeconds = step.optDouble("duration", 0.0),
                                    maneuverType = type,
                                    modifier = modifier,
                                    maneuverLocation = maneuver.optJSONArray("location")?.let { point ->
                                        if (point.length() >= 2) RouteCoordinate(point.getDouble(1), point.getDouble(0)) else null
                                    }
                                )
                            )
                        }
                    }
                }

                AuroraRoadRoute(
                    distanceMeters = route.getDouble("distance"),
                    durationSeconds = route.getDouble("duration"),
                    geometry = points,
                    steps = steps
                )
            } finally {
                connection.disconnect()
            }
        }
    }
}
