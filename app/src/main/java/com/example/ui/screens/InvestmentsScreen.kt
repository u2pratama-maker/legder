package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AssetType
import com.example.data.model.CurrencyOption
import com.example.data.model.InvestmentHolding
import com.example.data.model.MoneyFormatter
import com.example.data.model.PortfolioSummary
import com.example.data.model.UnitsFormatter
import com.example.data.repository.MarketQuote
import com.example.data.repository.MarketSnapshot
import com.example.ui.components.AllocationDonutChart
import com.example.ui.components.DailyMarketPulseSection
import com.example.ui.components.DailySuggestionsCard
import com.example.ui.components.EmptyStateCard
import com.example.viewmodel.SuggestionUiState
import com.example.viewmodel.UiState
import com.example.ui.theme.HeroEnd
import com.example.ui.theme.HeroExpenseCoral
import com.example.ui.theme.HeroIncomeMint
import com.example.ui.theme.HeroInk
import com.example.ui.theme.HeroMid
import com.example.ui.theme.HeroMutedInk
import com.example.ui.theme.HeroStart
import com.example.ui.theme.LedgerTheme
import com.example.ui.theme.MonoAmountLarge
import com.example.ui.theme.MonoAmountMedium
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.MonoLabel

@Composable
fun InvestmentsScreen(
    portfolio: PortfolioSummary,
    currency: CurrencyOption,
    selectedFilter: AssetType?,
    marketState: UiState<MarketSnapshot>,
    isRefreshingMarket: Boolean,
    suggestionState: SuggestionUiState,
    onRefreshMarket: () -> Unit,
    onTrackMarketQuote: (MarketQuote) -> Unit,
    onGenerateSuggestions: () -> Unit,
    onTrackSuggestionAsset: (String) -> Unit,
    onFilterSelected: (AssetType?) -> Unit,
    onAddInvestment: () -> Unit,
    onEditInvestment: (InvestmentHolding) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "portfolio_hero") {
            PortfolioHeroCard(
                portfolio = portfolio,
                currency = currency,
            )
        }

        item(key = "daily_market_pulse") {
            DailyMarketPulseSection(
                marketState = marketState,
                isRefreshing = isRefreshingMarket,
                onRefresh = onRefreshMarket,
                onTrackQuote = onTrackMarketQuote,
            )
        }

        item(key = "daily_suggestions") {
            DailySuggestionsCard(
                suggestionState = suggestionState,
                canGenerate = marketState is UiState.Success,
                onGenerate = onGenerateSuggestions,
                onTrackAssetHint = onTrackSuggestionAsset,
            )
        }

        item(key = "add_holding_cta") {
            Button(
                onClick = onAddInvestment,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("add_investment_cta"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Add Investment Holding", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (portfolio.holdings.isEmpty()) {
            item(key = "empty_portfolio") {
                EmptyStateCard(
                    title = "Start building your portfolio",
                    subtitle = "Track stocks, mutual funds, bonds, gold, deposits, and crypto alongside your monthly cashflow.",
                    icon = Icons.Rounded.ShowChart,
                    actionLabel = "Add first holding",
                    onAction = onAddInvestment,
                )
            }
        } else {
            // Asset Allocation Card
            item(key = "allocation_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, LedgerTheme.colors.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Asset Allocation",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Portfolio value split by asset class",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            AllocationDonutChart(
                                slices = portfolio.allocation,
                                totalCents = portfolio.totalValueCents,
                                currency = currency,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            portfolio.allocation.forEach { slice ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onFilterSelected(slice.assetType) }
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(slice.assetType.tint),
                                        )
                                        Text(
                                            text = slice.assetType.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            text = "${(slice.share * 100).toInt()}%",
                                            style = MonoLabel,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = MoneyFormatter.format(slice.valueCents, currency),
                                        style = MonoAmountSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Asset filter chips
            if (portfolio.activeAssetTypes.size > 1) {
                item(key = "asset_filters") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        item(key = "filter_all") {
                            FilterChip(
                                selected = selectedFilter == null,
                                onClick = { onFilterSelected(null) },
                                label = { Text("All (${portfolio.holdings.size})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                modifier = Modifier.testTag("invest_filter_all"),
                            )
                        }
                        items(portfolio.activeAssetTypes, key = { it.name }) { type ->
                            val active = selectedFilter == type
                            FilterChip(
                                selected = active,
                                onClick = { onFilterSelected(type) },
                                label = { Text(type.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = type.tint.copy(alpha = 0.18f),
                                    selectedLabelColor = type.tint,
                                ),
                                modifier = Modifier.testTag("invest_filter_${type.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            item(key = "holdings_header") {
                Text(
                    text = "Holdings (${portfolio.filteredHoldings.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            items(portfolio.filteredHoldings, key = { it.id }) { holding ->
                HoldingRowCard(
                    holding = holding,
                    currency = currency,
                    onClick = { onEditInvestment(holding) },
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

@Composable
private fun PortfolioHeroCard(
    portfolio: PortfolioSummary,
    currency: CurrencyOption,
) {
    val isGain = portfolio.totalGainLossCents >= 0L
    val deltaTint = if (isGain) HeroIncomeMint else HeroExpenseCoral

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = HeroStart,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(colors = listOf(HeroStart, HeroMid, HeroEnd))),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.055f),
                    radius = size.minDimension * 0.7f,
                    center = Offset(size.width * 0.92f, size.height * 0.14f),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.04f),
                    radius = size.minDimension * 0.45f,
                    center = Offset(size.width * 0.12f, size.height * 1.05f),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Portfolio Value",
                        style = MaterialTheme.typography.labelLarge,
                        color = HeroMutedInk,
                    )
                    portfolio.totalReturnPercent?.let { ret ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50.dp))
                                .background(deltaTint.copy(alpha = 0.2f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = UnitsFormatter.formatPercent(ret),
                                style = MonoLabel,
                                fontWeight = FontWeight.Medium,
                                color = deltaTint,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = MoneyFormatter.format(portfolio.totalValueCents, currency),
                    style = MonoAmountLarge,
                    color = HeroInk,
                    modifier = Modifier.testTag("portfolio_total_value"),
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalance,
                                contentDescription = "Invested capital",
                                tint = HeroInk,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "Invested",
                                style = MaterialTheme.typography.labelSmall,
                                color = HeroMutedInk,
                            )
                            Text(
                                text = MoneyFormatter.formatCompact(portfolio.totalCostBasisCents, currency),
                                style = MonoAmountMedium,
                                color = HeroInk,
                                maxLines = 1,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(38.dp)
                            .background(Color.White.copy(alpha = 0.14f))
                            .align(Alignment.CenterVertically),
                    )

                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(deltaTint.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isGain) Icons.AutoMirrored.Rounded.TrendingUp
                                else Icons.AutoMirrored.Rounded.TrendingDown,
                                contentDescription = "Gain or loss",
                                tint = deltaTint,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column {
                            Text(
                                text = if (isGain) "Total Gain" else "Total Loss",
                                style = MaterialTheme.typography.labelSmall,
                                color = HeroMutedInk,
                            )
                            Text(
                                text = MoneyFormatter.formatCompact(portfolio.totalGainLossCents, currency),
                                style = MonoAmountMedium,
                                color = deltaTint,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldingRowCard(
    holding: InvestmentHolding,
    currency: CurrencyOption,
    onClick: () -> Unit,
) {
    val type = holding.resolvedAssetType()
    val gainLoss = holding.gainLossCents()
    val isGain = gainLoss >= 0L
    val deltaColor = if (isGain) LedgerTheme.colors.income else LedgerTheme.colors.expense

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LedgerTheme.colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("investment_item_${holding.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(type.tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = type.icon,
                    contentDescription = type.label,
                    tint = type.tint,
                    modifier = Modifier.size(22.dp),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = holding.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                val meta = buildString {
                    append(type.label)
                    append(" · ")
                    append(UnitsFormatter.format(holding.unitsMilli))
                    append(" unit")
                    if (!holding.note.isNullOrBlank()) {
                        append(" · ")
                        append(holding.note)
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = MoneyFormatter.format(holding.currentValueCents, currency),
                    style = MonoAmountSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${MoneyFormatter.format(gainLoss, currency, showSign = true)} (${UnitsFormatter.formatPercent(holding.returnPercent())})",
                    style = MonoLabel,
                    color = deltaColor,
                    maxLines = 1,
                )
            }
        }
    }
}
