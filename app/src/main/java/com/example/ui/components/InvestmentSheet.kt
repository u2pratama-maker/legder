package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AssetType
import com.example.data.model.CurrencyOption
import com.example.data.model.DateUtils
import com.example.data.model.InvestmentHolding
import com.example.data.model.MoneyFormatter
import com.example.data.model.UnitsFormatter
import com.example.data.repository.LedgerRepository
import com.example.ui.theme.LedgerTheme
import com.example.ui.theme.MonoAmountMedium

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InvestmentEditorSheet(
    existing: InvestmentHolding?,
    currency: CurrencyOption,
    isSaving: Boolean,
    prefillName: String = "",
    prefillAssetType: AssetType = AssetType.STOCK,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        name: String,
        assetType: AssetType,
        unitsMilli: Long,
        costBasisCents: Long,
        currentValueCents: Long,
        note: String?,
        purchaseEpochDay: Long,
        onError: (String) -> Unit,
    ) -> Unit,
    onDelete: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var nameText by remember(existing, prefillName) { mutableStateOf(existing?.name ?: prefillName) }
    var assetType by remember(existing, prefillAssetType) {
        mutableStateOf(existing?.resolvedAssetType() ?: prefillAssetType)
    }
    var unitsText by remember(existing) {
        mutableStateOf(
            if (existing != null) UnitsFormatter.toInputText(existing.unitsMilli) else "1"
        )
    }
    var costText by remember(existing) {
        mutableStateOf(
            if (existing != null) MoneyFormatter.centsToInputText(existing.costBasisCents, currency) else ""
        )
    }
    var currentValueText by remember(existing) {
        mutableStateOf(
            if (existing != null) MoneyFormatter.centsToInputText(existing.currentValueCents, currency) else ""
        )
    }
    var noteText by remember(existing) { mutableStateOf(existing?.note.orEmpty()) }
    var purchaseEpochDay by remember(existing) {
        mutableLongStateOf(existing?.purchaseEpochDay ?: DateUtils.todayEpochDay())
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (existing == null) "Add Investment" else "Edit Holding",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (existing != null) {
                    TextButton(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = LedgerTheme.colors.expense,
                        ),
                        modifier = Modifier.testTag("delete_investment_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete investment",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete")
                    }
                }
            }

            OutlinedTextField(
                value = nameText,
                onValueChange = {
                    if (it.length <= LedgerRepository.MAX_TITLE_LEN) {
                        nameText = it
                        validationError = null
                    }
                },
                label = { Text("Asset Name / Ticker") },
                placeholder = { Text("e.g., BBCA, SBN SR021, Antam Gold") },
                leadingIcon = { Icon(Icons.Rounded.Label, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("investment_name_input"),
            )

            // Asset Type grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Asset Class",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AssetType.entries.forEach { option ->
                        val isSelected = assetType == option
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) option.tint.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) option.tint else Color.Transparent,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { assetType = option }
                                .testTag("asset_type_${option.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = option.icon,
                                    contentDescription = null,
                                    tint = if (isSelected) option.tint else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) option.tint else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }

            // Invested Capital (Cost Basis)
            OutlinedTextField(
                value = costText,
                onValueChange = { raw ->
                    if (raw.length <= 14 && raw.all { it.isDigit() || it == '.' }) {
                        if (raw.count { it == '.' } <= 1) {
                            costText = raw
                            validationError = null
                        }
                    }
                },
                label = { Text("Invested Amount (${currency.code})") },
                prefix = {
                    Text(
                        text = "${currency.symbol} ",
                        style = MonoAmountMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                placeholder = { Text(if (currency.showDecimals) "0.00" else "0") },
                singleLine = true,
                textStyle = MonoAmountMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("investment_cost_input"),
            )

            // Current Market Value
            OutlinedTextField(
                value = currentValueText,
                onValueChange = { raw ->
                    if (raw.length <= 14 && raw.all { it.isDigit() || it == '.' }) {
                        if (raw.count { it == '.' } <= 1) {
                            currentValueText = raw
                            validationError = null
                        }
                    }
                },
                label = { Text("Current Value (${currency.code})") },
                supportingText = {
                    if (existing == null && currentValueText.isBlank()) {
                        Text("Leave blank to match invested amount")
                    }
                },
                prefix = {
                    Text(
                        text = "${currency.symbol} ",
                        style = MonoAmountMedium,
                        color = LedgerTheme.colors.income,
                    )
                },
                placeholder = { Text(if (currency.showDecimals) "0.00" else "0") },
                singleLine = true,
                textStyle = MonoAmountMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("investment_value_input"),
            )

            // Units & Purchase Date row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = unitsText,
                    onValueChange = { raw ->
                        if (raw.length <= 12 && raw.all { it.isDigit() || it == '.' }) {
                            if (raw.count { it == '.' } <= 1) unitsText = raw
                        }
                    },
                    label = { Text("Units / Qty") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("investment_units_input"),
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { showDatePicker = true }
                        .testTag("investment_date_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = "Purchase date",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text(
                                text = "Bought",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = DateUtils.formatPickerDate(purchaseEpochDay),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = {
                    if (it.length <= LedgerRepository.MAX_NOTE_LEN) noteText = it
                },
                label = { Text("Note (optional)") },
                placeholder = { Text("Broker, maturity date, or target…") },
                leadingIcon = { Icon(Icons.Rounded.Notes, contentDescription = null) },
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("investment_note_input"),
            )

            if (validationError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            Button(
                onClick = {
                    val trimmedName = nameText.trim()
                    val costCents = MoneyFormatter.parseToCents(costText, currency)
                    val valueCents = if (currentValueText.isBlank()) {
                        costCents
                    } else if (currentValueText.trim() == "0" || currentValueText.trim() == "0.0" || currentValueText.trim() == "0.00") {
                        0L
                    } else {
                        MoneyFormatter.parseToCents(currentValueText, currency)
                    }
                    val unitsMilli = if (unitsText.isBlank()) 1000L else UnitsFormatter.parseToMilli(unitsText)

                    when {
                        trimmedName.isEmpty() -> validationError = "Please enter an asset name or ticker."
                        costCents == null -> validationError = "Enter a valid invested amount greater than zero."
                        valueCents == null -> validationError = "Enter a valid current value."
                        unitsMilli == null -> validationError = "Enter a valid quantity greater than zero."
                        else -> onSave(
                            existing?.id,
                            trimmedName,
                            assetType,
                            unitsMilli,
                            costCents,
                            valueCents,
                            noteText.trim().ifEmpty { null },
                            purchaseEpochDay,
                        ) { err ->
                            validationError = err
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_investment_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (existing == null) "Save Holding" else "Update Holding",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateUtils.epochDayToUtcMillis(purchaseEpochDay),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            purchaseEpochDay = DateUtils.utcMillisToEpochDay(millis)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDeleteConfirm && existing != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete holding?") },
            text = { Text("${existing.name} will be permanently removed from your portfolio.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existing.id)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = LedgerTheme.colors.expense,
                    ),
                    modifier = Modifier.testTag("confirm_delete_investment_button"),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
