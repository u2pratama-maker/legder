package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class TransactionType(val label: String) {
    EXPENSE("Expenditure"),
    INCOME("Income");

    companion object {
        fun fromKey(raw: String?): TransactionType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class LedgerCategory(
    val type: TransactionType,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
) {
    // Income categories
    SALARY(TransactionType.INCOME, "Salary", Icons.Rounded.AccountBalance, Color(0xFF0D6E52)),
    FREELANCE(TransactionType.INCOME, "Freelance", Icons.Rounded.Work, Color(0xFF2C7A7B)),
    BUSINESS(TransactionType.INCOME, "Business", Icons.Rounded.Storefront, Color(0xFF2B6CB0)),
    INVESTMENT(TransactionType.INCOME, "Investments", Icons.Rounded.TrendingUp, Color(0xFF38A169)),
    GIFT(TransactionType.INCOME, "Gifts", Icons.Rounded.CardGiftcard, Color(0xFF7B4B94)),
    REFUND(TransactionType.INCOME, "Refund", Icons.Rounded.Replay, Color(0xFF4F635B)),
    OTHER_INCOME(TransactionType.INCOME, "Other", Icons.Rounded.Payments, Color(0xFF6B7C59)),

    // Expense categories
    FOOD(TransactionType.EXPENSE, "Dining", Icons.Rounded.Restaurant, Color(0xFFC84B31)),
    GROCERIES(TransactionType.EXPENSE, "Groceries", Icons.Rounded.ShoppingCart, Color(0xFF2C7A7B)),
    TRANSPORT(TransactionType.EXPENSE, "Transport", Icons.Rounded.DirectionsCar, Color(0xFF2B6CB0)),
    HOUSING(TransactionType.EXPENSE, "Housing", Icons.Rounded.Home, Color(0xFF6B4E3D)),
    UTILITIES(TransactionType.EXPENSE, "Utilities", Icons.Rounded.ElectricBolt, Color(0xFFD69E2E)),
    SHOPPING(TransactionType.EXPENSE, "Shopping", Icons.Rounded.ShoppingBag, Color(0xFFB83280)),
    HEALTH(TransactionType.EXPENSE, "Health", Icons.Rounded.LocalHospital, Color(0xFF0A7B56)),
    ENTERTAINMENT(TransactionType.EXPENSE, "Leisure", Icons.Rounded.Movie, Color(0xFF7B4B94)),
    TRAVEL(TransactionType.EXPENSE, "Travel", Icons.Rounded.Flight, Color(0xFF3182CE)),
    EDUCATION(TransactionType.EXPENSE, "Education", Icons.Rounded.School, Color(0xFF4A5568)),
    SUBSCRIPTIONS(TransactionType.EXPENSE, "Subs", Icons.Rounded.Subscriptions, Color(0xFFDD6B20)),
    OTHER_EXPENSE(TransactionType.EXPENSE, "Other", Icons.Rounded.Category, Color(0xFF64748B));

    companion object {
        fun forType(type: TransactionType): List<LedgerCategory> =
            entries.filter { it.type == type }

        fun fromKey(raw: String?, type: TransactionType): LedgerCategory {
            val matched = entries.firstOrNull { it.name == raw && it.type == type }
            return matched ?: if (type == TransactionType.INCOME) OTHER_INCOME else OTHER_EXPENSE
        }
    }
}

enum class CurrencyOption(
    val code: String,
    val symbol: String,
    val displayName: String,
    val showDecimals: Boolean = true,
) {
    IDR("IDR", "Rp", "Indonesian Rupiah (Rp)", showDecimals = false),
    USD("USD", "$", "US Dollar ($)"),
    EUR("EUR", "€", "Euro (€)"),
    GBP("GBP", "£", "British Pound (£)"),
    JPY("JPY", "¥", "Japanese Yen (¥)", showDecimals = false),
    INR("INR", "₹", "Indian Rupee (₹)"),
    AUD("AUD", "A$", "Australian Dollar (A$)"),
    CAD("CAD", "C$", "Canadian Dollar (C$)"),
    SGD("SGD", "S$", "Singapore Dollar (S$)");

    companion object {
        fun fromCode(raw: String?): CurrencyOption =
            entries.firstOrNull { it.code == raw } ?: IDR
    }
}

@Keep
@IgnoreExtraProperties
data class LedgerTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amountCents: Long = 0L,
    val title: String = "",
    val category: String = LedgerCategory.OTHER_EXPENSE.name,
    val note: String? = null,
    val dateEpochDay: Long = DateUtils.todayEpochDay(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedType(): TransactionType = TransactionType.fromKey(type)
    fun resolvedCategory(): LedgerCategory = LedgerCategory.fromKey(category, resolvedType())
}

@Keep
@IgnoreExtraProperties
data class UserSettings(
    val userId: String = "",
    val currencyCode: String = CurrencyOption.IDR.code,
    val monthlyBudgetCents: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedCurrency(): CurrencyOption = CurrencyOption.fromCode(currencyCode)
}

data class YearMonthKey(val year: Int, val month: Int) : Comparable<YearMonthKey> {
    override fun compareTo(other: YearMonthKey): Int =
        if (year != other.year) year.compareTo(other.year) else month.compareTo(other.month)

    fun plusMonths(delta: Int): YearMonthKey {
        val total = year * 12 + (month - 1) + delta
        val newYear = Math.floorDiv(total, 12)
        val newMonth = Math.floorMod(total, 12) + 1
        return YearMonthKey(newYear, newMonth)
    }

    fun formatFull(): String = "${MONTH_NAMES[month - 1]} $year"
    fun formatShort(): String = MONTH_SHORT_NAMES[month - 1]

    companion object {
        private val MONTH_NAMES = arrayOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December",
        )
        private val MONTH_SHORT_NAMES = arrayOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
        )

        fun current(): YearMonthKey = DateUtils.epochDayToYearMonth(DateUtils.todayEpochDay())
    }
}

