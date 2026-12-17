package com.example.data.search

import android.util.Log
import com.example.domain.model.MapPin
import com.example.domain.model.MapPoint
import com.example.domain.model.RouteStep
import com.example.domain.model.SourceItem
import com.example.domain.model.SpatialMapData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private const val TAG = "RealSearchAndMap"

/**
 * Live web search (Wikipedia Search API + DuckDuckGo Instant Answer API) and
 * real geocoding + driving route telemetry (OpenStreetMap Nominatim + OSRM).
 */
class RealSearchAndMapRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun searchWeb(query: String, limit: Int = 4): List<SourceItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val results = mutableListOf<SourceItem>()

        // 1. DuckDuckGo Instant Answer API
        runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val req = Request.Builder()
                .url("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
                .header("User-Agent", "AURORA-Android-Assistant/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.isNotEmpty()) {
                        val json = JSONObject(body)
                        val abstractText = json.optString("AbstractText")
                        val abstractUrl = json.optString("AbstractURL")
                        val heading = json.optString("Heading").ifBlank { clean }
                        val source = json.optString("AbstractSource").ifBlank { "duckduckgo.com" }
                        if (abstractText.isNotBlank()) {
                            results.add(
                                SourceItem(
                                    domain = source.lowercase(),
                                    title = heading,
                                    snippet = abstractText.take(220),
                                    url = abstractUrl
                                )
                            )
                        }
                        val related = json.optJSONArray("RelatedTopics")
                        if (related != null) {
                            for (i in 0 until minOf(related.length(), 2)) {
                                val item = related.optJSONObject(i) ?: continue
                                val text = item.optString("Text")
                                val firstUrl = item.optString("FirstURL")
                                if (text.isNotBlank()) {
                                    results.add(
                                        SourceItem(
                                            domain = "duckduckgo.com",
                                            title = text.substringBefore(" - ").take(72),
                                            snippet = text.take(200),
                                            url = firstUrl
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "DuckDuckGo search error", it) }

        // 2. Wikipedia Live Search API
        runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val req = Request.Builder()
                .url("https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&utf8=&format=json&srlimit=$limit")
                .header("User-Agent", "AURORA-Android-Assistant/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.isNotEmpty()) {
                        val json = JSONObject(body)
                        val searchArr = json.optJSONObject("query")?.optJSONArray("search")
                        if (searchArr != null) {
                            for (i in 0 until minOf(searchArr.length(), limit)) {
                                val obj = searchArr.optJSONObject(i) ?: continue
                                val title = obj.optString("title")
                                val rawSnippet = obj.optString("snippet")
                                    .replace(Regex("<[^>]*>"), "")
                                    .replace("&quot;", "\"")
                                    .replace("&amp;", "&")
                                    .trim()
                                val slug = URLEncoder.encode(title.replace(" ", "_"), "UTF-8")
                                if (title.isNotBlank()) {
                                    results.add(
                                        SourceItem(
                                            domain = "en.wikipedia.org",
                                            title = title,
                                            snippet = rawSnippet.take(220),
                                            url = "https://en.wikipedia.org/wiki/$slug"
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "Wikipedia search error", it) }

        results.distinctBy { it.title.lowercase() }.take(limit)
    }

    suspend fun geocodePlace(placeName: String): MapPoint? = withContext(Dispatchers.IO) {
        val clean = placeName.trim()
        if (clean.isEmpty()) return@withContext null
        runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val req = Request.Builder()
                .url("https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=1")
                .header("User-Agent", "AURORA-Android-Assistant/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string().orEmpty()
                val arr = org.json.JSONArray(body)
                if (arr.length() == 0) return@withContext null
                val first = arr.getJSONObject(0)
                val lat = first.getString("lat").toDouble()
                val lon = first.getString("lon").toDouble()
                val name = first.optString("name").ifBlank { clean }
                MapPoint(name, lat, lon)
            }
        }.onFailure { Log.w(TAG, "Geocode error for $clean", it) }.getOrNull()
    }

    suspend fun fetchLiveRoute(originQuery: String, destQuery: String): SpatialMapData? = withContext(Dispatchers.IO) {
        val origin = geocodePlace(originQuery) ?: return@withContext null
        val dest = geocodePlace(destQuery) ?: return@withContext null

        runCatching {
            val url = "https://router.project-osrm.org/route/v1/driving/" +
                "${origin.lon},${origin.lat};${dest.lon},${dest.lat}" +
                "?overview=full&steps=true&geometries=geojson"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "AURORA-Android-Assistant/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val json = JSONObject(resp.body?.string().orEmpty())
                val routes = json.optJSONArray("routes") ?: return@withContext null
                if (routes.length() == 0) return@withContext null
                val route = routes.getJSONObject(0)
                val distanceMeters = route.optDouble("distance", 0.0)
                val durationSeconds = route.optDouble("duration", 0.0)

                val km = (distanceMeters / 1000.0).roundToInt()
                val totalMin = (durationSeconds / 60.0).roundToInt()
                val hrs = totalMin / 60
                val mins = totalMin % 60
                val etaStr = if (hrs > 0) "$hrs hr $mins min" else "$mins min"

                val coords = route.optJSONObject("geometry")?.optJSONArray("coordinates")
                val polyline = mutableListOf<MapPoint>()
                if (coords != null) {
                    val step = maxOf(1, coords.length() / 48)
                    var i = 0
                    while (i < coords.length()) {
                        val pair = coords.getJSONArray(i)
                        polyline.add(MapPoint("", pair.getDouble(1), pair.getDouble(0)))
                        i += step
                    }
                    val lastPair = coords.getJSONArray(coords.length() - 1)
                    polyline.add(MapPoint(dest.name, lastPair.getDouble(1), lastPair.getDouble(0)))
                }

                val stepsList = mutableListOf<RouteStep>()
                val legs = route.optJSONArray("legs")
                if (legs != null && legs.length() > 0) {
                    val osrmSteps = legs.getJSONObject(0).optJSONArray("steps")
                    if (osrmSteps != null) {
                        for (i in 0 until minOf(osrmSteps.length(), 6)) {
                            val st = osrmSteps.getJSONObject(i)
                            val roadName = st.optString("name").ifBlank { "Main highway" }
                            val maneuver = st.optJSONObject("maneuver")
                            val type = maneuver?.optString("type").orEmpty().replaceFirstChar { it.uppercase() }
                            val modifier = maneuver?.optString("modifier").orEmpty()
                            val stepKm = (st.optDouble("distance", 0.0) / 1000.0)
                            val stepMin = maxOf(1, (st.optDouble("duration", 0.0) / 60.0).roundToInt())
                            val title = "$type ${if (modifier.isNotBlank()) "$modifier " else ""}onto $roadName".trim()
                            stepsList.add(
                                RouteStep(
                                    id = i + 1,
                                    title = title,
                                    distance = String.format("%.1f km · %d min", stepKm, stepMin),
                                    voiceGuidance = "$title for ${String.format("%.1f", stepKm)} kilometers."
                                )
                            )
                        }
                    }
                }

                val finalSteps = if (stepsList.isNotEmpty()) stepsList else listOf(
                    RouteStep(1, "Depart ${origin.name} toward ${dest.name}", "$km km · $etaStr", "Proceed along the suggested route toward ${dest.name}.")
                )

                SpatialMapData(
                    title = "${origin.name} → ${dest.name} · Live Route",
                    initialMode = "2d",
                    origin = origin,
                    destination = dest,
                    distance = "$km km",
                    eta = etaStr,
                    traffic = "Live OSRM routing",
                    steps = finalSteps,
                    pins = listOf(
                        MapPin(origin.name, "Origin", 0.16f, 0.72f),
                        MapPin(dest.name, "Destination", 0.84f, 0.28f)
                    ),
                    routePolyline = polyline
                )
            }
        }.onFailure { Log.w(TAG, "OSRM route fetch error", it) }.getOrNull()
    }
}
