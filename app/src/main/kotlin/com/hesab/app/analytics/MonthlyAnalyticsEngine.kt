package com.hesab.app.analytics

import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.data.model.TransactionType
import com.hesab.app.ui.CategoryBreakdown
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.JalaliDate
import com.hesab.app.util.JalaliYearMonth
import com.hesab.app.util.toPersianDigits
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class ForecastConfidence {
  NONE,
  LOW,
  MEDIUM,
  HIGH,
}

enum class ForecastTrend {
  UP,
  DOWN,
  STABLE,
}

data class DailyExpensePoint(
  val dayOfMonth: Int,
  val amountRial: Long,
)

data class MonthTrendPoint(
  val month: JalaliYearMonth,
  val incomeRial: Long,
  val expenseRial: Long,
) {
  val balanceRial: Long
    get() = incomeRial - expenseRial
}

data class CategoryForecast(
  val category: CategoryEntity,
  val predictedRial: Long,
  val share: Float,
  val trend: ForecastTrend,
)

data class NextMonthForecast(
  val targetMonth: JalaliYearMonth,
  val predictedIncomeRial: Long,
  val predictedExpenseRial: Long,
  val predictedBalanceRial: Long,
  val confidence: ForecastConfidence,
  val monthsUsed: Int,
  val categoryForecasts: List<CategoryForecast>,
) {
  val hasEnoughData: Boolean
    get() = monthsUsed > 0
}

data class MonthlyAnalytics(
  val selectedMonth: JalaliYearMonth,
  val isCurrentMonth: Boolean,
  val elapsedDays: Int,
  val totalDaysInMonth: Int,
  val incomeRial: Long,
  val expenseRial: Long,
  val balanceRial: Long,
  val savingsRatePercent: Int?,
  val expenseCount: Int,
  val incomeCount: Int,
  val dailyAverageExpenseRial: Long,
  val projectedMonthEndExpenseRial: Long,
  val previousMonthExpenseRial: Long,
  val previousMonthIncomeRial: Long,
  val expenseChangePercent: Int?,
  val incomeChangePercent: Int?,
  val largestExpense: TransactionWithCategory?,
  val expenseBreakdown: List<CategoryBreakdown>,
  val dailyExpenses: List<DailyExpensePoint>,
  val monthlyTrend: List<MonthTrendPoint>,
  val nextMonthForecast: NextMonthForecast,
  val insights: List<String>,
)

object MonthlyAnalyticsEngine {
  const val HISTORY_MONTHS: Int = 6

  fun historyWindowRange(selectedMonth: JalaliYearMonth): Pair<Long, Long> {
    val firstMonth = selectedMonth.minusMonths(HISTORY_MONTHS - 1)
    val (startEpochDay, _) = firstMonth.epochDayRange()
    val (_, endEpochDay) = selectedMonth.epochDayRange()
    return startEpochDay to endEpochDay
  }

