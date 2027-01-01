package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CurrencyBitcoin
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyOption
import com.example.data.repository.MarketQuote
import com.example.data.repository.MarketSnapshot
import com.example.ui.theme.LedgerTheme
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.MonoLabel
import com.example.viewmodel.UiState
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val BitcoinAmber = Color(0xFFF7931A)
private val GoldBullion = Color(0xFFD69E2E)
private val ForexSlate = Color(0xFF2B6CB0)

@Composable
fun DailyMarketPulseSection(
    marketState: UiState<MarketSnapshot>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onTrackQuote: (MarketQuote) -> Unit,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "refreshSpin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spinAngle",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Section header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Daily Market Info",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                val subtitle = when (marketState) {
                    is UiState.Success -> {
                        val dateLabel = marketState.data.forexDate?.let { "Rates as of $it" } ?: "Live spot prices"
                        "Bitcoin · Gold · Forex · $dateLabel"
                    }
                    UiState.Loading -> "Fetching live Bitcoin, Gold & Forex…"
                    is UiState.Error -> "Could not load live market feeds"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier.testTag("refresh_market_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh daily market prices",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.rotate(if (isRefreshing) spinAngle else 0f),
                )
            }
        }

        when (marketState) {
            UiState.Loading -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, LedgerTheme.colors.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Loading daily quotes…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            is UiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, LedgerTheme.colors.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = marketState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("retry_market_button"),
                        ) {
                            Text("Retry")
                        }
                    }
                }
            }

            is UiState.Success -> {
                val snapshot = marketState.data
                // Featured pair: Bitcoin + Gold
                if (snapshot.bitcoin != null || snapshot.goldPerGram != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        snapshot.bitcoin?.let { btc ->
                            SpotHighlightCard(
                                quote = btc,
                                icon = Icons.Rounded.CurrencyBitcoin,
                                accent = BitcoinAmber,
                                onClick = { onTrackQuote(btc) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        snapshot.goldPerGram?.let { gold ->
                            SpotHighlightCard(
                                quote = gold,
                                icon = Icons.Rounded.WorkspacePremium,
                                accent = GoldBullion,
                                onClick = { onTrackQuote(gold) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Forex Daily Rates card
                if (snapshot.forexRates.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, LedgerTheme.colors.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(ForexSlate.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CurrencyExchange,
                                        contentDescription = "Forex rates",
                                        tint = ForexSlate,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = "Forex Rates",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = "vs ${snapshot.quoteCurrency.code}",
                                    style = MonoLabel,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            snapshot.forexRates.forEachIndexed { idx, fx ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.padding(vertical = 8.dp),
                                    )
                                }
                                ForexRateRow(quote = fx)
                            }
                        }
                    }
                }

                snapshot.partialError?.let { notice ->
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpotHighlightCard(
    quote: MarketQuote,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isUp = (quote.changePercent24h ?: 0.0) >= 0.0
    val deltaColor = if (isUp) LedgerTheme.colors.income else LedgerTheme.colors.expense

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LedgerTheme.colors.cardBorder),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("market_card_${quote.id}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = quote.name,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                }

                quote.changePercent24h?.let { pct ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50.dp))
                            .background(deltaColor.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        val prefix = if (pct > 0.0) "+" else ""
                        Text(
                            text = "$prefix${DecimalFormat("0.##", DecimalFormatSymbols(Locale.US)).format(pct)}%",
                            style = MonoLabel,
                            fontWeight = FontWeight.Medium,
                            color = deltaColor,
                        )
                    }
                }
            }

            Column {
                Text(
                    text = quote.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    text = formatMarketPrice(quote.price, quote.quoteCurrency),
                    style = MonoAmountSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = quote.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (quote.sparkline.size >= 2) {
                MiniSparkline(
                    points = quote.sparkline,
                    lineColor = deltaColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp),
                )
            }
        }
    }
}

@Composable
private fun ForexRateRow(quote: MarketQuote) {
    val isUp = (quote.changePercent24h ?: 0.0) >= 0.0
    val deltaColor = if (isUp) LedgerTheme.colors.income else LedgerTheme.colors.expense

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fx_row_${quote.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1.2f)) {
            Text(
                text = quote.symbol,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = quote.name,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }

        if (quote.sparkline.size >= 2) {
            MiniSparkline(
                points = quote.sparkline,
                lineColor = deltaColor,
                modifier = Modifier
                    .width(56.dp)
                    .height(22.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = formatForexRate(quote.price, quote.quoteCurrency),
                style = MonoAmountSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            quote.changePercent24h?.let { pct ->
                val prefix = if (pct > 0.0) "+" else ""
                Text(
                    text = "$prefix${DecimalFormat("0.##", DecimalFormatSymbols(Locale.US)).format(pct)}%",
                    style = MonoLabel,
                    color = deltaColor,
                )
            }
        }
    }
}

@Composable
private fun MiniSparkline(
    points: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val minVal = points.minOrNull() ?: return@Canvas
        val maxVal = points.maxOrNull() ?: return@Canvas
        val range = (maxVal - minVal).takeIf { it > 0.0 } ?: 1.0
        val padY = 2.dp.toPx()
        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
        val stepX = size.width / (points.size - 1).toFloat()

        val linePath = Path()
        val fillPath = Path()

        points.forEachIndexed { i, v ->
            val x = i * stepX
            val normalized = ((v - minVal) / range).toFloat()
            val y = size.height - padY - (normalized * usableH)
            if (i == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }

        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.22f), Color.Transparent),
            ),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(
                width = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
        // Endpoint dot
        val lastNorm = ((points.last() - minVal) / range).toFloat()
        drawCircle(
            color = lineColor,
            radius = 2.5.dp.toPx(),
            center = Offset(size.width, size.height - padY - (lastNorm * usableH)),
        )
    }
}

private fun formatMarketPrice(price: Double, currency: CurrencyOption): String {
    val symbols = if (currency == CurrencyOption.IDR) {
        DecimalFormatSymbols(Locale.forLanguageTag("id-ID"))
    } else {
        DecimalFormatSymbols(Locale.US)
    }
    return when {
        currency == CurrencyOption.IDR && price >= 1_000_000_000.0 -> {
            val b = price / 1_000_000_000.0
            "${currency.symbol}${DecimalFormat("0.00", symbols).format(b)}B"
        }
        currency == CurrencyOption.IDR -> "${currency.symbol}${DecimalFormat("#,##0", symbols).format(price)}"
        currency.showDecimals -> "${currency.symbol}${DecimalFormat("#,##0.00", symbols).format(price)}"
        else -> "${currency.symbol}${DecimalFormat("#,##0", symbols).format(price)}"
    }
}

private fun formatForexRate(rate: Double, currency: CurrencyOption): String {
    val symbols = if (currency == CurrencyOption.IDR) {
        DecimalFormatSymbols(Locale.forLanguageTag("id-ID"))
    } else {
        DecimalFormatSymbols(Locale.US)
    }
    val pattern = when {
        currency == CurrencyOption.IDR && rate >= 100.0 -> "#,##0"
        currency == CurrencyOption.IDR -> "#,##0.00"
        rate >= 10.0 -> "#,##0.00"
        else -> "0.0000"
    }
    return "${currency.symbol}${DecimalFormat(pattern, symbols).format(rate)}"
}
