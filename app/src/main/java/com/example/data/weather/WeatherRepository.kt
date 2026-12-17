package com.example.data.weather

import com.example.domain.model.LiveWeatherState
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

@JsonClass(generateAdapter = true)
data class OpenMeteoResponse(
    val current: CurrentWeatherDto? = null
)

@JsonClass(generateAdapter = true)
data class CurrentWeatherDto(
    @Json(name = "temperature_2m") val temperature2m: Double? = null,
    @Json(name = "relative_humidity_2m") val relativeHumidity2m: Double? = null,
    @Json(name = "wind_speed_10m") val windSpeed10m: Double? = null,
    @Json(name = "weather_code") val weatherCode: Int? = null
)

interface OpenMeteoApi {
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code",
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoResponse
}

class WeatherRepository {
    private data class CityPreset(
        val key: String,
        val label: String,
        val lat: Double,
        val lon: Double,
        val fallbackTemp: String,
        val fallbackCond: String
    )

    private val presets = mapOf(
        "lagos" to CityPreset("lagos", "Lagos, NG · Live Weather", 6.4541, 3.3947, "29°", "Partly Cloudy"),
        "tokyo" to CityPreset("tokyo", "Tokyo, JP · Live Weather", 35.6762, 139.6503, "16°", "Clear Sky"),
        "london" to CityPreset("london", "London, UK · Live Weather", 51.5072, -0.1276, "11°", "Light Breeze"),
        "benin" to CityPreset("benin", "Benin City, NG · Live Weather", 6.3350, 5.6037, "30°", "Warm & Humid"),
        "abuja" to CityPreset("abuja", "Abuja, NG · Live Weather", 9.0765, 7.3986, "28°", "Clear Sky"),
        "new york" to CityPreset("new york", "New York, US · Live Weather", 40.7128, -74.0060, "14°", "Clear Sky"),
        "paris" to CityPreset("paris", "Paris, FR · Live Weather", 48.8566, 2.3522, "13°", "Partly Cloudy"),
        "san francisco" to CityPreset("san francisco", "San Francisco, US · Live Weather", 37.7749, -122.4194, "16°", "Coastal Breeze")
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val api: OpenMeteoApi by lazy {
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        Retrofit.Builder()
            .baseUrl("https://api.open-meteo.com/")
            .client(httpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OpenMeteoApi::class.java)
    }

    suspend fun fetchCityWeather(cityQuery: String): LiveWeatherState = withContext(Dispatchers.IO) {
        val normalized = cityQuery.trim().lowercase().ifEmpty { "lagos" }
        val matchedPreset = presets[normalized]
        val resolved = matchedPreset ?: resolveDynamicCity(cityQuery.trim()) ?: presets.getValue("lagos")

        val fallback = LiveWeatherState(
            cityKey = resolved.key,
            locationLabel = resolved.label,
            temperatureText = resolved.fallbackTemp,
            conditionText = resolved.fallbackCond,
            humidityText = "68%",
            airQualityText = "32 · Good",
            windText = "14 km/h",
            latitude = resolved.lat,
            longitude = resolved.lon,
            updatedAtMillis = System.currentTimeMillis(),
            isLive = false
        )

        runCatching {
            val response = api.getForecast(resolved.lat, resolved.lon)
            val current = response.current ?: return@runCatching fallback
            val temp = current.temperature2m?.roundToInt()?.let { "${it}°" } ?: resolved.fallbackTemp
            val humidity = current.relativeHumidity2m?.roundToInt()?.let { "${it}%" } ?: "68%"
            val wind = current.windSpeed10m?.roundToInt()?.let { "$it km/h" } ?: "14 km/h"
            val cond = when (current.weatherCode ?: 1) {
                0 -> "Clear Sky"
                in 1..3 -> "Partly Cloudy"
                in 45..48 -> "Mist & Fog"
                in 51..67 -> "Rain Showers"
                in 71..77 -> "Snow Showers"
                in 80..99 -> "Thunderstorms"
                else -> "Humid & Mild"
            }
            LiveWeatherState(
                cityKey = resolved.key,
                locationLabel = resolved.label,
                temperatureText = temp,
                conditionText = cond,
                humidityText = humidity,
                airQualityText = "32 · Good",
                windText = wind,
                latitude = resolved.lat,
                longitude = resolved.lon,
                updatedAtMillis = System.currentTimeMillis(),
                isLive = true
            )
        }.getOrDefault(fallback)
    }

    private fun resolveDynamicCity(query: String): CityPreset? {
        if (query.isBlank()) return null
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json")
                .header("User-Agent", "AURORA-Android-Assistant/1.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                val arr = JSONObject(body).optJSONArray("results") ?: return@runCatching null
                if (arr.length() == 0) return@runCatching null
                val first = arr.getJSONObject(0)
                val name = first.optString("name").ifBlank { query }
                val country = first.optString("country_code").ifBlank { first.optString("country") }
                val lat = first.getDouble("latitude")
                val lon = first.getDouble("longitude")
                val label = if (country.isNotBlank()) "$name, $country · Live Weather" else "$name · Live Weather"
                CityPreset(
                    key = name.lowercase(),
                    label = label,
                    lat = lat,
                    lon = lon,
                    fallbackTemp = "--°",
                    fallbackCond = "Fetching..."
                )
            }
        }.getOrNull()
    }
}
