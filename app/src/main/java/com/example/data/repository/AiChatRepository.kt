package com.example.data.repository

import android.util.Log
import com.example.data.model.CurrencyOption
import com.example.data.model.MoneyFormatter
import com.example.data.model.PortfolioSummary
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ChatRole {
    USER,
    ASSISTANT,
}

data class ChatMessage(
    val id: String,
    val role: ChatRole,
    val text: String,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
)

data class FinancialChatContext(
    val currency: CurrencyOption,
    val monthLabel: String,
    val monthlyIncomeCents: Long,
    val monthlyExpenseCents: Long,
    val netBalanceCents: Long,
    val savingsRatePercent: Int?,
    val monthlyBudgetCents: Long,
    val topExpenses: List<Pair<String, Long>>,
    val portfolio: PortfolioSummary?,
    val market: MarketSnapshot?,
)

class AiChatRepository {

    private val systemInstructionContent = content {
        text(
            "You are Ledgerly AI, a helpful, concise personal finance and investment assistant " +
                "built into the Ledgerly app. You can chat naturally about the user's income, " +
                "spending, budgets, savings habits, investment portfolio, and daily Gold, Bitcoin, " +
                "and Forex market data. Always reply in the same language the user writes in " +
                "(for example English or Bahasa Indonesia). When a Ledgerly snapshot is included, " +
                "ground your numbers strictly in that data and never invent transactions, prices, " +
                "or news events. Keep answers crisp, structured, and easy to read on mobile using " +
                "short paragraphs and brief bullet points when helpful. When discussing investments " +
                "or markets, briefly remind the user that insights are educational rather than " +
                "licensed financial advice."
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemInstructionContent,
        )

    private val primaryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps chat fast.
        createModel(modelName = PRIMARY_MODEL_NAME, level = ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel(modelName = FALLBACK_MODEL_NAME, level = ThinkingLevel.MINIMAL)
    }

    suspend fun streamReply(
        history: List<ChatMessage>,
        userMessage: String,
        context: FinancialChatContext?,
        onPartialText: (String) -> Unit,
    ): Result<String> {
        val sdkHistory = buildHistoryContent(history)
        val composedPrompt = if (context != null) {
            buildString {
                appendLine("[Current Ledgerly data snapshot — use only if relevant to the user's question]")
                appendLine(formatContext(context))
                appendLine("[End snapshot]")
                appendLine()
                append(userMessage)
            }
        } else {
            userMessage
        }

        return try {
            val replyText = runWithFallback { model ->
                val chat = model.startChat(history = sdkHistory)
                val accumulated = StringBuilder()
                chat.sendMessageStream(composedPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onPartialText(accumulated.toString())
                    }
                }
                accumulated.toString()
            }

            if (replyText.isNotBlank()) {
                Result.success(replyText)
            } else {
                Result.failure(Exception("The AI returned an empty reply. Please try again."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI chat timed out after fallback attempt", e)
            Result.failure(Exception("Response timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI chat failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Couldn't reach AI assistant."))
        }
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary chat model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary chat model hit transient error; falling back", e)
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

    private fun buildHistoryContent(messages: List<ChatMessage>): List<Content> =
        messages
            .filter { !it.isError && !it.isStreaming && it.text.isNotBlank() }
            .takeLast(MAX_HISTORY_MESSAGES)
            .map { msg ->
                val role = if (msg.role == ChatRole.USER) "user" else "model"
                content(role) { text(msg.text) }
            }

    private fun formatContext(ctx: FinancialChatContext): String {
        val c = ctx.currency
        val pctFmt = DecimalFormat("0.00", DecimalFormatSymbols(Locale.US))
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val sb = StringBuilder()

        sb.appendLine("Today: $today | Display currency: ${c.code} (${c.symbol}) | Viewing month: ${ctx.monthLabel}")
        sb.appendLine(
            "Cashflow: Income ${MoneyFormatter.format(ctx.monthlyIncomeCents, c)}, " +
                "Expenditure ${MoneyFormatter.format(ctx.monthlyExpenseCents, c)}, " +
                "Net ${MoneyFormatter.format(ctx.netBalanceCents, c)}" +
                (ctx.savingsRatePercent?.let { ", Savings rate $it%" } ?: "") +
                (if (ctx.monthlyBudgetCents > 0L) ", Monthly budget ${MoneyFormatter.format(ctx.monthlyBudgetCents, c)}" else "")
        )

        if (ctx.topExpenses.isNotEmpty()) {
            val expSummary = ctx.topExpenses.take(4).joinToString(", ") { (label, amount) ->
                "$label: ${MoneyFormatter.format(amount, c)}"
            }
            sb.appendLine("Top spending categories: $expSummary")
        }

        val portfolio = ctx.portfolio
        if (portfolio != null && portfolio.holdings.isNotEmpty()) {
            val ret = portfolio.totalReturnPercent?.let { " (${pctFmt.format(it)}% return)" } ?: ""
            val alloc = portfolio.allocation.joinToString(", ") {
                "${it.assetType.label} ${(it.share * 100).toInt()}%"
            }
            sb.appendLine("Portfolio value: ${MoneyFormatter.format(portfolio.totalValueCents, c)}$ret | Allocation: $alloc")
        } else {
            sb.appendLine("Portfolio: no investment holdings logged yet.")
        }

        ctx.market?.let { m ->
            val parts = mutableListOf<String>()
            m.bitcoin?.let { btc ->
                val chg = btc.changePercent24h?.let { " (${if (it > 0) "+" else ""}${pctFmt.format(it)}% 24h)" } ?: ""
                parts.add("BTC ${String.format(Locale.US, "%.0f", btc.price)} ${c.code}$chg")
            }
            m.goldPerGram?.let { gold ->
                val chg = gold.changePercent24h?.let { " (${if (it > 0) "+" else ""}${pctFmt.format(it)}% 24h)" } ?: ""
                parts.add("Gold/g ${String.format(Locale.US, "%.2f", gold.price)} ${c.code}$chg")
            }
            m.forexRates.take(3).forEach { fx ->
                val chg = fx.changePercent24h?.let { " (${if (it > 0) "+" else ""}${pctFmt.format(it)}%)" } ?: ""
                parts.add("${fx.symbol} ${String.format(Locale.US, "%.2f", fx.price)}$chg")
            }
            if (parts.isNotEmpty()) {
                sb.appendLine("Daily market rates: ${parts.joinToString(" | ")}")
            }
        }
        return sb.toString().trim()
    }

    private companion object {
        const val TAG = "AiChatRepo"
        const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
        const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        const val MAX_HISTORY_MESSAGES = 20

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
