package com.example.domain.analytics

import com.example.data.local.CategoryBudgetEntity
import com.example.data.local.TransactionEntity
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.PaymentMode
import com.example.domain.model.TransactionType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class ChartTimeRange(val label: String, val daysCount: Int) {
    THIS_MONTH("This Month", 30),
    LAST_14_DAYS("14 Days", 14),
    LAST_30_DAYS("30 Days", 30)
}

enum class LineChartMode(val label: String) {
    DAILY_TREND("Daily Spend Trend"),
    CUMULATIVE_COMPARISON("Cumulative vs Last Month")
}

data class DailyPoint(
    val dayLabel: String,
    val dayIndex: Int,
    val amountRupees: Float
)

data class CategoryBreakdownItem(
    val category: ExpenseCategory,
    val totalPaise: Long,
    val transactionCount: Int,
    val percentageOfTotal: Float
)

data class PaymentModeBreakdownItem(
    val paymentMode: PaymentMode,
    val totalPaise: Long,
    val transactionCount: Int,
    val percentageOfTotal: Float
)

enum class TimeOfDaySlot(val label: String, val rangeLabel: String) {
    MORNING("Morning", "6a–12p"),
    AFTERNOON("Afternoon", "12p–5p"),
    EVENING("Evening", "5p–9p"),
    NIGHT("Night", "9p–6a")
}

data class HeatmapCell(
    val dayOfWeekIndex: Int, // 0 = Mon .. 6 = Sun
    val dayLabel: String,
    val slot: TimeOfDaySlot,
    val totalPaise: Long,
    val txCount: Int,
    val intensity: Float // 0f..1f
)

data class BudgetStatusItem(
    val categoryKey: String,
    val title: String,
    val category: ExpenseCategory?, // null for OVERALL
    val spentPaise: Long,
    val limitPaise: Long,
    val utilizationRatio: Float,
    val alertThresholdPercent: Int,
    val isOverThreshold: Boolean,
    val isExceeded: Boolean
)

data class DashboardAnalyticsState(
    val totalSpentThisMonthPaise: Long = 0L,
    val totalIncomeThisMonthPaise: Long = 0L,
    val totalExcludedThisMonthPaise: Long = 0L,
    val dailyAverageThisMonthPaise: Long = 0L,
    val projectedMonthEndPaise: Long = 0L,
    val lastMonthTotalPaise: Long = 0L,
    val percentChangeVsLastMonth: Float? = null,
    val mergedDuplicatesSavedCount: Int = 0,
    val dailyTrendSeries: List<DailyPoint> = emptyList(),
    val cumulativeThisMonthSeries: List<DailyPoint> = emptyList(),
    val cumulativeLastMonthSeries: List<DailyPoint> = emptyList(),
    val categoryBreakdowns: List<CategoryBreakdownItem> = emptyList(),
    val paymentModeBreakdowns: List<PaymentModeBreakdownItem> = emptyList(),
    val heatmapGrid: List<List<HeatmapCell>> = emptyList(), // 7 rows (Mon..Sun) x 4 cols
    val peakHeatmapSummary: String = "No spending patterns recorded yet",
    val overallBudgetStatus: BudgetStatusItem? = null,
    val categoryBudgetStatuses: List<BudgetStatusItem> = emptyList()
)

object LedgerAnalyticsCalculator {

    private val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun compute(
        allTransactions: List<TransactionEntity>,
        budgets: List<CategoryBudgetEntity>,
        timeRange: ChartTimeRange,
        selectedCategoryFilter: ExpenseCategory?,
        selectedPaymentModeFilter: PaymentMode?,
        nowMillis: Long = System.currentTimeMillis()
    ): DashboardAnalyticsState {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val currentYear = cal.get(Calendar.YEAR)
        val currentMonth = cal.get(Calendar.MONTH)
        val currentDayOfMonth = cal.get(Calendar.DAY_OF_MONTH).coerceAtLeast(1)
        val maxDaysInCurrentMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH).coerceAtLeast(28)

