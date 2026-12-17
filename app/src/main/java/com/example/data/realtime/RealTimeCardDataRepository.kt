package com.example.data.realtime

import android.util.Log
import com.example.data.search.RealSearchAndMapRepository
import com.example.data.weather.WeatherRepository
import com.example.domain.model.DeviceTelemetryState
import com.example.domain.model.DynamicLiveCard
import com.example.domain.model.LiveCardKind
import com.example.domain.model.LiveMarketQuote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "RealTimeCardData"

/**
 * Fetches live real-time market/crypto/FX quotes, global weather, OSRM routes,
 * and combines them with live Android DeviceTelemetryState to hydrate every DynamicLiveCard.
 */
class RealTimeCardDataRepository(
    private val weatherRepository: WeatherRepository = WeatherRepository(),
    private val searchAndMapRepository: RealSearchAndMapRepository = RealSearchAndMapRepository()
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val cryptoMap = mapOf(
        "BTC" to ("bitcoin" to "Bitcoin"),
        "BITCOIN" to ("bitcoin" to "Bitcoin"),
        "ETH" to ("ethereum" to "Ethereum"),
        "ETHEREUM" to ("ethereum" to "Ethereum"),
        "SOL" to ("solana" to "Solana"),
        "SOLANA" to ("solana" to "Solana"),
        "DOGE" to ("dogecoin" to "Dogecoin"),
        "XRP" to ("ripple" to "XRP"),
        "BNB" to ("binancecoin" to "BNB"),
        "ADA" to ("cardano" to "Cardano"),
        "TON" to ("the-open-network" to "Toncoin")
    )

    suspend fun fetchLiveMarketQuote(symbolOrQuery: String): LiveMarketQuote = withContext(Dispatchers.IO) {
        val raw = symbolOrQuery.trim().uppercase(Locale.US).ifEmpty { "NVDA" }

        // 1. Check FX pair like USD/NGN, EUR/USD, NGN
        if (raw.contains("/") || raw in setOf("NGN", "EUR", "GBP", "JPY", "FX", "USDNGN")) {
            fetchLiveFxQuote(raw)?.let { return@withContext it }
        }

        // 2. Check Crypto via CoinGecko public API
        val cryptoEntry = cryptoMap.entries.firstOrNull { (k, _) -> raw == k || raw.contains(k) }
        if (cryptoEntry != null) {
            fetchCoinGeckoQuote(cryptoEntry.key, cryptoEntry.value.first, cryptoEntry.value.second)
                ?.let { return@withContext it }
        }

        // 3. Equities via Yahoo Finance v8 public chart JSON
        val ticker = Regex("[A-Z]{1,5}").find(raw)?.value ?: "NVDA"
        fetchYahooEquityQuote(ticker)?.let { return@withContext it }

        // Honest unavailable / cached fallback
        LiveMarketQuote(
            symbol = ticker,
            name = "$ticker Market Feed",
            priceFormatted = "Live feed unavailable",
            changePercentFormatted = "--",
            isPositive = true,
            sparkline = listOf(0.55f, 0.50f, 0.48f, 0.44f, 0.40f, 0.36f),
            sourceLabel = "Offline",
            isLive = false,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    private fun fetchCoinGeckoQuote(symbol: String, coinId: String, displayName: String): LiveMarketQuote? {
        return runCatching {
            val url = "https://api.coingecko.com/api/v3/coins/markets?vs_currency=usd&ids=$coinId&sparkline=true"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "AURORA-Android-Assistant/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val arr = JSONArray(resp.body?.string().orEmpty())
                if (arr.length() == 0) return@runCatching null
                val obj = arr.getJSONObject(0)
                val price = obj.getDouble("current_price")
                val change24h = obj.optDouble("price_change_percentage_24h", 0.0)
                val sparkArr = obj.optJSONObject("sparkline_in_7d")?.optJSONArray("price")
                val rawPts = mutableListOf<Double>()
                if (sparkArr != null) {
                    val start = maxOf(0, sparkArr.length() - 16)
                    for (i in start until sparkArr.length()) {
                        rawPts.add(sparkArr.optDouble(i, price))
                    }
                }
                val formattedPrice = if (price >= 1000.0) {
                    String.format(Locale.US, "$%,.2f", price)
                } else {
                    String.format(Locale.US, "$%.4f", price).trimEnd('0').trimEnd('.')
                }
                val sign = if (change24h >= 0) "+" else ""
                LiveMarketQuote(
                    symbol = obj.optString("symbol", symbol).uppercase(Locale.US),
                    name = obj.optString("name", displayName),
                    priceFormatted = formattedPrice,
                    changePercentFormatted = "$sign${String.format(Locale.US, "%.2f", change24h)}%",
                    isPositive = change24h >= 0,
                    sparkline = normalizeSparkline(rawPts),
                    sourceLabel = "CoinGecko Live",
                    isLive = true,
                    updatedAtMillis = System.currentTimeMillis()
                )
            }
        }.onFailure { Log.w(TAG, "CoinGecko fetch failed for $coinId", it) }.getOrNull()
    }

    private fun fetchYahooEquityQuote(ticker: String): LiveMarketQuote? {
        return runCatching {
            val encoded = URLEncoder.encode(ticker, "UTF-8")
            val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?range=1d&interval=15m"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Android) AURORA-Assistant/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val json = JSONObject(resp.body?.string().orEmpty())
                val result = json.optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0)
                    ?: return@runCatching null
                val meta = result.getJSONObject("meta")
                val price = meta.optDouble("regularMarketPrice", Double.NaN)
                if (price.isNaN()) return@runCatching null
                val prevClose = meta.optDouble("chartPreviousClose", price)
                val pct = if (prevClose > 0.0) ((price - prevClose) / prevClose) * 100.0 else 0.0
                val company = meta.optString("shortName").ifBlank { meta.optString("symbol", ticker) }

                val closes = result.optJSONObject("indicators")
                    ?.optJSONArray("quote")
                    ?.optJSONObject(0)
                    ?.optJSONArray("close")
                val pts = mutableListOf<Double>()
                if (closes != null) {
                    for (i in 0 until closes.length()) {
                        val v = closes.optDouble(i, Double.NaN)
                        if (!v.isNaN()) pts.add(v)
                    }
                }
                val sign = if (pct >= 0) "+" else ""
                LiveMarketQuote(
                    symbol = ticker,
                    name = company,
                    priceFormatted = String.format(Locale.US, "$%,.2f", price),
                    changePercentFormatted = "$sign${String.format(Locale.US, "%.2f", pct)}%",
                    isPositive = pct >= 0,
                    sparkline = normalizeSparkline(pts.takeLast(14)),
                    sourceLabel = "Market Live",
                    isLive = true,
                    updatedAtMillis = System.currentTimeMillis()
                )
            }
        }.onFailure { Log.w(TAG, "Yahoo quote fetch failed for $ticker", it) }.getOrNull()
    }

    private fun fetchLiveFxQuote(query: String): LiveMarketQuote? {
        val targetCurrency = when {
            query.contains("NGN") -> "NGN"
            query.contains("EUR") -> "EUR"
            query.contains("GBP") -> "GBP"
            query.contains("JPY") -> "JPY"
            else -> "NGN"
        }
        return runCatching {
            val req = Request.Builder()
                .url("https://open.er-api.com/v6/latest/USD")
                .header("User-Agent", "AURORA-Android-Assistant/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val json = JSONObject(resp.body?.string().orEmpty())
                val rates = json.optJSONObject("rates") ?: return@runCatching null
                val rate = rates.optDouble(targetCurrency, Double.NaN)
                if (rate.isNaN()) return@runCatching null
                LiveMarketQuote(
                    symbol = "USD/$targetCurrency",
                    name = "US Dollar to $targetCurrency",
                    priceFormatted = String.format(Locale.US, "%,.2f %s", rate, targetCurrency),
                    changePercentFormatted = "Spot FX",
                    isPositive = true,
                    sparkline = listOf(0.55f, 0.52f, 0.50f, 0.48f, 0.49f, 0.46f),
                    sourceLabel = "Open ER Live",
                    isLive = true,
                    updatedAtMillis = System.currentTimeMillis()
                )
            }
        }.getOrNull()
    }

    private fun normalizeSparkline(points: List<Double>): List<Float> {
        if (points.size < 2) return listOf(0.65f, 0.58f, 0.60f, 0.46f, 0.38f, 0.25f)
        val min = points.minOrNull() ?: 0.0
        val max = points.maxOrNull() ?: 1.0
        val span = (max - min).takeIf { it > 1e-9 } ?: 1.0
        // Canvas Y=0 is top, Y=1 is bottom, so invert normalized height
        return points.map { v ->
            val norm = ((v - min) / span).toFloat()
            (0.88f - norm * 0.72f).coerceIn(0.12f, 0.90f)
        }
    }

    /**
     * Hydrates a single card with live real-time telemetry, weather, market quote, or route.
     */
    suspend fun hydrateCard(
        card: DynamicLiveCard,
        telemetry: DeviceTelemetryState
    ): DynamicLiveCard {
        val now = System.currentTimeMillis()
        return when (card.kind) {
            LiveCardKind.DEVICE_CONTROL -> {
                card.copy(
                    primaryValue = "${telemetry.batteryPercent}% ${if (telemetry.isCharging) "Charging" else "Battery"}",
                    secondaryValue = "${telemetry.networkLabel} · Vol ${telemetry.mediaVolumePercent}%",
                    badge = if (telemetry.flashlightOn) "Torch ON" else "Live Device",
                    details = listOf(
                        "Flashlight: ${if (telemetry.flashlightOn) "ON" else "OFF"}",
                        "Volume: ${telemetry.mediaVolumePercent}% (${telemetry.ringerModeLabel})",
                        "Network: ${telemetry.networkLabel}",
                        "Free Storage: ${telemetry.freeStorageGb}"
                    ),
                    isLive = true,
                    updatedAtMillis = now
                )
            }

            LiveCardKind.WEATHER -> {
                val city = card.queryKey.ifBlank { card.title }.ifBlank { "lagos" }
                val w = weatherRepository.fetchCityWeather(city)
                card.copy(
                    title = w.locationLabel,
                    primaryValue = w.temperatureText,
                    secondaryValue = "${w.conditionText} · Wind ${w.windText}",
                    badge = if (w.isLive) "Live Weather" else "Cached",
                    details = listOf(
                        "Humidity: ${w.humidityText}",
                        "Wind: ${w.windText}",
                        "Air Quality: ${w.airQualityText}"
                    ),
                    weather = w,
                    isLive = w.isLive,
                    updatedAtMillis = w.updatedAtMillis
                )
            }

            LiveCardKind.MARKET_QUOTE -> {
                val sym = card.queryKey.ifBlank { card.title }.ifBlank { "NVDA" }
                val quote = fetchLiveMarketQuote(sym)
                card.copy(
                    title = "${quote.symbol} · ${quote.name}",
                    primaryValue = quote.priceFormatted,
                    secondaryValue = quote.changePercentFormatted,
                    badge = quote.sourceLabel,
                    market = quote,
                    isLive = quote.isLive,
                    updatedAtMillis = quote.updatedAtMillis
                )
            }

            LiveCardKind.ROUTE_MAP -> {
                if (card.route != null && card.isLive) return card
                val parts = card.queryKey.split("->").map { it.trim() }.filter { it.isNotEmpty() }
                val route = if (parts.size >= 2) {
                    searchAndMapRepository.fetchLiveRoute(parts[0], parts[1])
                } else null
                if (route != null) {
                    card.copy(
                        title = route.title,
                        primaryValue = route.eta,
                        secondaryValue = "${route.distance} · ${route.traffic}",
                        badge = "Live Route",
                        route = route,
                        isLive = true,
                        updatedAtMillis = now
                    )
                } else {
                    card.copy(updatedAtMillis = now)
                }
            }

            LiveCardKind.WEB_INSIGHT -> {
                if (card.queryKey.isBlank()) return card.copy(updatedAtMillis = now)
                val sources = searchAndMapRepository.searchWeb(card.queryKey, limit = 2)
                val top = sources.firstOrNull()
                if (top != null) {
                    card.copy(
                        subtitle = top.domain,
                        secondaryValue = top.snippet,
                        sourceUrl = top.url,
                        badge = "Live Web",
                        isLive = true,
                        updatedAtMillis = now
                    )
                } else {
                    card.copy(updatedAtMillis = now)
                }
            }

            LiveCardKind.EARTH_3D -> {
                val city = card.queryKey.ifBlank { "lagos" }
                val w = weatherRepository.fetchCityWeather(city)
                card.copy(
                    subtitle = "${w.locationLabel} · ${w.temperatureText}",
                    primaryValue = w.temperatureText,
                    secondaryValue = "${w.conditionText} · Wind ${w.windText}",
                    weather = w,
                    badge = "3D Earth",
                    isLive = true,
                    updatedAtMillis = now
                )
            }

            LiveCardKind.FOCUS_TIMER,
            LiveCardKind.FLASHCARD,
            LiveCardKind.QUICK_NOTE,
            LiveCardKind.ACTION_SHORTCUT -> card.copy(isLive = true, updatedAtMillis = now)
        }
    }
}
