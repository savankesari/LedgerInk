package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesomeMotion
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.analytics.CategoryBreakdownItem
import com.example.domain.analytics.ChartTimeRange
import com.example.domain.analytics.DailyPoint
import com.example.domain.analytics.DashboardAnalyticsState
import com.example.domain.analytics.HeatmapCell
import com.example.domain.analytics.LineChartMode
import com.example.domain.analytics.PaymentModeBreakdownItem
import com.example.domain.analytics.TimeOfDaySlot
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.PaymentMode
import com.example.ui.FilterState
import com.example.ui.components.AnimatedCurrencyText
import com.example.ui.components.HorizontalExpenseTreeDiagram
import com.example.ui.components.TreeBranchNode
import com.example.util.CurrencyFormatter
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    analytics: DashboardAnalyticsState,
    filterState: FilterState,
    isListenerEnabled: Boolean,
    onSelectTimeRange: (ChartTimeRange) -> Unit,
    onSelectLineChartMode: (LineChartMode) -> Unit,
    onSelectCategoryFilter: (ExpenseCategory?) -> Unit,
    onSelectPaymentModeFilter: (PaymentMode?) -> Unit,
    onClearFilters: () -> Unit,
    onOpenManualEntry: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Minimal Apple-Style Top Header
        MinimalTopHeader(
            isListenerEnabled = isListenerEnabled,
            mergedCount = analytics.mergedDuplicatesSavedCount,
            onOpenManualEntry = onOpenManualEntry,
            onOpenNotificationAccess = onOpenNotificationAccess
        )

        // Hero Spend Card with Animated Counter
        MinimalHeroSpendCard(analytics = analytics)

        // Horizontal Tree Diagram Card (Category & Payment Mode Flow)
        HorizontalTreeDiagramCard(
            categoryBreakdowns = analytics.categoryBreakdowns,
            paymentModeBreakdowns = analytics.paymentModeBreakdowns,
            selectedCategory = filterState.selectedCategory,
            selectedPaymentMode = filterState.selectedPaymentMode,
            onSelectCategory = onSelectCategoryFilter,
            onSelectPaymentMode = onSelectPaymentModeFilter
        )

        // Interactive Vico Line Chart Card
        MinimalVicoLineChartCard(
            analytics = analytics,
            filterState = filterState,
            onSelectTimeRange = onSelectTimeRange,
            onSelectLineChartMode = onSelectLineChartMode,
            onClearFilters = onClearFilters
        )

        // Minimal 7x4 Activity Rhythm Matrix
        MinimalHeatmapCard(heatmapGrid = analytics.heatmapGrid)

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun MinimalTopHeader(
    isListenerEnabled: Boolean,
    mergedCount: Int,
    onOpenManualEntry: () -> Unit,
    onOpenNotificationAccess: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "LedgerInk",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Status Dot Pill
            Surface(
                modifier = Modifier.clickable { onOpenNotificationAccess() },
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (isListenerEnabled) Color(0xFF5E7A65)
                                else MaterialTheme.colorScheme.secondary
                            )
                    )
                    Text(
                        text = if (isListenerEnabled) "Live" else "Offline",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (mergedCount > 0) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesomeMotion,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${mergedCount}x Merged",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onOpenManualEntry() }
                    .testTag("dashboard_log_manual_chip"),
                color = MaterialTheme.colorScheme.primary,
                shape = CircleShape
            ) {
                Box(
                    modifier = Modifier.size(38.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Log Expense",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MinimalHeroSpendCard(
    analytics: DashboardAnalyticsState
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(stiffness = Spring.StiffnessLow))
            .testTag("summary_hero_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "This Month",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AnimatedCurrencyText(
                        targetPaise = analytics.totalSpentThisMonthPaise,
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("total_spent_this_month_value")
                    )
                }

                analytics.percentChangeVsLastMonth?.let { pct ->
                    val isDown = pct <= 0f
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isDown) Icons.Default.TrendingDown else Icons.Default.TrendingUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            val sign = if (pct > 0) "+" else ""
                            Text(
                                text = "$sign${pct.roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Two Clean Sub-Pills: Daily Avg & Projected
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.65f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Daily Avg",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = CurrencyFormatter.formatPaise(analytics.dailyAverageThisMonthPaise),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.65f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Month Pace",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = CurrencyFormatter.formatPaise(analytics.projectedMonthEndPaise),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            // Subtle Budget Line if present
            analytics.overallBudgetStatus?.let { budget ->
                val clamped = budget.utilizationRatio.coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Budget",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${(budget.utilizationRatio * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    LinearProgressIndicator(
                        progress = { clamped },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun HorizontalTreeDiagramCard(
    categoryBreakdowns: List<CategoryBreakdownItem>,
    paymentModeBreakdowns: List<PaymentModeBreakdownItem>,
    selectedCategory: ExpenseCategory?,
    selectedPaymentMode: PaymentMode?,
    onSelectCategory: (ExpenseCategory?) -> Unit,
    onSelectPaymentMode: (PaymentMode?) -> Unit
) {
    var showModesTree by remember { mutableStateOf(false) }

    val treeNodes = remember(
        showModesTree,
        categoryBreakdowns,
        paymentModeBreakdowns,
        selectedCategory,
        selectedPaymentMode
    ) {
        if (!showModesTree) {
            if (categoryBreakdowns.isNotEmpty()) {
                categoryBreakdowns.map { item ->
                    TreeBranchNode(
                        id = item.category.name,
                        label = item.category.displayName,
                        amountPaise = item.totalPaise,
                        percentage = item.percentageOfTotal,
                        color = Color(item.category.colorHex),
                        isSelected = selectedCategory == item.category
                    )
                }
            } else {
                ExpenseCategory.entries.take(5).map { cat ->
                    TreeBranchNode(
                        id = cat.name,
                        label = cat.displayName,
                        amountPaise = 0L,
                        percentage = 0f,
                        color = Color(cat.colorHex),
                        isSelected = selectedCategory == cat
                    )
                }
            }
        } else {
            if (paymentModeBreakdowns.isNotEmpty()) {
                paymentModeBreakdowns.map { item ->
                    TreeBranchNode(
                        id = item.paymentMode.name,
                        label = item.paymentMode.shortLabel,
                        amountPaise = item.totalPaise,
                        percentage = item.percentageOfTotal,
                        color = Color(0xFF8A6D5A),
                        isSelected = selectedPaymentMode == item.paymentMode
                    )
                }
            } else {
                PaymentMode.entries.map { mode ->
                    TreeBranchNode(
                        id = mode.name,
                        label = mode.shortLabel,
                        amountPaise = 0L,
                        percentage = 0f,
                        color = Color(0xFF8A6D5A),
                        isSelected = selectedPaymentMode == mode
                    )
                }
            }
        }
    }

    val totalWindowPaise = remember(treeNodes) {
        treeNodes.sumOf { it.amountPaise }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(stiffness = Spring.StiffnessLow))
            .testTag("category_breakdown_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Flow Tree",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = !showModesTree,
                        onClick = { showModesTree = false },
                        label = { Text("Category", style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(50)
                    )
                    FilterChip(
                        selected = showModesTree,
                        onClick = { showModesTree = true },
                        label = { Text("Mode", style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(50)
                    )
                }
            }

            HorizontalExpenseTreeDiagram(
                rootTitle = if (!showModesTree) "Categories" else "Modes",
                rootTotalPaise = totalWindowPaise,
                nodes = treeNodes,
                onNodeClick = { clickedNode ->
                    if (!showModesTree) {
                        val cat = ExpenseCategory.entries.find { it.name == clickedNode.id }
                        onSelectCategory(cat)
                    } else {
                        val mode = PaymentMode.entries.find { it.name == clickedNode.id }
                        onSelectPaymentMode(mode)
                    }
                }
            )
        }
    }
}

@Composable
private fun MinimalVicoLineChartCard(
    analytics: DashboardAnalyticsState,
    filterState: FilterState,
    onSelectTimeRange: (ChartTimeRange) -> Unit,
    onSelectLineChartMode: (LineChartMode) -> Unit,
    onClearFilters: () -> Unit
) {
    val modelProducer = remember { CartesianChartModelProducer() }
    val activeSeries: List<DailyPoint> = when (filterState.lineChartMode) {
        LineChartMode.DAILY_TREND -> analytics.dailyTrendSeries
        LineChartMode.CUMULATIVE_COMPARISON -> analytics.cumulativeThisMonthSeries
    }

    LaunchedEffect(
        filterState.lineChartMode,
        analytics.dailyTrendSeries,
        analytics.cumulativeThisMonthSeries,
        analytics.cumulativeLastMonthSeries
    ) {
        if (filterState.lineChartMode == LineChartMode.DAILY_TREND) {
            val yValues = analytics.dailyTrendSeries.map { it.amountRupees.toDouble() }
                .ifEmpty { listOf(0.0, 0.0) }
            modelProducer.runTransaction {
                lineSeries { series(yValues) }
            }
        } else {
            val thisMonthY = analytics.cumulativeThisMonthSeries.map { it.amountRupees.toDouble() }
                .ifEmpty { listOf(0.0, 0.0) }
            val lastMonthY = analytics.cumulativeLastMonthSeries.map { it.amountRupees.toDouble() }
                .ifEmpty { listOf(0.0, 0.0) }
            modelProducer.runTransaction {
                lineSeries {
                    series(thisMonthY)
                    series(lastMonthY)
                }
            }
        }
    }

    val bottomValueFormatter = remember(activeSeries) {
        CartesianValueFormatter { _, value, _ ->
            val index = value.toInt().coerceIn(0, (activeSeries.size - 1).coerceAtLeast(0))
            activeSeries.getOrNull(index)?.dayLabel ?: "${index + 1}"
        }
    }

    val startValueFormatter = remember {
        CartesianValueFormatter { _, value, _ ->
            val rupees = value.toLong()
            when {
                abs(rupees) >= 1000L -> String.format(Locale.US, "₹%.1fk", rupees / 1000f)
                else -> "₹$rupees"
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vico_line_chart_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Trend",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (filterState.selectedCategory != null || filterState.selectedPaymentMode != null) {
                        IconButton(
                            onClick = onClearFilters,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FilterAltOff,
                                contentDescription = "Reset filter",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    FilterChip(
                        selected = filterState.lineChartMode == LineChartMode.DAILY_TREND,
                        onClick = { onSelectLineChartMode(LineChartMode.DAILY_TREND) },
                        label = { Text("Daily", style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(50)
                    )
                    FilterChip(
                        selected = filterState.lineChartMode == LineChartMode.CUMULATIVE_COMPARISON,
                        onClick = { onSelectLineChartMode(LineChartMode.CUMULATIVE_COMPARISON) },
                        label = { Text("Pace", style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(50)
                    )
                }
            }

            if (filterState.lineChartMode == LineChartMode.DAILY_TREND) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChartTimeRange.entries.forEach { range ->
                        FilterChip(
                            selected = filterState.chartTimeRange == range,
                            onClick = { onSelectTimeRange(range) },
                            label = { Text(range.label, style = MaterialTheme.typography.labelSmall) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
            }

            val primaryLineColor = MaterialTheme.colorScheme.primary
            val secondaryLineColor = MaterialTheme.colorScheme.secondary

            val lineLayer = if (filterState.lineChartMode == LineChartMode.DAILY_TREND) {
                rememberLineCartesianLayer(
                    lineProvider = LineCartesianLayer.LineProvider.series(
                        LineCartesianLayer.rememberLine(
                            fill = LineCartesianLayer.LineFill.single(fill(primaryLineColor)),
                            areaFill = LineCartesianLayer.AreaFill.single(
                                fill(primaryLineColor.copy(alpha = 0.16f))
                            )
                        )
                    )
                )
            } else {
                rememberLineCartesianLayer(
                    lineProvider = LineCartesianLayer.LineProvider.series(
                        LineCartesianLayer.rememberLine(
                            fill = LineCartesianLayer.LineFill.single(fill(primaryLineColor)),
                            areaFill = LineCartesianLayer.AreaFill.single(
                                fill(primaryLineColor.copy(alpha = 0.15f))
                            )
                        ),
                        LineCartesianLayer.rememberLine(
                            fill = LineCartesianLayer.LineFill.single(fill(secondaryLineColor))
                        )
                    )
                )
            }

            CartesianChartHost(
                chart = rememberCartesianChart(
                    lineLayer,
                    startAxis = VerticalAxis.rememberStart(valueFormatter = startValueFormatter),
                    bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = bottomValueFormatter)
                ),
                modelProducer = modelProducer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .testTag("vico_cartesian_chart_host")
            )
        }
    }
}

@Composable
private fun MinimalHeatmapCard(
    heatmapGrid: List<List<HeatmapCell>>
) {
    var selectedCell by remember { mutableStateOf<HeatmapCell?>(null) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("spending_heatmap_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Rhythm",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                AnimatedVisibility(visible = selectedCell != null) {
                    selectedCell?.let { cell ->
                        Text(
                            text = "${cell.dayLabel} ${cell.slot.label} • ${CurrencyFormatter.formatCompactPaise(cell.totalPaise)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.width(36.dp))
                TimeOfDaySlot.entries.forEach { slot ->
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = slot.label.take(3),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            heatmapGrid.forEach { rowCells ->
                val dayLabel = rowCells.firstOrNull()?.dayLabel.orEmpty()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(30.dp)
                    )

                    rowCells.forEach { cell ->
                        val baseColor = MaterialTheme.colorScheme.primary
                        val emptyColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        val cellColor = if (cell.totalPaise == 0L) {
                            emptyColor
                        } else {
                            baseColor.copy(alpha = (0.18f + cell.intensity * 0.82f).coerceIn(0.18f, 1f))
                        }
                        val isSelected = selectedCell == cell

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(cellColor)
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { selectedCell = cell }
                        )
                    }
                }
            }
        }
    }
}