        // Start of current month
        val startOfCurrentMonth = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Start & end of previous month
        val prevMonthCal = Calendar.getInstance().apply {
            timeInMillis = startOfCurrentMonth
            add(Calendar.MONTH, -1)
        }
        val startOfPrevMonth = prevMonthCal.timeInMillis
        val maxDaysInPrevMonth = prevMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH).coerceAtLeast(28)

        val thisMonthTxs = allTransactions.filter { it.timestamp >= startOfCurrentMonth }
        val prevMonthTxs = allTransactions.filter {
            it.timestamp in startOfPrevMonth until startOfCurrentMonth
        }

        val thisMonthDebits = thisMonthTxs.filter { it.type == TransactionType.DEBIT }
        val thisMonthCredits = thisMonthTxs.filter { it.type == TransactionType.CREDIT }
        val thisMonthExcluded = thisMonthTxs.filter { it.type == TransactionType.EXCLUDED }
        val prevMonthDebits = prevMonthTxs.filter { it.type == TransactionType.DEBIT }

        val totalSpentThisMonth = thisMonthDebits.sumOf { it.amountPaise }
        val totalIncomeThisMonth = thisMonthCredits.sumOf { it.amountPaise }
        val totalExcludedThisMonth = thisMonthExcluded.sumOf { it.amountPaise }
        val lastMonthTotal = prevMonthDebits.sumOf { it.amountPaise }

        val dailyAverage = totalSpentThisMonth / currentDayOfMonth
        val projectedMonthEnd = dailyAverage * maxDaysInCurrentMonth

        val percentChange = if (lastMonthTotal > 0L) {
            ((totalSpentThisMonth - lastMonthTotal).toFloat() / lastMonthTotal.toFloat()) * 100f
        } else {
            null
        }

        val mergedDuplicatesCount = allTransactions.count { it.isMergedDuplicate }

        // Apply chart filters (Category & PaymentMode) to debit transactions
        val filteredDebits = allTransactions.filter { tx ->
            tx.type == TransactionType.DEBIT &&
                (selectedCategoryFilter == null || tx.category == selectedCategoryFilter) &&
                (selectedPaymentModeFilter == null || tx.paymentMode == selectedPaymentModeFilter)
        }

        // 1. Daily Trend Series (for selected TimeRange)
        val dailyTrendSeries = buildDailyTrendSeries(
            filteredDebits = filteredDebits,
            timeRange = timeRange,
            nowMillis = nowMillis,
            startOfCurrentMonth = startOfCurrentMonth,
            currentDayOfMonth = currentDayOfMonth
        )

        // 2. Cumulative Month vs. Last Month Series
        val (cumThisMonth, cumLastMonth) = buildCumulativeComparisonSeries(
            thisMonthDebits = thisMonthDebits.filter { tx ->
                (selectedCategoryFilter == null || tx.category == selectedCategoryFilter) &&
                    (selectedPaymentModeFilter == null || tx.paymentMode == selectedPaymentModeFilter)
            },
            prevMonthDebits = prevMonthDebits.filter { tx ->
                (selectedCategoryFilter == null || tx.category == selectedCategoryFilter) &&
                    (selectedPaymentModeFilter == null || tx.paymentMode == selectedPaymentModeFilter)
            },
            currentDayOfMonth = currentDayOfMonth,
            maxDaysInPrevMonth = maxDaysInPrevMonth
        )

        // 3. Category & Payment Mode Breakdowns (for active window or current month/30D)
        val windowStart = when (timeRange) {
            ChartTimeRange.THIS_MONTH -> startOfCurrentMonth
            ChartTimeRange.LAST_14_DAYS -> nowMillis - 14L * 24L * 3600_000L
            ChartTimeRange.LAST_30_DAYS -> nowMillis - 30L * 24L * 3600_000L
        }
        val windowDebits = allTransactions.filter {
            it.type == TransactionType.DEBIT && it.timestamp >= windowStart
        }
        val windowTotalPaise = windowDebits.sumOf { it.amountPaise }.coerceAtLeast(1L)

        val categoryBreakdowns = windowDebits
            .groupBy { it.category }
            .map { (cat, list) ->
                val sum = list.sumOf { it.amountPaise }
                CategoryBreakdownItem(
                    category = cat,
                    totalPaise = sum,
                    transactionCount = list.size,
                    percentageOfTotal = (sum.toFloat() / windowTotalPaise.toFloat()) * 100f
                )
            }
            .sortedByDescending { it.totalPaise }

        val paymentModeBreakdowns = windowDebits
            .groupBy { it.paymentMode }
            .map { (mode, list) ->
                val sum = list.sumOf { it.amountPaise }
                PaymentModeBreakdownItem(
                    paymentMode = mode,
                    totalPaise = sum,
                    transactionCount = list.size,
                    percentageOfTotal = (sum.toFloat() / windowTotalPaise.toFloat()) * 100f
                )
            }
            .sortedByDescending { it.totalPaise }

        // 4. 7x4 Day-of-Week & Time-of-Day Heatmap
        val (heatmapGrid, peakSummary) = buildHeatmap(filteredDebits)

        // 5. Budgets Evaluation (Current Month) — Default to 0 when not set
        val budgetMap = budgets.associateBy { it.categoryKey }
        val overallBudgetEntity = budgetMap["OVERALL"]
        val overallLimitPaise = overallBudgetEntity?.monthlyLimitPaise ?: 0L
        val overallThreshold = overallBudgetEntity?.alertThresholdPercent ?: 80
        val overallRatio = if (overallLimitPaise > 0L) {
            totalSpentThisMonth.toFloat() / overallLimitPaise.toFloat()
        } else 0f

        val overallBudgetStatus = BudgetStatusItem(
            categoryKey = "OVERALL",
            title = "Overall Monthly Budget",
            category = null,
            spentPaise = totalSpentThisMonth,
            limitPaise = overallLimitPaise,
            utilizationRatio = overallRatio,
            alertThresholdPercent = overallThreshold,
            isOverThreshold = overallLimitPaise > 0L && (overallRatio * 100f).roundToInt() >= overallThreshold,
            isExceeded = overallLimitPaise > 0L && totalSpentThisMonth > overallLimitPaise
        )

        val spentByCategoryThisMonth = thisMonthDebits
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }

        val categoryBudgetStatuses = ExpenseCategory.entries
            .filter { it != ExpenseCategory.TRANSFERS }
            .map { cat ->
                val budgetEntity = budgetMap[cat.name]
                val limitPaise = budgetEntity?.monthlyLimitPaise ?: 0L
                val threshold = budgetEntity?.alertThresholdPercent ?: 80
                val spent = spentByCategoryThisMonth[cat] ?: 0L
                val ratio = if (limitPaise > 0L) {
                    spent.toFloat() / limitPaise.toFloat()
                } else 0f
                BudgetStatusItem(
                    categoryKey = cat.name,
                    title = cat.displayName,
                    category = cat,
                    spentPaise = spent,
                    limitPaise = limitPaise,
                    utilizationRatio = ratio,
                    alertThresholdPercent = threshold,
                    isOverThreshold = limitPaise > 0L && (ratio * 100f).roundToInt() >= threshold,
                    isExceeded = limitPaise > 0L && spent > limitPaise
                )
            }
            .sortedByDescending { it.spentPaise }

        return DashboardAnalyticsState(
            totalSpentThisMonthPaise = totalSpentThisMonth,
            totalIncomeThisMonthPaise = totalIncomeThisMonth,
            totalExcludedThisMonthPaise = totalExcludedThisMonth,
            dailyAverageThisMonthPaise = dailyAverage,
            projectedMonthEndPaise = projectedMonthEnd,
            lastMonthTotalPaise = lastMonthTotal,
            percentChangeVsLastMonth = percentChange,
            mergedDuplicatesSavedCount = mergedDuplicatesCount,
            dailyTrendSeries = dailyTrendSeries,
            cumulativeThisMonthSeries = cumThisMonth,
            cumulativeLastMonthSeries = cumLastMonth,
            categoryBreakdowns = categoryBreakdowns,
            paymentModeBreakdowns = paymentModeBreakdowns,
            heatmapGrid = heatmapGrid,
            peakHeatmapSummary = peakSummary,
            overallBudgetStatus = overallBudgetStatus,
            categoryBudgetStatuses = categoryBudgetStatuses
        )
    }

    private fun buildDailyTrendSeries(
        filteredDebits: List<TransactionEntity>,
        timeRange: ChartTimeRange,
        nowMillis: Long,
        startOfCurrentMonth: Long,
        currentDayOfMonth: Int
    ): List<DailyPoint> {
        val dateFormat = SimpleDateFormat("dd MMM", Locale.US)
        val dayKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        val daysToPlot = when (timeRange) {
            ChartTimeRange.THIS_MONTH -> currentDayOfMonth.coerceAtLeast(7)
            ChartTimeRange.LAST_14_DAYS -> 14
            ChartTimeRange.LAST_30_DAYS -> 30
        }

        val totalsByDayKey = filteredDebits
            .groupBy { dayKeyFormat.format(Date(it.timestamp)) }
            .mapValues { (_, txs) -> txs.sumOf { it.amountPaise } / 100f }

        val cal = Calendar.getInstance()
        val points = mutableListOf<DailyPoint>()

        for (i in (daysToPlot - 1) downTo 0) {
            cal.timeInMillis = nowMillis
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val key = dayKeyFormat.format(cal.time)
            val label = dateFormat.format(cal.time)
            val rupees = totalsByDayKey[key] ?: 0f
            points.add(
                DailyPoint(
                    dayLabel = label,
                    dayIndex = (daysToPlot - 1) - i,
                    amountRupees = rupees
                )
            )
        }
        return points
    }

    private fun buildCumulativeComparisonSeries(
        thisMonthDebits: List<TransactionEntity>,
        prevMonthDebits: List<TransactionEntity>,
        currentDayOfMonth: Int,
        maxDaysInPrevMonth: Int
    ): Pair<List<DailyPoint>, List<DailyPoint>> {
        val cal = Calendar.getInstance()

        val thisMonthByDay = IntArray(32)
        for (tx in thisMonthDebits) {
            cal.timeInMillis = tx.timestamp
            val dom = cal.get(Calendar.DAY_OF_MONTH).coerceIn(1, 31)
            thisMonthByDay[dom] += (tx.amountPaise / 100L).toInt()
        }

        val prevMonthByDay = IntArray(32)
        for (tx in prevMonthDebits) {
            cal.timeInMillis = tx.timestamp
            val dom = cal.get(Calendar.DAY_OF_MONTH).coerceIn(1, 31)
            prevMonthByDay[dom] += (tx.amountPaise / 100L).toInt()
        }

        val horizonDays = maxOf(currentDayOfMonth, 15).coerceAtMost(31)
        val cumThis = mutableListOf<DailyPoint>()
        val cumLast = mutableListOf<DailyPoint>()

        var runningThis = 0f
        var runningLast = 0f

        for (day in 1..horizonDays) {
            if (day <= currentDayOfMonth) {
                runningThis += thisMonthByDay[day].toFloat()
            }
            if (day <= maxDaysInPrevMonth) {
                runningLast += prevMonthByDay[day].toFloat()
            }
            cumThis.add(
                DailyPoint(
                    dayLabel = "Day $day",
                    dayIndex = day - 1,
                    amountRupees = runningThis
                )
            )
            cumLast.add(
                DailyPoint(
                    dayLabel = "Day $day",
                    dayIndex = day - 1,
                    amountRupees = runningLast
                )
            )
        }

        return cumThis to cumLast
    }

    private fun buildHeatmap(debits: List<TransactionEntity>): Pair<List<List<HeatmapCell>>, String> {
        val totals = Array(7) { LongArray(4) }
        val counts = Array(7) { IntArray(4) }
        val cal = Calendar.getInstance()

        for (tx in debits) {
            cal.timeInMillis = tx.timestamp
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            // Convert Calendar.SUNDAY(1)..SATURDAY(7) to Monday(0)..Sunday(6)
            val rowIndex = when (dow) {
                Calendar.MONDAY -> 0
                Calendar.TUESDAY -> 1
                Calendar.WEDNESDAY -> 2
                Calendar.THURSDAY -> 3
                Calendar.FRIDAY -> 4
                Calendar.SATURDAY -> 5
                else -> 6
            }
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val colIndex = when (hour) {
                in 6..11 -> 0 // Morning
                in 12..16 -> 1 // Afternoon
                in 17..20 -> 2 // Evening
                else -> 3 // Night
            }
            totals[rowIndex][colIndex] += tx.amountPaise
            counts[rowIndex][colIndex] += 1
        }

        var maxCellPaise = 0L
        var peakRow = 0
        var peakCol = 0

        for (r in 0 until 7) {
            for (c in 0 until 4) {
                if (totals[r][c] > maxCellPaise) {
                    maxCellPaise = totals[r][c]
                    peakRow = r
                    peakCol = c
                }
            }
        }

        val slots = TimeOfDaySlot.entries
        val grid = (0 until 7).map { r ->
            (0 until 4).map { c ->
                val cellPaise = totals[r][c]
                val intensity = if (maxCellPaise > 0L) {
                    (cellPaise.toFloat() / maxCellPaise.toFloat()).coerceIn(0f, 1f)
                } else 0f
                HeatmapCell(
                    dayOfWeekIndex = r,
                    dayLabel = DAY_NAMES[r],
                    slot = slots[c],
                    totalPaise = cellPaise,
                    txCount = counts[r][c],
                    intensity = intensity
                )
            }
        }

        val peakSummary = if (maxCellPaise > 0L) {
            "Peak window: ${DAY_NAMES[peakRow]} ${slots[peakCol].label} (${slots[peakCol].rangeLabel})"
        } else {
            "No spending patterns recorded yet"
        }

        return grid to peakSummary
    }
}