  fun compute(
    selectedMonth: JalaliYearMonth,
    today: JalaliDate,
    windowTransactions: List<TransactionWithCategory>,
  ): MonthlyAnalytics {
    val countableTransactions = windowTransactions.filterNot { it.category.excludeFromTotals }
    val windowMonths = (HISTORY_MONTHS - 1 downTo 0).map { selectedMonth.minusMonths(it) }
    val monthRanges = windowMonths.associateWith { it.epochDayRange() }
    val txsByMonth =
      windowMonths.associateWith { month ->
        val (start, end) = monthRanges.getValue(month)
        countableTransactions.filter { it.transaction.epochDay in start..end }
      }

    val currentTxs = txsByMonth[selectedMonth].orEmpty()
    val previousMonth = selectedMonth.previous()
    val previousTxs = txsByMonth[previousMonth].orEmpty()

    val incomeTxs = currentTxs.filter { it.transaction.type == TransactionType.INCOME }
    val expenseTxs = currentTxs.filter { it.transaction.type == TransactionType.EXPENSE }
    val incomeRial = incomeTxs.sumOf { it.transaction.amountRial }
    val expenseRial = expenseTxs.sumOf { it.transaction.amountRial }
    val balanceRial = incomeRial - expenseRial

    val previousIncomeRial =
      previousTxs
        .filter { it.transaction.type == TransactionType.INCOME }
        .sumOf { it.transaction.amountRial }
    val previousExpenseRial =
      previousTxs
        .filter { it.transaction.type == TransactionType.EXPENSE }
        .sumOf { it.transaction.amountRial }

    val savingsRatePercent =
      if (incomeRial > 0L) {
        ((balanceRial.toDouble() / incomeRial.toDouble()) * 100.0).roundToInt()
      } else {
        null
      }

    val totalDaysInMonth = JalaliCalendar.monthLength(selectedMonth.year, selectedMonth.month)
    val todayMonth = today.toYearMonth()
    val isCurrentMonth = selectedMonth == todayMonth
    val isFutureMonth =
      selectedMonth.year > todayMonth.year ||
        (selectedMonth.year == todayMonth.year && selectedMonth.month > todayMonth.month)

    val elapsedDays =
      when {
        isFutureMonth -> 0
        isCurrentMonth -> today.day.coerceIn(1, totalDaysInMonth)
        else -> totalDaysInMonth
      }

    val dailyAverageExpenseRial =
      if (elapsedDays > 0 && expenseRial > 0L) {
        (expenseRial.toDouble() / elapsedDays.toDouble()).roundToLong()
      } else {
        0L
      }

    val projectedMonthEndExpenseRial =
      if (isCurrentMonth && elapsedDays > 0 && expenseRial > 0L) {
        (expenseRial.toDouble() / elapsedDays.toDouble() * totalDaysInMonth.toDouble())
          .roundToLong()
      } else {
        expenseRial
      }

    val expenseChangePercent = percentChange(previousExpenseRial, expenseRial)
    val incomeChangePercent = percentChange(previousIncomeRial, incomeRial)

    val expenseBreakdown =
      if (expenseRial > 0L) {
        expenseTxs
          .groupBy { it.category }
          .map { (category, items) ->
            val sum = items.sumOf { it.transaction.amountRial }
            CategoryBreakdown(
              category = category,
              totalRial = sum,
              share = (sum.toDouble() / expenseRial.toDouble()).toFloat(),
            )
          }
          .sortedByDescending { it.totalRial }
      } else {
        emptyList()
      }

    val largestExpense = expenseTxs.maxByOrNull { it.transaction.amountRial }

    val dailyExpenseMap =
      expenseTxs
        .groupBy { tx ->
          JalaliCalendar.fromGregorian(LocalDate.ofEpochDay(tx.transaction.epochDay)).day
        }
        .mapValues { (_, items) -> items.sumOf { it.transaction.amountRial } }

    val dailyExpenses =
      (1..totalDaysInMonth).map { day ->
        DailyExpensePoint(dayOfMonth = day, amountRial = dailyExpenseMap[day] ?: 0L)
      }

    val monthlyTrend =
      windowMonths.map { month ->
        val txs = txsByMonth[month].orEmpty()
        MonthTrendPoint(
          month = month,
          incomeRial =
            txs
              .filter { it.transaction.type == TransactionType.INCOME }
              .sumOf { it.transaction.amountRial },
          expenseRial =
            txs
              .filter { it.transaction.type == TransactionType.EXPENSE }
              .sumOf { it.transaction.amountRial },
        )
      }

    val forecast =
      computeNextMonthForecast(
        selectedMonth = selectedMonth,
        todayMonth = todayMonth,
        elapsedDays = elapsedDays,
        totalDaysInMonth = totalDaysInMonth,
        monthlyTrend = monthlyTrend,
        txsByMonth = txsByMonth,
      )

    val insights =
      buildInsights(
        incomeRial = incomeRial,
        expenseRial = expenseRial,
        balanceRial = balanceRial,
        savingsRatePercent = savingsRatePercent,
        expenseChangePercent = expenseChangePercent,
        topCategory = expenseBreakdown.firstOrNull(),
        forecast = forecast,
      )

    return MonthlyAnalytics(
      selectedMonth = selectedMonth,
      isCurrentMonth = isCurrentMonth,
      elapsedDays = elapsedDays,
      totalDaysInMonth = totalDaysInMonth,
      incomeRial = incomeRial,
      expenseRial = expenseRial,
      balanceRial = balanceRial,
      savingsRatePercent = savingsRatePercent,
      expenseCount = expenseTxs.size,
      incomeCount = incomeTxs.size,
      dailyAverageExpenseRial = dailyAverageExpenseRial,
      projectedMonthEndExpenseRial = projectedMonthEndExpenseRial,
      previousMonthExpenseRial = previousExpenseRial,
      previousMonthIncomeRial = previousIncomeRial,
      expenseChangePercent = expenseChangePercent,
      incomeChangePercent = incomeChangePercent,
      largestExpense = largestExpense,
      expenseBreakdown = expenseBreakdown,
      dailyExpenses = dailyExpenses,
      monthlyTrend = monthlyTrend,
      nextMonthForecast = forecast,
      insights = insights,
    )
  }

