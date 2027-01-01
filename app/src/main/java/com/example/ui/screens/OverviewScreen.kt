package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyOption
import com.example.data.model.LedgerTransaction
import com.example.data.model.MoneyFormatter
import com.example.data.model.TransactionType
import com.example.data.model.YearMonthKey
import com.example.ui.components.BudgetProgressCard
import com.example.ui.components.CashflowBarChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.TransactionRowCard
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
import com.example.ui.theme.MonoLabel
import com.example.viewmodel.LedgerSummary

@Composable
fun OverviewScreen(
    summary: LedgerSummary,
    currency: CurrencyOption,
    monthlyBudgetCents: Long,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonth: (YearMonthKey) -> Unit,
    onQuickAdd: (TransactionType) -> Unit,
    onEditTransaction: (LedgerTransaction) -> Unit,
    onEditBudget: () -> Unit,
    onSeeAllTransactions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val recentTransactions = summary.monthTransactions.take(5)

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

        item(key = "hero_balance") {
            NetBalanceHeroCard(
                summary = summary,
                currency = currency,
            )
        }

        item(key = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = { onQuickAdd(TransactionType.INCOME) },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LedgerTheme.colors.incomeContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("quick_add_income"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Add Income", style = MaterialTheme.typography.labelLarge)
                }

                Button(
                    onClick = { onQuickAdd(TransactionType.EXPENSE) },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LedgerTheme.colors.expenseContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("quick_add_expense"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Add Expense", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (monthlyBudgetCents > 0L) {
            item(key = "budget_snapshot") {
                BudgetProgressCard(
                    spentCents = summary.expenseCents,
                    budgetCents = monthlyBudgetCents,
                    currency = currency,
                    onEditBudget = onEditBudget,
                )
            }
        }

        item(key = "cashflow_chart") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, LedgerTheme.colors.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "6-Month Cashflow",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Tap any month below to switch your view",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    CashflowBarChart(
                        points = summary.sixMonthCashflow,
                        selectedMonth = summary.selectedMonth,
                        onMonthSelected = onSelectMonth,
                    )
                }
            }
        }

        item(key = "recent_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Recent Transactions",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (summary.monthTransactions.isNotEmpty()) {
                    TextButton(
                        onClick = onSeeAllTransactions,
                        modifier = Modifier.testTag("see_all_transactions_button"),
                    ) {
                        Text(text = "See All")
                    }
                }
            }
        }

        if (recentTransactions.isEmpty()) {
            item(key = "empty_recent") {
                EmptyStateCard(
                    title = "No transactions in ${summary.selectedMonth.formatShort()}",
                    subtitle = "Log your first income or expense to start tracking live monthly cashflow.",
                    actionLabel = "Add first entry",
                    onAction = { onQuickAdd(TransactionType.EXPENSE) },
                )
            }
        } else {
            items(recentTransactions, key = { it.id }) { tx ->
                TransactionRowCard(
                    transaction = tx,
                    currency = currency,
                    onClick = { onEditTransaction(tx) },
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

@Composable
private fun NetBalanceHeroCard(
    summary: LedgerSummary,
    currency: CurrencyOption,
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = HeroStart,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(HeroStart, HeroMid, HeroEnd),
                    )
                ),
        ) {
            // Subtle architectural circles for depth
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.055f),
                    radius = size.minDimension * 0.72f,
                    center = Offset(size.width * 0.94f, size.height * 0.12f),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.04f),
                    radius = size.minDimension * 0.50f,
                    center = Offset(size.width * 0.08f, size.height * 1.05f),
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
                        text = "${summary.selectedMonth.formatShort()} Net Cashflow",
                        style = MaterialTheme.typography.labelLarge,
                        color = HeroMutedInk,
                    )

                    summary.savingsRatePercent?.let { rate ->
                        val pillBg = if (rate >= 0) HeroIncomeMint.copy(alpha = 0.18f)
                        else HeroExpenseCoral.copy(alpha = 0.22f)
                        val pillInk = if (rate >= 0) HeroIncomeMint else HeroExpenseCoral
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50.dp))
                                .background(pillBg)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = if (rate >= 0) "Saved $rate%" else "Deficit ${-rate}%",
                                style = MonoLabel,
                                fontWeight = FontWeight.Medium,
                                color = pillInk,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = MoneyFormatter.format(
                        summary.netBalanceCents,
                        currency,
                        showSign = summary.netBalanceCents > 0L,
                    ),
                    style = MonoAmountLarge,
                    color = HeroInk,
                    modifier = Modifier.testTag("hero_net_balance"),
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Total ledger balance: ${MoneyFormatter.format(summary.allTimeBalanceCents, currency)}",
                    style = MonoLabel,
                    color = HeroMutedInk.copy(alpha = 0.85f),
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HeroMetricColumn(
                        label = "Income",
                        amount = MoneyFormatter.format(summary.incomeCents, currency),
                        icon = Icons.Rounded.ArrowDownward,
                        tint = HeroIncomeMint,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(38.dp)
                            .background(Color.White.copy(alpha = 0.14f))
                            .align(Alignment.CenterVertically),
                    )
                    HeroMetricColumn(
                        label = "Expenditure",
                        amount = MoneyFormatter.format(summary.expenseCents, currency),
                        icon = Icons.Rounded.ArrowUpward,
                        tint = HeroExpenseCoral,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricColumn(
    label: String,
    amount: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        }
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = HeroMutedInk,
            )
            Text(
                text = amount,
                style = MonoAmountMedium,
                color = HeroInk,
                maxLines = 1,
            )
        }
    }
}
