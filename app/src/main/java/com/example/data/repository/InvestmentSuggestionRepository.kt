package com.example.data.repository

import android.util.Log
import com.example.data.model.CurrencyOption
import com.example.data.model.MoneyFormatter
import com.example.data.model.PortfolioSummary
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class SuggestionStance(val label: String) {
    ACCUMULATE("Accumulate"),
    HOLD("Hold"),
    CAUTION("Caution"),
    DIVERSIFY("Diversify"),
    WATCH("Watch");

    companion object {
        fun fromRaw(raw: String?): SuggestionStance =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: WATCH
    }
}

data class InvestmentSuggestionItem(
    val asset: String,
    val stance: SuggestionStance,
    val headline: String,
    val rationale: String,
    val suggestedAction: String,
)

data class DailyInvestmentInsight(
    val dateLabel: String,
    val marketMood: String,
    val summary: String,
    val suggestions: List<InvestmentSuggestionItem>,
    val disclaimer: String,
    val generatedAtMillis: Long,
    val currencyCode: String,
)

data class MonthlyCashflowContext(
    val incomeCents: Long,
    val expenseCents: Long,
    val netBalanceCents: Long,
    val savingsRatePercent: Int?,
)

class InvestmentSuggestionRepository {

    private val systemInstructionContent = content {
        text(
            "You are a concise, disciplined personal finance analyst inside the Ledgerly app. " +
                "Provide practical, balanced daily educational investment suggestions grounded strictly " +
                "in the live daily market quotes (Bitcoin, Gold per gram, Forex rates and 7-day moves), " +
                "the user's portfolio allocation, and monthly cashflow numbers provided in the prompt. " +
                "Never invent prices, percentages, or news events that are not supplied. " +
                "Always emphasize risk management, diversification, and dollar-cost averaging rather " +
                "than guaranteed returns or aggressive speculation. Keep every field crisp and easy to " +
                "scan on a mobile screen. Always return valid JSON matching the requested schema."
        )
    }

