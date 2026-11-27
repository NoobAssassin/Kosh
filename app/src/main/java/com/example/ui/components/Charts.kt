package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.analytics.AssetAllocationSlice
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.CategorySpend
import com.example.domain.models.IdealCapProgress
import com.example.domain.models.InvestmentBreakdownItem
import com.example.domain.models.NeedsWantsFutureSummary
import com.example.domain.models.PeriodBarPoint
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.MonoFontFamily

data class DonutSegment(
    val label: String,
    val color: Color,
    val valuePaise: Long,
    val percentage: Float
)

data class HorizontalBarEntry(
    val label: String,
    val subtitle: String? = null,
    val valuePaise: Long,
    val color: Color
)

@Composable
fun CategoryDonutChart(
    items: List<CategorySpend>,
    totalPaise: Long,
    modifier: Modifier = Modifier
) {
    val segments = items.take(6).map {
        DonutSegment(
            label = it.categoryName,
            color = Color(it.colorHex),
            valuePaise = it.amountPaise,
            percentage = it.percentageOfTotal
        )
    }
    GenericDonutChart(
        segments = segments,
        centerLabel = "Total",
        centerValue = IndianCurrencyFormatter.formatPaise(totalPaise),
        totalPaise = totalPaise,
        modifier = modifier
    )
}

