package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyOption
import com.example.data.model.DateUtils
import com.example.data.model.LedgerCategory
import com.example.data.model.LedgerTransaction
import com.example.data.model.MoneyFormatter
import com.example.data.model.TransactionType
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.TransactionRowCard
import com.example.ui.theme.LedgerTheme
import com.example.ui.theme.MonoLabel
import com.example.viewmodel.LedgerSummary
import com.example.viewmodel.TypeFilter

@Composable
fun LedgerScreen(
    summary: LedgerSummary,
    currency: CurrencyOption,
    searchQuery: String,
    typeFilter: TypeFilter,
    categoryFilter: LedgerCategory?,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSearchChange: (String) -> Unit,
    onTypeFilterChange: (TypeFilter) -> Unit,
    onClearCategoryFilter: () -> Unit,
    onClearAllFilters: () -> Unit,
    onEditTransaction: (LedgerTransaction) -> Unit,
    onAddNew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val grouped = remember(summary.filteredTransactions) {
        summary.filteredTransactions
            .groupBy { it.dateEpochDay }
            .entries
            .sortedByDescending { it.key }
    }

    val hasActiveFilter = searchQuery.isNotBlank() || typeFilter != TypeFilter.ALL || categoryFilter != null

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "month_selector") {
            MonthSelectorBar(
                selectedMonth = summary.selectedMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
            )
        }

        item(key = "search_bar") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search title, category, or note…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchChange("") },
                            modifier = Modifier.testTag("clear_search_button"),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ledger_search_input"),
            )
        }

        item(key = "filter_chips") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(TypeFilter.entries) { filter ->
                    val selected = typeFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { onTypeFilterChange(filter) },
                        label = { Text(filter.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                    )
                }

                if (categoryFilter != null) {
                    item(key = "active_cat_chip") {
                        FilterChip(
                            selected = true,
                            onClick = onClearCategoryFilter,
                            label = { Text(categoryFilter.label) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear category filter",
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = categoryFilter.tint.copy(alpha = 0.18f),
                                selectedLabelColor = categoryFilter.tint,
                                selectedTrailingIconColor = categoryFilter.tint,
                            ),
                            modifier = Modifier.testTag("clear_category_filter_chip"),
                        )
                    }
                }
            }
        }

        if (grouped.isEmpty()) {
            item(key = "empty_ledger") {
                if (hasActiveFilter && summary.monthTransactions.isNotEmpty()) {
                    EmptyStateCard(
                        title = "No matching entries",
                        subtitle = "Try clearing your search or switching the active filter.",
                        icon = Icons.Rounded.SearchOff,
                        actionLabel = "Clear filters",
                        onAction = onClearAllFilters,
                    )
                } else {
                    EmptyStateCard(
                        title = "No transactions in ${summary.selectedMonth.formatFull()}",
                        subtitle = "Tap + to record an income or expenditure entry.",
                        actionLabel = "Add Transaction",
                        onAction = onAddNew,
                    )
                }
            }
        } else {
            grouped.forEach { (epochDay, dayItems) ->
                val dayNet = dayItems.sumOf { tx ->
                    if (tx.resolvedType() == TransactionType.INCOME) tx.amountCents else -tx.amountCents
                }
                item(key = "header_$epochDay") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = DateUtils.formatShortDate(epochDay),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = MoneyFormatter.format(dayNet, currency, showSign = true),
                            style = MonoLabel,
                            color = if (dayNet >= 0L) LedgerTheme.colors.income else LedgerTheme.colors.expense,
                        )
                    }
                }
                items(dayItems, key = { it.id }) { tx ->
                    TransactionRowCard(
                        transaction = tx,
                        currency = currency,
                        onClick = { onEditTransaction(tx) },
                        showDate = false,
                    )
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}