  private fun computeNextMonthForecast(
    selectedMonth: JalaliYearMonth,
    todayMonth: JalaliYearMonth,
    elapsedDays: Int,
    totalDaysInMonth: Int,
    monthlyTrend: List<MonthTrendPoint>,
    txsByMonth: Map<JalaliYearMonth, List<TransactionWithCategory>>,
  ): NextMonthForecast {
    val activeMonths = monthlyTrend.filter { it.incomeRial > 0L || it.expenseRial > 0L }
    val targetMonth = selectedMonth.next()

    if (activeMonths.isEmpty()) {
      return NextMonthForecast(
        targetMonth = targetMonth,
        predictedIncomeRial = 0L,
        predictedExpenseRial = 0L,
        predictedBalanceRial = 0L,
        confidence = ForecastConfidence.NONE,
        monthsUsed = 0,
        categoryForecasts = emptyList(),
      )
    }

    val priorActiveExpenses =
      activeMonths.filter { it.month != todayMonth && it.expenseRial > 0L }.map { it.expenseRial }
    val priorAvgExpense =
      if (priorActiveExpenses.isNotEmpty()) priorActiveExpenses.average().roundToLong() else 0L

    val expenseScaleForCurrent =
      if (selectedMonth == todayMonth && elapsedDays > 0) {
        totalDaysInMonth.toDouble() / elapsedDays.toDouble()
      } else {
        1.0
      }

    val effectiveExpenseSeries =
      activeMonths.map { point ->
        if (point.month == todayMonth && elapsedDays > 0) {
          when {
            elapsedDays >= 5 -> (point.expenseRial.toDouble() * expenseScaleForCurrent).roundToLong()
            priorAvgExpense > 0L -> maxOf(point.expenseRial, priorAvgExpense)
            else -> (point.expenseRial.toDouble() * expenseScaleForCurrent).roundToLong()
          }
        } else {
          point.expenseRial
        }
      }

    val effectiveIncomeSeries = activeMonths.map { it.incomeRial }

    val predictedExpense = forecastSeries(effectiveExpenseSeries)
    val predictedIncome = forecastSeries(effectiveIncomeSeries)
    val predictedBalance = predictedIncome - predictedExpense

    val confidence =
      when (activeMonths.size) {
        1 -> ForecastConfidence.LOW
        2, 3 -> ForecastConfidence.MEDIUM
        else -> ForecastConfidence.HIGH
      }

    // Per-category forecast across active months
    val categoriesById = mutableMapOf<Long, CategoryEntity>()
    val activeMonthKeys = activeMonths.map { it.month }
    val perMonthCategoryTotals =
      activeMonthKeys.associateWith { month ->
        val txs = txsByMonth[month].orEmpty().filter { it.transaction.type == TransactionType.EXPENSE }
        val scale =
          if (month == todayMonth && elapsedDays >= 5) expenseScaleForCurrent else 1.0
        txs
          .groupBy { it.category.id }
          .mapValues { (_, items) ->
            categoriesById[items.first().category.id] = items.first().category
            (items.sumOf { it.transaction.amountRial }.toDouble() * scale).roundToLong()
          }
      }

    val rawCategoryPredictions =
      categoriesById.values
        .map { category ->
          val series = activeMonthKeys.map { month -> perMonthCategoryTotals[month]?.get(category.id) ?: 0L }
          val predicted = weightedMovingAverage(series)
          val trend = detectTrend(series)
          Triple(category, predicted, trend)
        }
        .filter { it.second > 0L }
        .sortedByDescending { it.second }
        .take(6)

    val totalCategoryPredicted = rawCategoryPredictions.sumOf { it.second }.coerceAtLeast(1L)
    val categoryForecasts =
      rawCategoryPredictions.map { (category, predicted, trend) ->
        CategoryForecast(
          category = category,
          predictedRial = predicted,
          share = (predicted.toDouble() / totalCategoryPredicted.toDouble()).toFloat(),
          trend = trend,
        )
      }

    return NextMonthForecast(
      targetMonth = targetMonth,
      predictedIncomeRial = predictedIncome,
      predictedExpenseRial = predictedExpense,
      predictedBalanceRial = predictedBalance,
      confidence = confidence,
      monthsUsed = activeMonths.size,
      categoryForecasts = categoryForecasts,
    )
  }

