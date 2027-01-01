package com.example.data.repository

import android.util.Log
import com.example.data.model.CurrencyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class MarketQuote(
    val id: String,
    val symbol: String,
    val name: String,
    val price: Double,
    val changePercent24h: Double?,
    val subtitle: String,
    val sparkline: List<Double> = emptyList(),
    val quoteCurrency: CurrencyOption,
)

data class MarketSnapshot(
    val bitcoin: MarketQuote?,
    val goldPerGram: MarketQuote?,
    val goldPerOuncePrice: Double?,
    val forexRates: List<MarketQuote>,
    val forexDate: String?,
    val fetchedAtMillis: Long,
    val quoteCurrency: CurrencyOption,
    val partialError: String? = null,
)

class MarketDataRepository(
    private val client: OkHttpClient = defaultClient(),
) {
    suspend fun fetchDailyMarket(targetCurrency: CurrencyOption): Result<MarketSnapshot> =
        withContext(Dispatchers.IO) {
            try {
                val targetCode = targetCurrency.code
                val vsLower = targetCode.lowercase(Locale.US)
                val errors = mutableListOf<String>()

                val (spotResult, btcChart, goldChart, fxResult) = coroutineScope {
                    val spotDeferred = async { fetchCoinGeckoSpot(vsLower) }
                    val btcChartDeferred = async { fetchCoinGeckoSparkline("bitcoin", vsLower) }
                    val goldChartDeferred = async { fetchCoinGeckoSparkline("pax-gold", vsLower) }
                    val fxDeferred = async { fetchFrankfurterForex(targetCurrency) }
                    Quad(
                        spotDeferred.await(),
                        btcChartDeferred.await(),
                        goldChartDeferred.await(),
                        fxDeferred.await(),
                    )
                }

                var bitcoin: MarketQuote? = null
                var goldPerGram: MarketQuote? = null
                var goldPerOunce: Double? = null

                if (spotResult != null) {
                    val btcObj = spotResult.optJSONObject("bitcoin")
                    if (btcObj != null && btcObj.has(vsLower)) {
                        val btcPrice = btcObj.getDouble(vsLower)
                        val btcUsd = if (btcObj.has("usd")) btcObj.getDouble("usd") else null
                        val btcChange = if (btcObj.has("${vsLower}_24h_change")) {
                            btcObj.getDouble("${vsLower}_24h_change")
                        } else null
                        val sub = if (targetCode != "USD" && btcUsd != null) {
                            "≈ $${String.format(Locale.US, "%,.0f", btcUsd)}"
                        } else {
                            "per 1 BTC"
                        }
                        bitcoin = MarketQuote(
                            id = "bitcoin",
                            symbol = "BTC",
                            name = "Bitcoin",
                            price = btcPrice,
                            changePercent24h = btcChange,
                            subtitle = sub,
                            sparkline = btcChart,
                            quoteCurrency = targetCurrency,
                        )
                    }

                    val goldObj = spotResult.optJSONObject("pax-gold")
                    if (goldObj != null && goldObj.has(vsLower)) {
                        val ozPrice = goldObj.getDouble(vsLower)
                        goldPerOunce = ozPrice
                        val gramPrice = ozPrice / GRAMS_PER_TROY_OZ
                        val goldChange = if (goldObj.has("${vsLower}_24h_change")) {
                            goldObj.getDouble("${vsLower}_24h_change")
                        } else null
                        goldPerGram = MarketQuote(
                            id = "gold",
                            symbol = "XAU",
                            name = "Gold / gram",
                            price = gramPrice,
                            changePercent24h = goldChange,
                            subtitle = "Spot PAXG · 1 troy oz ÷ 31.1g",
                            sparkline = goldChart.map { it / GRAMS_PER_TROY_OZ },
                            quoteCurrency = targetCurrency,
                        )
                    }
                } else {
                    errors.add("Bitcoin & Gold feed temporarily unavailable")
                }

                val forexRates = fxResult?.first ?: emptyList()
                val forexDate = fxResult?.second
                if (fxResult == null) {
                    errors.add("Forex rates temporarily unavailable")
                }

                if (bitcoin == null && goldPerGram == null && forexRates.isEmpty()) {
                    Result.failure(Exception("Could not reach live market data sources. Check your connection and retry."))
                } else {
                    Result.success(
                        MarketSnapshot(
                            bitcoin = bitcoin,
                            goldPerGram = goldPerGram,
                            goldPerOuncePrice = goldPerOunce,
                            forexRates = forexRates,
                            forexDate = forexDate,
                            fetchedAtMillis = System.currentTimeMillis(),
                            quoteCurrency = targetCurrency,
                            partialError = errors.joinToString(" · ").ifEmpty { null },
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed fetching daily market data", e)
                Result.failure(e)
            }
        }

    private fun fetchCoinGeckoSpot(vsLower: String): JSONObject? {
        val vsCurrencies = if (vsLower == "usd") "usd" else "$vsLower,usd"
        val url = "https://api.coingecko.com/api/v3/simple/price" +
            "?ids=bitcoin,pax-gold&vs_currencies=$vsCurrencies&include_24hr_change=true"
        val body = executeGet(url) ?: return null
        return try {
            JSONObject(body)
        } catch (e: Exception) {
            Log.w(TAG, "CoinGecko spot parse failed", e)
            null
        }
    }

    private fun fetchCoinGeckoSparkline(coinId: String, vsLower: String): List<Double> {
        val url = "https://api.coingecko.com/api/v3/coins/$coinId/market_chart" +
            "?vs_currency=$vsLower&days=7&interval=daily"
        val body = executeGet(url) ?: return emptyList()
        return try {
            val prices = JSONObject(body).optJSONArray("prices") ?: return emptyList()
            val list = ArrayList<Double>(prices.length())
            for (i in 0 until prices.length()) {
                val entry = prices.optJSONArray(i) ?: continue
                if (entry.length() >= 2) {
                    val value = entry.optDouble(1, Double.NaN)
                    if (!value.isNaN() && value > 0.0) list.add(value)
                }
            }
            list
        } catch (e: Exception) {
            Log.w(TAG, "CoinGecko chart parse failed for $coinId", e)
            emptyList()
        }
    }

    private fun fetchFrankfurterForex(targetCurrency: CurrencyOption): Pair<List<MarketQuote>, String>? {
        val targetCode = targetCurrency.code
        val basePairs = listOf("USD", "EUR", "SGD", "GBP", "JPY", "AUD").filter { it != targetCode }
        val symbols = (basePairs + targetCode).distinct().filter { it != "USD" }.joinToString(",")

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val endStr = sdf.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, -10)
        val startStr = sdf.format(cal.time)

        val url = "https://api.frankfurter.dev/v1/$startStr..$endStr?base=USD&symbols=$symbols"
        val body = executeGet(url) ?: return null
        return try {
            val ratesByDate = JSONObject(body).optJSONObject("rates") ?: return null
            val sortedDates = ratesByDate.keys().asSequence().toList().sorted()
            if (sortedDates.isEmpty()) return null

            val latestDate = sortedDates.last()
            val prevDate = if (sortedDates.size >= 2) sortedDates[sortedDates.size - 2] else null

            fun crossRate(dateKey: String, fromCode: String): Double? {
                val dayObj = ratesByDate.optJSONObject(dateKey) ?: return null
                val usdToTarget = if (targetCode == "USD") 1.0 else dayObj.optDouble(targetCode, Double.NaN)
                val usdToFrom = if (fromCode == "USD") 1.0 else dayObj.optDouble(fromCode, Double.NaN)
                if (usdToTarget.isNaN() || usdToFrom.isNaN() || usdToFrom == 0.0) return null
                return usdToTarget / usdToFrom
            }

            val quotes = basePairs.mapNotNull { code ->
                val latest = crossRate(latestDate, code) ?: return@mapNotNull null
                val prev = prevDate?.let { crossRate(it, code) }
                val changePct = if (prev != null && prev > 0.0) {
                    ((latest - prev) / prev) * 100.0
                } else null
                val series = sortedDates.mapNotNull { crossRate(it, code) }

                MarketQuote(
                    id = "fx_${code}_$targetCode",
                    symbol = "$code/$targetCode",
                    name = CURRENCY_NAMES[code] ?: code,
                    price = latest,
                    changePercent24h = changePct,
                    subtitle = "1 $code in $targetCode",
                    sparkline = series,
                    quoteCurrency = targetCurrency,
                )
            }
            quotes to latestDate
        } catch (e: Exception) {
            Log.w(TAG, "Frankfurter parse failed", e)
            null
        }
    }

    private fun executeGet(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "LedgerlyAndroid/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "HTTP ${response.code} for $url")
                    return null
                }
                response.body?.string()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Network error for $url: ${e.message}")
            null
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    companion object {
        private const val TAG = "MarketDataRepo"
        const val GRAMS_PER_TROY_OZ = 31.1034768

        private val CURRENCY_NAMES = mapOf(
            "USD" to "US Dollar",
            "EUR" to "Euro",
            "SGD" to "Singapore Dollar",
            "GBP" to "British Pound",
            "JPY" to "Japanese Yen",
            "AUD" to "Australian Dollar",
            "IDR" to "Indonesian Rupiah",
        )

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
    }
}
