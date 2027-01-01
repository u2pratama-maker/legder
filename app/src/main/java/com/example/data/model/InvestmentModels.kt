package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CurrencyBitcoin
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class AssetType(
    val label: String,
    val icon: ImageVector,
    val tint: Color,
) {
    STOCK("Stock", Icons.Rounded.ShowChart, Color(0xFF0D6E52)),
    MUTUAL_FUND("Mutual Fund", Icons.Rounded.PieChart, Color(0xFF2B6CB0)),
    BOND("Bond", Icons.Rounded.AccountBalance, Color(0xFF2C7A7B)),
    GOLD("Gold", Icons.Rounded.WorkspacePremium, Color(0xFFD69E2E)),
    CRYPTO("Crypto", Icons.Rounded.CurrencyBitcoin, Color(0xFFDD6B20)),
    DEPOSIT("Deposit", Icons.Rounded.Savings, Color(0xFF38A169)),
    PROPERTY("Property", Icons.Rounded.Apartment, Color(0xFF7B4B94)),
    OTHER("Other", Icons.Rounded.Category, Color(0xFF64748B));

    companion object {
        fun fromKey(raw: String?): AssetType =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

@Keep
@IgnoreExtraProperties
data class InvestmentHolding(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val assetType: String = AssetType.STOCK.name,
    val unitsMilli: Long = 1000L,
    val costBasisCents: Long = 0L,
    val currentValueCents: Long = 0L,
    val note: String? = null,
    val purchaseEpochDay: Long = DateUtils.todayEpochDay(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedAssetType(): AssetType = AssetType.fromKey(assetType)

    fun gainLossCents(): Long = currentValueCents - costBasisCents

    fun returnPercent(): Double? =
        if (costBasisCents > 0L) {
            ((currentValueCents - costBasisCents).toDouble() / costBasisCents.toDouble()) * 100.0
        } else {
            null
        }
}

data class AllocationSlice(
    val assetType: AssetType,
    val valueCents: Long,
    val costBasisCents: Long,
    val share: Float,
    val count: Int,
)

data class PortfolioSummary(
    val holdings: List<InvestmentHolding>,
    val filteredHoldings: List<InvestmentHolding>,
    val totalValueCents: Long,
    val totalCostBasisCents: Long,
    val totalGainLossCents: Long,
    val totalReturnPercent: Double?,
    val allocation: List<AllocationSlice>,
    val activeAssetTypes: List<AssetType>,
)

object UnitsFormatter {
    fun format(unitsMilli: Long): String {
        val value = unitsMilli / 1000.0
        val symbols = DecimalFormatSymbols(Locale.US)
        return DecimalFormat("#,##0.###", symbols).format(value)
    }

    fun toInputText(unitsMilli: Long): String {
        if (unitsMilli <= 0L) return ""
        val symbols = DecimalFormatSymbols(Locale.US)
        return DecimalFormat("0.###", symbols).format(unitsMilli / 1000.0)
    }

    fun parseToMilli(raw: String): Long? {
        val sanitized = raw.trim().replace(",", "")
        if (sanitized.isEmpty()) return null
        val parsed = sanitized.toBigDecimalOrNull() ?: return null
        val milli = parsed.multiply(BigDecimal(1000))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
        return if (milli in 1L..999_999_999_999L) milli else null
    }

    fun formatPercent(percent: Double?, showSign: Boolean = true): String {
        if (percent == null) return "—"
        val prefix = if (showSign && percent > 0.0) "+" else ""
        return "$prefix${DecimalFormat("0.#", DecimalFormatSymbols(Locale.US)).format(percent)}%"
    }
}
