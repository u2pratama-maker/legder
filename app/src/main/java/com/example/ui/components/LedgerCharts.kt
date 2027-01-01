package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyOption
import com.example.data.model.MoneyFormatter
import com.example.data.model.YearMonthKey
import com.example.ui.theme.LedgerTheme
import com.example.ui.theme.MonoAmountMedium
import com.example.ui.theme.MonoLabel
import com.example.viewmodel.CategoryTotal
import com.example.viewmodel.MonthlyCashflowPoint
import kotlin.math.max

@Composable
fun CashflowBarChart(
    points: List<MonthlyCashflowPoint>,
    selectedMonth: YearMonthKey,
    onMonthSelected: (YearMonthKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val incomeColor = LedgerTheme.colors.income
    val expenseColor = LedgerTheme.colors.expense
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val maxVal = remember(points) {
        max(1L, points.maxOfOrNull { max(it.incomeCents, it.expenseCents) } ?: 1L)
    }

    var reveal by remember { mutableStateOf(false) }
    LaunchedEffect(points) { reveal = true }
    val animProgress by animateFloatAsState(
        targetValue = if (reveal) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "barReveal",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        // Legend row
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 12.dp),
        ) {
            LegendDot(color = incomeColor, label = "Income")
            LegendDot(color = expenseColor, label = "Expenditure")
        }

        // Bar canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp),
        ) {
            val h = size.height
            val w = size.width
            // Subtle baseline & midpoint grid
            drawLine(
                color = gridColor,
                start = Offset(0f, h * 0.5f),
                end = Offset(w, h * 0.5f),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = gridColor,
                start = Offset(0f, h - 1.dp.toPx()),
                end = Offset(w, h - 1.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )

            if (points.isEmpty()) return@Canvas
            val slotW = w / points.size.toFloat()
            val barW = (slotW * 0.24f).coerceAtMost(14.dp.toPx())
            val gap = 4.dp.toPx()
            val radius = CornerRadius(5.dp.toPx(), 5.dp.toPx())

            points.forEachIndexed { index, pt ->
                val centerX = slotW * index + slotW / 2f
                val isSelected = pt.yearMonth == selectedMonth
                val alpha = if (isSelected) 1f else 0.55f

                val incHeight = ((pt.incomeCents.toFloat() / maxVal.toFloat()) * (h - 10.dp.toPx()) * animProgress)
                    .coerceAtLeast(if (pt.incomeCents > 0L) 4.dp.toPx() else 0f)
                val expHeight = ((pt.expenseCents.toFloat() / maxVal.toFloat()) * (h - 10.dp.toPx()) * animProgress)
                    .coerceAtLeast(if (pt.expenseCents > 0L) 4.dp.toPx() else 0f)

                if (incHeight > 0f) {
                    drawRoundRect(
                        color = incomeColor.copy(alpha = alpha),
                        topLeft = Offset(centerX - barW - gap / 2f, h - incHeight),
                        size = Size(barW, incHeight),
                        cornerRadius = radius,
                    )
                }
                if (expHeight > 0f) {
                    drawRoundRect(
                        color = expenseColor.copy(alpha = alpha),
                        topLeft = Offset(centerX + gap / 2f, h - expHeight),
                        size = Size(barW, expHeight),
                        cornerRadius = radius,
                    )
                }
            }
        }

        // Interactive month labels (48.dp touch target height)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            points.forEach { pt ->
                val isSelected = pt.yearMonth == selectedMonth
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onMonthSelected(pt.yearMonth) }
                        .testTag("chart_month_${pt.yearMonth.year}_${pt.yearMonth.month}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else Color.Transparent
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = pt.yearMonth.formatShort(),
                            style = MonoLabel,
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun CategoryDonutChart(
    items: List<CategoryTotal>,
    totalCents: Long,
    currency: CurrencyOption,
    centerLabel: String,
    modifier: Modifier = Modifier,
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    var reveal by remember { mutableStateOf(false) }
    LaunchedEffect(items, totalCents) { reveal = true }
    val sweepScale by animateFloatAsState(
        targetValue = if (reveal) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "donutSweep",
    )

    Box(
        modifier = modifier.size(196.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            val strokeWidth = 22.dp.toPx()
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(inset, inset)

            // Base ring track
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )

            if (items.isNotEmpty() && totalCents > 0L) {
                var startAngle = -90f
                val gapDegrees = if (items.size > 1) 2.5f else 0f
                items.forEach { entry ->
                    val rawSweep = entry.share * 360f * sweepScale
                    val sweep = (rawSweep - gapDegrees).coerceAtLeast(1.5f)
                    drawArc(
                        color = entry.category.tint,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke,
                    )
                    startAngle += rawSweep
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = MoneyFormatter.formatCompact(totalCents, currency),
                style = MonoAmountMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun AllocationDonutChart(
    slices: List<com.example.data.model.AllocationSlice>,
    totalCents: Long,
    currency: CurrencyOption,
    centerLabel: String = "Portfolio",
    modifier: Modifier = Modifier,
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    var reveal by remember { mutableStateOf(false) }
    LaunchedEffect(slices, totalCents) { reveal = true }
    val sweepScale by animateFloatAsState(
        targetValue = if (reveal) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "allocDonutSweep",
    )

    Box(
        modifier = modifier.size(188.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            val strokeWidth = 22.dp.toPx()
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )

            if (slices.isNotEmpty() && totalCents > 0L) {
                var startAngle = -90f
                val gapDegrees = if (slices.size > 1) 2.5f else 0f
                slices.forEach { slice ->
                    if (slice.share > 0f) {
                        val rawSweep = slice.share * 360f * sweepScale
                        val sweep = (rawSweep - gapDegrees).coerceAtLeast(1.5f)
                        drawArc(
                            color = slice.assetType.tint,
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = stroke,
                        )
                        startAngle += rawSweep
                    }
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = MoneyFormatter.formatCompact(totalCents, currency),
                style = MonoAmountMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