    private val suggestionSchema: Schema = Schema.obj(
        properties = mapOf(
            "marketMood" to Schema.string(
                description = "Short 2-3 word label describing today's market tone, e.g. Cautiously Bullish, Mixed & Rangebound, Risk-Off Volatility"
            ),
            "summary" to Schema.string(
                description = "A concise 1-2 sentence overview of today's Gold, Bitcoin, and Forex setup tailored to the user's portfolio."
            ),
            "suggestions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "asset" to Schema.string(
                            description = "Short asset focus label such as Bitcoin (BTC), Gold, USD/IDR, Portfolio Balance, or Cash Reserve"
                        ),
                        "stance" to Schema.enumeration(
                            values = SuggestionStance.entries.map { it.name },
                            description = "Recommended educational stance for today"
                        ),
                        "headline" to Schema.string(
                            description = "Punchy 4-8 word takeaway headline"
                        ),
                        "rationale" to Schema.string(
                            description = "1-2 sentences citing the provided daily price moves, 7-day trend, or allocation share"
                        ),
                        "suggestedAction" to Schema.string(
                            description = "One concrete, low-risk next step for today (under 14 words)"
                        ),
                    )
                ),
                description = "3 to 4 balanced daily suggestions covering Gold, Bitcoin, Forex, and/or portfolio diversification"
            ),
            "disclaimer" to Schema.string(
                description = "One short sentence stating this is educational market context, not licensed financial advice."
            ),
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = suggestionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemInstructionContent,
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemInstructionContent,
        )
    }

    suspend fun generateDailySuggestions(
        market: MarketSnapshot,
        portfolio: PortfolioSummary?,
        cashflow: MonthlyCashflowContext?,
        currency: CurrencyOption,
    ): Result<DailyInvestmentInsight> {
        val prompt = buildPrompt(market, portfolio, cashflow, currency)
        return try {
            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (rawJson.isBlank()) {
                return Result.failure(Exception("AI returned an empty suggestion. Please try again."))
            }

            val parsed = parseInsightJson(rawJson, currency.code)
            if (parsed.suggestions.isEmpty()) {
                return Result.failure(Exception("No suggestions were returned. Please retry."))
            }
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Daily investment suggestions timed out after fallback", e)
            Result.failure(Exception("Suggestion generation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate daily investment suggestions", e)
            Result.failure(Exception(e.localizedMessage ?: "Couldn't generate daily suggestions."))
        }
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun parseInsightJson(jsonString: String, currencyCode: String): DailyInvestmentInsight {
        val root = JSONObject(jsonString)
        val mood = root.optString("marketMood", "Balanced Market").trim().ifEmpty { "Balanced Market" }
        val summary = root.optString("summary", "").trim()
        val disclaimer = root.optString(
            "disclaimer",
            "Educational market insight only — not licensed financial advice.",
        ).trim().ifEmpty { "Educational market insight only — not licensed financial advice." }

        val itemsArray = root.optJSONArray("suggestions")
        val items = mutableListOf<InvestmentSuggestionItem>()
        if (itemsArray != null) {
            for (i in 0 until itemsArray.length()) {
                val obj = itemsArray.optJSONObject(i) ?: continue
                val asset = obj.optString("asset", "Portfolio").trim()
                val stance = SuggestionStance.fromRaw(obj.optString("stance"))
                val headline = obj.optString("headline", "").trim()
                val rationale = obj.optString("rationale", "").trim()
                val action = obj.optString("suggestedAction", "").trim()
                if (headline.isNotEmpty() && rationale.isNotEmpty()) {
                    items.add(
                        InvestmentSuggestionItem(
                            asset = asset.ifEmpty { "Portfolio" },
                            stance = stance,
                            headline = headline,
                            rationale = rationale,
                            suggestedAction = action.ifEmpty { "Review allocation before adjusting." },
                        )
                    )
                }
            }
        }

        val dateFormat = SimpleDateFormat("MMM d, yyyy", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        return DailyInvestmentInsight(
            dateLabel = dateFormat.format(Date()),
            marketMood = mood,
            summary = summary,
            suggestions = items.take(4),
            disclaimer = disclaimer,
            generatedAtMillis = System.currentTimeMillis(),
            currencyCode = currencyCode,
        )
    }

    private fun buildPrompt(
        market: MarketSnapshot,
        portfolio: PortfolioSummary?,
        cashflow: MonthlyCashflowContext?,
        currency: CurrencyOption,
    ): String {
        val pctFmt = DecimalFormat("0.00", DecimalFormatSymbols(Locale.US))
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        fun trend7d(points: List<Double>): String {
            if (points.size < 2) return "n/a"
            val first = points.first()
            val last = points.last()
            if (first <= 0.0) return "n/a"
            val pct = ((last - first) / first) * 100.0
            val prefix = if (pct > 0.0) "+" else ""
            val minVal = points.minOrNull() ?: last
            val maxVal = points.maxOrNull() ?: last
            return "${prefix}${pctFmt.format(pct)}% over ~7 days (range ${String.format(Locale.US, "%.0f", minVal)} to ${String.format(Locale.US, "%.0f", maxVal)} ${currency.code})"
        }

        val sb = StringBuilder()
        sb.appendLine("Date: $today")
        sb.appendLine("Display Currency: ${currency.code} (${currency.symbol})")
        sb.appendLine()
        sb.appendLine("=== LIVE DAILY MARKET QUOTES ===")

        market.bitcoin?.let { btc ->
            val chg = btc.changePercent24h?.let { "${if (it > 0) "+" else ""}${pctFmt.format(it)}% (24h)" } ?: "24h n/a"
            sb.appendLine("- Bitcoin (BTC): ${String.format(Locale.US, "%.0f", btc.price)} ${currency.code}, $chg, 7d: ${trend7d(btc.sparkline)}")
        } ?: sb.appendLine("- Bitcoin (BTC): unavailable today")

        market.goldPerGram?.let { gold ->
            val chg = gold.changePercent24h?.let { "${if (it > 0) "+" else ""}${pctFmt.format(it)}% (24h)" } ?: "24h n/a"
            sb.appendLine("- Gold per gram (PAXG spot proxy): ${String.format(Locale.US, "%.2f", gold.price)} ${currency.code}, $chg, 7d: ${trend7d(gold.sparkline)}")
        } ?: sb.appendLine("- Gold per gram: unavailable today")

        if (market.forexRates.isNotEmpty()) {
            sb.appendLine("- Forex rates (${market.forexDate ?: "latest"}):")
            market.forexRates.take(4).forEach { fx ->
                val chg = fx.changePercent24h?.let { "${if (it > 0) "+" else ""}${pctFmt.format(it)}% daily" } ?: "daily n/a"
                sb.appendLine("  • ${fx.symbol}: ${String.format(Locale.US, "%.4f", fx.price)} ($chg, trend: ${trend7d(fx.sparkline)})")
            }
        }

        sb.appendLine()
        sb.appendLine("=== USER PORTFOLIO CONTEXT ===")
        if (portfolio != null && portfolio.holdings.isNotEmpty()) {
            sb.appendLine("Total value: ${MoneyFormatter.format(portfolio.totalValueCents, currency)}")
            val ret = portfolio.totalReturnPercent?.let { "${pctFmt.format(it)}%" } ?: "n/a"
            sb.appendLine("Total return vs cost basis: $ret")
            sb.appendLine("Asset allocation:")
            portfolio.allocation.forEach { slice ->
                sb.appendLine("  • ${slice.assetType.label}: ${(slice.share * 100).toInt()}% (${MoneyFormatter.format(slice.valueCents, currency)}, ${slice.count} holding(s))")
            }
        } else {
            sb.appendLine("The user has no logged investment holdings yet — include beginner-friendly phased entry ideas.")
        }

        sb.appendLine()
        sb.appendLine("=== MONTHLY CASHFLOW CONTEXT ===")
        if (cashflow != null && (cashflow.incomeCents > 0L || cashflow.expenseCents > 0L)) {
            sb.appendLine("Monthly income: ${MoneyFormatter.format(cashflow.incomeCents, currency)}")
            sb.appendLine("Monthly expenditure: ${MoneyFormatter.format(cashflow.expenseCents, currency)}")
            sb.appendLine("Net cashflow this month: ${MoneyFormatter.format(cashflow.netBalanceCents, currency)}")
            cashflow.savingsRatePercent?.let {
                sb.appendLine("Savings rate: $it%")
            }
        } else {
            sb.appendLine("No monthly cashflow recorded yet.")
        }

        sb.appendLine()
        sb.appendLine(
            "Task: Generate 3 to 4 actionable, balanced daily investment suggestion items covering today's " +
                "Gold, Bitcoin, Forex positioning, and overall portfolio allocation/cashflow pacing. " +
                "Reference the exact figures provided above naturally without sounding robotic."
        )
        return sb.toString()
    }

    private companion object {
        const val TAG = "InvestmentSuggestionRepo"
        const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
        const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L

        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
        )
    }
}