object DateUtils {
    private const val MILLIS_PER_DAY = 86_400_000L

    fun todayEpochDay(): Long {
        val cal = Calendar.getInstance()
        return ymdToEpochDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun ymdToEpochDay(year: Int, month: Int, day: Int): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day, 0, 0, 0)
        }
        return utc.timeInMillis / MILLIS_PER_DAY
    }

    fun epochDayToUtcMillis(epochDay: Long): Long = epochDay * MILLIS_PER_DAY

    fun utcMillisToEpochDay(millis: Long): Long = Math.floorDiv(millis, MILLIS_PER_DAY)

    fun epochDayToYearMonth(epochDay: Long): YearMonthKey {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        return YearMonthKey(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH) + 1)
    }

    fun formatShortDate(epochDay: Long): String {
        val today = todayEpochDay()
        return when (epochDay) {
            today -> "Today"
            today - 1L -> "Yesterday"
            else -> {
                val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    timeInMillis = epochDay * MILLIS_PER_DAY
                }
                val month = YearMonthKey(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH) + 1).formatShort()
                val day = utc.get(Calendar.DAY_OF_MONTH)
                val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                if (utc.get(Calendar.YEAR) == currentYear) "$month $day"
                else "$month $day, ${utc.get(Calendar.YEAR)}"
            }
        }
    }

    fun formatPickerDate(epochDay: Long): String {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        val ym = YearMonthKey(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH) + 1)
        return "${ym.formatShort()} ${utc.get(Calendar.DAY_OF_MONTH)}, ${ym.year}"
    }
}

object MoneyFormatter {
    fun format(cents: Long, currency: CurrencyOption, showSign: Boolean = false): String {
        val isNegative = cents < 0L
        val absValue = abs(cents).toDouble() / 100.0
        val symbols = if (currency == CurrencyOption.IDR) {
            DecimalFormatSymbols(Locale.forLanguageTag("id-ID"))
        } else {
            DecimalFormatSymbols(Locale.US)
        }
        val pattern = if (currency.showDecimals) "#,##0.00" else "#,##0"
        val formatted = DecimalFormat(pattern, symbols).format(absValue)
        val prefix = when {
            isNegative -> "-"
            showSign && cents > 0L -> "+"
            else -> ""
        }
        return "$prefix${currency.symbol}$formatted"
    }

    fun formatCompact(cents: Long, currency: CurrencyOption): String {
        val value = abs(cents) / 100.0
        val sign = if (cents < 0L) "-" else ""
        return when {
            value >= 1_000_000_000 -> "$sign${currency.symbol}${DecimalFormat("0.#").format(value / 1_000_000_000)}B"
            value >= 1_000_000 -> "$sign${currency.symbol}${DecimalFormat("0.#").format(value / 1_000_000)}M"
            value >= 1_000 -> "$sign${currency.symbol}${DecimalFormat("0.#").format(value / 1_000)}K"
            else -> "$sign${currency.symbol}${DecimalFormat("0").format(value)}"
        }
    }

    fun parseToCents(raw: String, currency: CurrencyOption): Long? {
        val sanitized = raw.trim().replace(",", "")
        if (sanitized.isEmpty()) return null
        val parsed = sanitized.toBigDecimalOrNull() ?: return null
        val cents = parsed.multiply(java.math.BigDecimal(100))
            .setScale(0, java.math.RoundingMode.HALF_UP)
            .longValueExact()
        return if (cents in 1L..99_999_999_999L) cents else null
    }

    fun centsToInputText(cents: Long, currency: CurrencyOption): String {
        if (cents <= 0L) return ""
        val symbols = DecimalFormatSymbols(Locale.US)
        val pattern = if (currency.showDecimals) "0.00" else "0"
        return DecimalFormat(pattern, symbols).format(cents / 100.0)
    }
}