  private fun forecastSeries(values: List<Long>): Long {
    if (values.isEmpty()) return 0L
    val base = weightedMovingAverage(values)
    if (values.size < 2 || base <= 0L) return base

    val priorAvg = weightedMovingAverage(values.dropLast(1))
    if (priorAvg <= 0L) return base

    val rawDelta = (values.last() - priorAvg).toDouble() / priorAvg.toDouble()
    val dampedAdjustment = (rawDelta * 0.35).coerceIn(-0.15, 0.15)
    return (base.toDouble() * (1.0 + dampedAdjustment)).roundToLong().coerceAtLeast(0L)
  }

  private fun weightedMovingAverage(values: List<Long>): Long {
    if (values.isEmpty()) return 0L
    var weightedSum = 0.0
    var totalWeight = 0.0
    values.forEachIndexed { index, value ->
      val weight = (index + 1).toDouble()
      weightedSum += value.toDouble() * weight
      totalWeight += weight
    }
    return if (totalWeight > 0.0) (weightedSum / totalWeight).roundToLong() else 0L
  }

  private fun detectTrend(series: List<Long>): ForecastTrend {
    if (series.size < 2) return ForecastTrend.STABLE
    val priorAvg = series.dropLast(1).average()
    val latest = series.last().toDouble()
    if (priorAvg <= 0.0) return if (latest > 0.0) ForecastTrend.UP else ForecastTrend.STABLE
    val delta = (latest - priorAvg) / priorAvg
    return when {
      delta > 0.10 -> ForecastTrend.UP
      delta < -0.10 -> ForecastTrend.DOWN
      else -> ForecastTrend.STABLE
    }
  }

  private fun percentChange(previous: Long, current: Long): Int? {
    if (previous <= 0L) return null
    return (((current - previous).toDouble() / previous.toDouble()) * 100.0).roundToInt()
  }

  private fun buildInsights(
    incomeRial: Long,
    expenseRial: Long,
    balanceRial: Long,
    savingsRatePercent: Int?,
    expenseChangePercent: Int?,
    topCategory: CategoryBreakdown?,
    forecast: NextMonthForecast,
  ): List<String> {
    val result = mutableListOf<String>()

    if (savingsRatePercent != null) {
      if (savingsRatePercent >= 0) {
        result += "نرخ پس‌انداز این ماه ${toPersianDigits(savingsRatePercent.toString())}٪ است."
      } else {
        result += "هزینه‌های این ماه از درآمد بیشتر بوده است."
      }
    } else if (expenseRial > 0L && incomeRial == 0L) {
      result += "درآمدی برای این ماه ثبت نشده است."
    }

    if (expenseChangePercent != null) {
      val absPct = toPersianDigits(abs(expenseChangePercent).toString())
      when {
        expenseChangePercent > 3 -> result += "هزینه‌ها نسبت به ماه قبل $absPct٪ افزایش داشته است."
        expenseChangePercent < -3 -> result += "هزینه‌ها نسبت به ماه قبل $absPct٪ کاهش داشته است."
        else -> result += "هزینه‌ها تقریباً هم‌سطح ماه قبل بوده است."
      }
    }

    if (topCategory != null) {
      val pct = toPersianDigits((topCategory.share * 100f).roundToInt().toString())
      result += "بیشترین هزینه مربوط به «${topCategory.category.name}» ($pct٪) بوده است."
    }

    if (forecast.hasEnoughData) {
      if (forecast.predictedBalanceRial >= 0L) {
        result += "بر اساس روند اخیر، برای ${forecast.targetMonth.format()} تراز مثبت پیش‌بینی می‌شود."
      } else {
        result += "بر اساس روند اخیر، در ${forecast.targetMonth.format()} احتمال کسری بودجه وجود دارد."
      }
    }

    if (result.isEmpty() && balanceRial == 0L) {
      result += "با ثبت تراکنش‌های این ماه، تحلیل و پیش‌بینی هوشمند اینجا نمایش داده می‌شود."
    }

    return result
  }
}
