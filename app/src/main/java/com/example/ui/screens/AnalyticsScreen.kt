package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PieChartOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyOption
import com.example.data.model.LedgerCategory
import com.example.data.model.MoneyFormatter
import com.example.ui.components.BudgetProgressCard
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthSelectorBar
import com.example.ui.theme.LedgerTheme
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.MonoLabel
import com.example.viewmodel.CategoryTotal
import com.example.viewmodel.LedgerSummary

@Composable
fun AnalyticsScreen(
    summary: LedgerSummary,
    currency: CurrencyOption,
    monthlyBudgetCents: Long,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onEditBudget: () -> Unit,
    onCategorySelected: (LedgerCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "month_selector") {
            MonthSelectorBar(
                selectedMonth = summary.selectedMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
            )
        }

        item(key = "budget_card") {
            BudgetProgressCard(
                spentCents = summary.expenseCents,
                budgetCents = monthlyBudgetCents,
                currency = currency,
                onEditBudget = onEditBudget,
            )
        }

        if (summary.expenseBreakdown.isEmpty() && summary.incomeBreakdown.isEmpty()) {
            item(key = "empty_analytics") {
                EmptyStateCard(
                    title = "No data to chart yet",
                    subtitle = "Add income or expenditure entries in ${summary.selectedMonth.formatFull()} to see category breakdowns.",
                    icon = Icons.Rounded.PieChartOutline,
                )
            }
        } else {
            // Spending Donut + Bars
            item(key = "spending_breakdown") {
                BreakdownSectionCard(
                    title = "Spending Breakdown",
                    subtitle = "Tap a category to view its entries",
                    centerLabel = "Spent",
                    totalCents = summary.expenseCents,
                    items = summary.expenseBreakdown,
                    currency = currency,
                    showDonut = true,
                    onCategoryClick = onCategorySelected,
                )
            }

            if (summary.incomeBreakdown.isNotEmpty()) {
                item(key = "income_breakdown") {
                    BreakdownSectionCard(
                        title = "Income Sources",
                        subtitle = "Where your inflows came from",
                        centerLabel = "Earned",
                        totalCents = summary.incomeCents,
                        items = summary.incomeBreakdown,
                        currency = currency,
                        showDonut = false,
                        onCategoryClick = onCategorySelected,
                    )
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

@Composable
private fun BreakdownSectionCard(
    title: String,
    subtitle: String,
    centerLabel: String,
    totalCents: Long,
    items: List<CategoryTotal>,
    currency: CurrencyOption,
    showDonut: Boolean,
    onCategoryClick: (LedgerCategory) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LedgerTheme.colors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = MoneyFormatter.format(totalCents, currency),
                    style = MonoAmountSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (showDonut && items.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CategoryDonutChart(
                        items = items,
                        totalCents = totalCents,
                        currency = currency,
                        centerLabel = centerLabel,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (items.isEmpty()) {
                Text(
                    text = "No entries recorded in this category group yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.forEach { entry ->
                        CategoryBreakdownRow(
                            entry = entry,
                            currency = currency,
                            onClick = { onCategoryClick(entry.category) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryBreakdownRow(
    entry: CategoryTotal,
    currency: CurrencyOption,
    onClick: () -> Unit,
) {
    val animatedShare by animateFloatAsState(
        targetValue = entry.share,
        animationSpec = spring(),
        label = "catShare",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .testTag("breakdown_${entry.category.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(entry.category.tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = entry.category.icon,
                    contentDescription = entry.category.label,
                    tint = entry.category.tint,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.category.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${entry.count} ${if (entry.count == 1) "entry" else "entries"} · ${(entry.share * 100).toInt()}%",
                    style = MonoLabel,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = MoneyFormatter.format(entry.amountCents, currency),
                style = MonoAmountSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            )
        }

        LinearProgressIndicator(
            progress = { animatedShare },
            color = entry.category.tint,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
        )
    }
}