@Composable
fun GenericDonutChart(
    segments: List<DonutSegment>,
    centerLabel: String,
    centerValue: String,
    totalPaise: Long,
    modifier: Modifier = Modifier
) {
    if (segments.isEmpty() || totalPaise <= 0L) return

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(136.dp),
            contentAlignment = Alignment.Center
        ) {
            val trackColor = MaterialTheme.colorScheme.surfaceVariant
            Canvas(modifier = Modifier.size(136.dp)) {
                val strokeWidth = 22.dp.toPx()
                val diameter = size.minDimension - strokeWidth
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val arcSize = Size(diameter, diameter)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )

                var startAngle = -90f
                for (item in segments) {
                    val sweep = ((item.valuePaise.toFloat() / totalPaise.toFloat()) * 360f)
                        .coerceAtLeast(2f)
                    drawArc(
                        color = item.color,
                        startAngle = startAngle,
                        sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                    )
                    startAngle += sweep
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Text(
                    text = centerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = centerValue,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (item in segments) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(item.color)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${item.percentage.toInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
fun SpendingTrendLineChart(
    points: List<PeriodBarPoint>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val peakPaise = points.maxOfOrNull { it.expensePaise } ?: 0L

    Column(modifier = modifier.fillMaxWidth()) {
        if (peakPaise > 0L) {
            Text(
                text = "Peak day: ${IndianCurrencyFormatter.formatPaise(peakPaise)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
        ) {
            val maxVal = peakPaise.coerceAtLeast(100L)
            val w = size.width
            val h = size.height
            val padTop = 10.dp.toPx()
            val padBottom = 10.dp.toPx()
            val usableH = (h - padTop - padBottom).coerceAtLeast(10f)

            for (i in 0..2) {
                val y = padTop + usableH * (i / 2f)
                drawLine(
                    color = gridColor.copy(alpha = 0.7f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (points.size == 1) {
                val y = padTop + usableH * (1f - (points.first().expensePaise.toFloat() / maxVal))
                drawCircle(color = lineColor, radius = 5.dp.toPx(), center = Offset(w / 2f, y))
                return@Canvas
            }

            val stepX = w / (points.size - 1).coerceAtLeast(1)
            val linePath = Path()
            val areaPath = Path()

            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val ratio = (pt.expensePaise.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val y = padTop + usableH * (1f - ratio)
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    areaPath.moveTo(x, padTop + usableH)
                    areaPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    areaPath.lineTo(x, y)
                }
                if (idx == points.lastIndex) {
                    areaPath.lineTo(x, padTop + usableH)
                    areaPath.close()
                }
            }

            drawPath(
                path = areaPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.24f), lineColor.copy(alpha = 0.01f))
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = points.firstOrNull()?.label.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (points.size > 2) {
                Text(
                    text = points[points.size / 2].label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = points.lastOrNull()?.label.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun IncomeVsExpenseBarChart(
    points: List<PeriodBarPoint>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return
    val finColors = LocalFinancialColors.current
    val visiblePoints = points.takeLast(8)
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartLegendDot(color = finColors.income, label = "Income")
            ChartLegendDot(color = finColors.expense, label = "Expense")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .padding(horizontal = 4.dp)
        ) {
            val maxVal = visiblePoints.maxOfOrNull { maxOf(it.expensePaise, it.incomePaise) }
                ?.coerceAtLeast(100L) ?: 100L
            val groupWidth = size.width / visiblePoints.size.coerceAtLeast(1)
            val barWidth = (groupWidth * 0.28f).coerceIn(6.dp.toPx(), 18.dp.toPx())
            val maxBarHeight = size.height - 12.dp.toPx()

            for (i in 0..2) {
                val y = 12.dp.toPx() + maxBarHeight * (i / 2f)
                drawLine(
                    color = gridColor.copy(alpha = 0.6f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            visiblePoints.forEachIndexed { idx, pt ->
                val centerX = groupWidth * idx + groupWidth / 2f
                val incH = (pt.incomePaise.toFloat() / maxVal) * maxBarHeight
                val expH = (pt.expensePaise.toFloat() / maxVal) * maxBarHeight

                if (incH > 0f) {
                    drawRoundRect(
                        color = finColors.income,
                        topLeft = Offset(centerX - barWidth - 2.dp.toPx(), size.height - incH),
                        size = Size(barWidth, incH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                if (expH > 0f) {
                    drawRoundRect(
                        color = finColors.expense,
                        topLeft = Offset(centerX + 2.dp.toPx(), size.height - expH),
                        size = Size(barWidth, expH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            visiblePoints.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun HorizontalBreakdownBarChart(
    entries: List<HorizontalBarEntry>,
    modifier: Modifier = Modifier
) {
    if (entries.isEmpty()) return
    val maxVal = entries.maxOfOrNull { it.valuePaise }?.coerceAtLeast(1L) ?: 1L
    val totalVal = entries.sumOf { it.valuePaise.coerceAtLeast(0L) }.coerceAtLeast(1L)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        entries.forEach { entry ->
            val ratio = (entry.valuePaise.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
            val sharePct = ((entry.valuePaise.coerceAtLeast(0L) * 100f) / totalVal).toInt()
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (!entry.subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = entry.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "${IndianCurrencyFormatter.formatPaise(entry.valuePaise)} ($sharePct%)",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        softWrap = false
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio.coerceAtLeast(0.02f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(entry.color)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CashflowAllocationStackedBar(
    expensePaise: Long,
    investedPaise: Long,
    savedPaise: Long,
    incomePaise: Long,
    modifier: Modifier = Modifier
) {
    val finColors = LocalFinancialColors.current
    val outflow = expensePaise + investedPaise + savedPaise
    val remaining = (incomePaise - outflow).coerceAtLeast(0L)
    val total = maxOf(incomePaise, outflow).coerceAtLeast(1L)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (expensePaise > 0L) {
                Box(
                    modifier = Modifier
                        .weight((expensePaise.toFloat() / total).coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .background(finColors.expense)
                )
            }
            if (investedPaise > 0L) {
                Box(
                    modifier = Modifier
                        .weight((investedPaise.toFloat() / total).coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .background(finColors.investment)
                )
            }
            if (savedPaise > 0L) {
                Box(
                    modifier = Modifier
                        .weight((savedPaise.toFloat() / total).coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .background(finColors.savings)
                )
            }
            if (remaining > 0L) {
                Box(
                    modifier = Modifier
                        .weight((remaining.toFloat() / total).coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .background(finColors.income.copy(alpha = 0.45f))
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChartLegendDot(
                color = finColors.expense,
                label = "Expenses ${IndianCurrencyFormatter.formatPaise(expensePaise)}"
            )
            ChartLegendDot(
                color = finColors.investment,
                label = "Invested ${IndianCurrencyFormatter.formatPaise(investedPaise)}"
            )
            ChartLegendDot(
                color = finColors.savings,
                label = "Saved ${IndianCurrencyFormatter.formatPaise(savedPaise)}"
            )
            if (incomePaise > 0L) {
                ChartLegendDot(
                    color = finColors.income.copy(alpha = 0.6f),
                    label = "Unspent ${IndianCurrencyFormatter.formatPaise(remaining)}"
                )
            }
        }
    }
}

@Composable
fun IdealCapComparisonChart(
    items: List<IdealCapProgress>,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val finColors = LocalFinancialColors.current
    val maxPct = items.maxOfOrNull { maxOf(it.targetPercent, it.actualPercentOfIncome) }
        ?.coerceAtLeast(10f) ?: 10f

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartLegendDot(color = MaterialTheme.colorScheme.outline, label = "Ideal Cap %")
            ChartLegendDot(color = MaterialTheme.colorScheme.primary, label = "Actual % (Safe)")
            ChartLegendDot(color = finColors.expense, label = "Over Cap")
        }

        items.forEach { item ->
            val targetRatio = (item.targetPercent / maxPct).coerceIn(0f, 1f)
            val actualRatio = (item.actualPercentOfIncome / maxPct).coerceIn(0f, 1f)
            val actualColor = if (item.isOverCap) finColors.expense else Color(item.colorHex)

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.categoryName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${"%.1f".format(item.actualPercentOfIncome)}% / ${"%.0f".format(item.targetPercent)}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (item.isOverCap) finColors.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        softWrap = false
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    // Ideal cap track marker
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(targetRatio.coerceAtLeast(0.02f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(7.dp))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    )
                    // Actual spend bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(actualRatio.coerceAtLeast(if (item.spentPaise > 0) 0.02f else 0f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(7.dp))
                            .background(actualColor)
                    )
                }
            }
        }
    }
}

@Composable
fun PortfolioValueBarChart(
    items: List<InvestmentBreakdownItem>,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val finColors = LocalFinancialColors.current
    val visible = items.take(6)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartLegendDot(color = MaterialTheme.colorScheme.secondary, label = "Invested")
            ChartLegendDot(color = finColors.investment, label = "Current Value")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .padding(horizontal = 4.dp)
        ) {
            val maxVal = visible.maxOfOrNull { maxOf(it.investedPaise, it.currentValuePaise) }
                ?.coerceAtLeast(100L) ?: 100L
            val groupWidth = size.width / visible.size.coerceAtLeast(1)
            val barWidth = (groupWidth * 0.26f).coerceIn(8.dp.toPx(), 20.dp.toPx())
            val maxBarHeight = size.height - 10.dp.toPx()

            visible.forEachIndexed { idx, item ->
                val centerX = groupWidth * idx + groupWidth / 2f
                val invH = (item.investedPaise.toFloat() / maxVal) * maxBarHeight
                val curH = (item.currentValuePaise.toFloat() / maxVal) * maxBarHeight
                if (invH > 0f) {
                    drawRoundRect(
                        color = Color(0xFF64748B),
                        topLeft = Offset(centerX - barWidth - 2.dp.toPx(), size.height - invH),
                        size = Size(barWidth, invH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                if (curH > 0f) {
                    drawRoundRect(
                        color = Color(item.colorHex),
                        topLeft = Offset(centerX + 2.dp.toPx(), size.height - curH),
                        size = Size(barWidth, curH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            visible.forEach { item ->
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun GoalProgressRingChart(
    savedPaise: Long,
    targetPaise: Long,
    modifier: Modifier = Modifier
) {
    val finColors = LocalFinancialColors.current
    val ratio = if (targetPaise > 0L) (savedPaise.toFloat() / targetPaise.toFloat()).coerceIn(0f, 1f) else 0f
    val pct = if (targetPaise > 0L) ((savedPaise * 100L) / targetPaise).toInt().coerceAtLeast(0) else 0
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(116.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(116.dp)) {
                val strokeWidth = 14.dp.toPx()
                val diameter = size.minDimension - strokeWidth
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val arcSize = Size(diameter, diameter)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )
                drawArc(
                    color = finColors.savings,
                    startAngle = -90f,
                    sweepAngle = ratio * 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = finColors.savings
                )
                Text(
                    text = "Funded",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KeyValueRow(
                label = "Total Saved",
                value = IndianCurrencyFormatter.formatPaise(savedPaise),
                valueColor = finColors.savings
            )
            KeyValueRow(
                label = "Total Target",
                value = IndianCurrencyFormatter.formatPaise(targetPaise)
            )
            KeyValueRow(
                label = "Remaining Needed",
                value = IndianCurrencyFormatter.formatPaise((targetPaise - savedPaise).coerceAtLeast(0L)),
                valueColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ChartLegendDot(
    color: Color,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun NeedsWantsFutureChart(
    summary: NeedsWantsFutureSummary,
    modifier: Modifier = Modifier
) {
    val finColors = LocalFinancialColors.current
    val rows = listOf(
        Triple("Needs (50% rule)", summary.needsPercent to 50f, Pair(summary.needsPaise, MaterialTheme.colorScheme.primary)),
        Triple("Wants (30% rule)", summary.wantsPercent to 30f, Pair(summary.wantsPaise, finColors.expense)),
        Triple("Future / Invest & Save (20%)", summary.futurePercent to 20f, Pair(summary.futurePaise, finColors.savings))
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartLegendDot(color = MaterialTheme.colorScheme.outline, label = "Target %")
            ChartLegendDot(color = MaterialTheme.colorScheme.primary, label = "Actual %")
        }
        rows.forEach { (label, pcts, amountAndColor) ->
            val (actualPct, targetPct) = pcts
            val (amountPaise, accent) = amountAndColor
            val maxScale = maxOf(60f, actualPct, targetPct)
            val targetRatio = (targetPct / maxScale).coerceIn(0f, 1f)
            val actualRatio = (actualPct / maxScale).coerceIn(0f, 1f)

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${IndianCurrencyFormatter.formatPaise(amountPaise)} (${"%.1f".format(actualPct)}%)",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        softWrap = false
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(targetRatio.coerceAtLeast(0.02f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.42f))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(actualRatio.coerceAtLeast(if (amountPaise > 0L) 0.02f else 0f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .background(accent)
                    )
                }
            }
        }
    }
}

@Composable
fun AssetAllocationComparisonChart(
    slices: List<AssetAllocationSlice>,
    modifier: Modifier = Modifier
) {
    if (slices.isEmpty()) return
    val finColors = LocalFinancialColors.current
    val maxPct = slices.maxOfOrNull { maxOf(it.actualPercent, it.targetPercent) }?.coerceAtLeast(25f) ?: 25f

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartLegendDot(color = MaterialTheme.colorScheme.outline, label = "Target %")
            ChartLegendDot(color = finColors.investment, label = "Actual %")
        }
        slices.forEach { slice ->
            val targetRatio = (slice.targetPercent / maxPct).coerceIn(0f, 1f)
            val actualRatio = (slice.actualPercent / maxPct).coerceIn(0f, 1f)
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = slice.type.label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val deltaSign = if (slice.deltaPercent >= 0f) "+" else ""
                    Text(
                        text = "${"%.1f".format(slice.actualPercent)}% / ${"%.0f".format(slice.targetPercent)}% ($deltaSign${"%.1f".format(slice.deltaPercent)}%)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        softWrap = false
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (slice.targetPercent > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(targetRatio.coerceAtLeast(0.02f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        )
                    }
                    if (slice.actualPercent > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(actualRatio.coerceAtLeast(0.02f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(5.dp))
                                .background(finColors.investment)
                        )
                    }
                }
            }
        }
    }
}
