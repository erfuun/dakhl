package com.hesab.app.analytics

import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.data.model.TransactionType
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.JalaliDate
import com.hesab.app.util.JalaliYearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthlyAnalyticsEngineTest {
  private val foodCategory =
    CategoryEntity(
      id = 1L,
      name = "خوراک و رستوران",
      type = TransactionType.EXPENSE,
      iconKey = "restaurant",
      colorHex = 0xFFFF9500L,
    )
  private val transportCategory =
    CategoryEntity(
      id = 2L,
      name = "حمل‌ونقل",
      type = TransactionType.EXPENSE,
      iconKey = "directions_car",
      colorHex = 0xFF007AFFL,
    )
  private val salaryCategory =
    CategoryEntity(
      id = 3L,
      name = "حقوق",
      type = TransactionType.INCOME,
      iconKey = "work",
      colorHex = 0xFF34C759L,
    )

  private fun tx(
    id: Long,
    year: Int,
    month: Int,
    day: Int,
    amountRial: Long,
    category: CategoryEntity,
  ): TransactionWithCategory =
    TransactionWithCategory(
      transaction =
        TransactionEntity(
          id = id,
          amountRial = amountRial,
          type = category.type,
          categoryId = category.id,
          note = "",
          epochDay = JalaliCalendar.toGregorian(year, month, day).toEpochDay(),
        ),
      category = category,
    )

  @Test
  fun emptyMonthProducesNoForecastAndZeroMetrics() {
    val month = JalaliYearMonth(1405, 10)
    val today = JalaliDate(1405, 10, 15)

    val result = MonthlyAnalyticsEngine.compute(month, today, emptyList())

    assertTrue(result.isCurrentMonth)
    assertEquals(15, result.elapsedDays)
    assertEquals(30, result.totalDaysInMonth)
    assertEquals(0L, result.incomeRial)
    assertEquals(0L, result.expenseRial)
    assertNull(result.savingsRatePercent)
    assertNull(result.expenseChangePercent)
    assertFalse(result.nextMonthForecast.hasEnoughData)
    assertEquals(ForecastConfidence.NONE, result.nextMonthForecast.confidence)
    assertEquals(JalaliYearMonth(1405, 11), result.nextMonthForecast.targetMonth)
    assertTrue(result.insights.isNotEmpty())
  }

  @Test
  fun computesCurrentMonthKpisDailyChartAndMonthOverMonthDelta() {
    val selectedMonth = JalaliYearMonth(1405, 10) // 30 days
    val today = JalaliDate(1405, 10, 10) // 10 days elapsed -> 3x run-rate

    val transactions =
      listOf(
        // Previous month (1405/09): income 10M, expense 2M
        tx(1L, 1405, 9, 1, 10_000_000L, salaryCategory),
        tx(2L, 1405, 9, 5, 2_000_000L, foodCategory),
        // Current month (1405/10): income 12M, expense 3M (2M food on day 3, 1M transport on day 8)
        tx(3L, 1405, 10, 1, 12_000_000L, salaryCategory),
        tx(4L, 1405, 10, 3, 2_000_000L, foodCategory),
        tx(5L, 1405, 10, 8, 1_000_000L, transportCategory),
      )

    val result = MonthlyAnalyticsEngine.compute(selectedMonth, today, transactions)

    assertEquals(12_000_000L, result.incomeRial)
    assertEquals(3_000_000L, result.expenseRial)
    assertEquals(9_000_000L, result.balanceRial)
    assertEquals(75, result.savingsRatePercent)
    assertEquals(300_000L, result.dailyAverageExpenseRial)
    assertEquals(9_000_000L, result.projectedMonthEndExpenseRial)
    assertEquals(50, result.expenseChangePercent) // 2M -> 3M = +50%
    assertEquals(20, result.incomeChangePercent) // 10M -> 12M = +20%
    assertEquals(4L, result.largestExpense?.transaction?.id)
    assertEquals(2, result.expenseBreakdown.size)
    assertEquals(foodCategory.id, result.expenseBreakdown.first().category.id)
    assertEquals(2_000_000L, result.dailyExpenses.first { it.dayOfMonth == 3 }.amountRial)
    assertEquals(1_000_000L, result.dailyExpenses.first { it.dayOfMonth == 8 }.amountRial)
    assertEquals(0L, result.dailyExpenses.first { it.dayOfMonth == 5 }.amountRial)
    assertEquals(ForecastConfidence.MEDIUM, result.nextMonthForecast.confidence)
    assertEquals(2, result.nextMonthForecast.monthsUsed)
  }

  @Test
  fun forecastsNextMonthWithHighConfidenceAndCategoryTrends() {
    val selectedMonth = JalaliYearMonth(1405, 10)
    // Past month view (today is in 1405/11), so all 4 months are complete actuals
    val today = JalaliDate(1405, 11, 5)

    val transactions =
      listOf(
        // Month 7: food 1M, transport 2M, salary 10M
        tx(1L, 1405, 7, 1, 10_000_000L, salaryCategory),
        tx(2L, 1405, 7, 4, 1_000_000L, foodCategory),
        tx(3L, 1405, 7, 6, 2_000_000L, transportCategory),
        // Month 8: food 1.5M, transport 1.8M, salary 10M
        tx(4L, 1405, 8, 1, 10_000_000L, salaryCategory),
        tx(5L, 1405, 8, 4, 1_500_000L, foodCategory),
        tx(6L, 1405, 8, 6, 1_800_000L, transportCategory),
        // Month 9: food 2M, transport 1.2M, salary 11M
        tx(7L, 1405, 9, 1, 11_000_000L, salaryCategory),
        tx(8L, 1405, 9, 4, 2_000_000L, foodCategory),
        tx(9L, 1405, 9, 6, 1_200_000L, transportCategory),
        // Month 10: food 3M, transport 0.8M, salary 12M
        tx(10L, 1405, 10, 1, 12_000_000L, salaryCategory),
        tx(11L, 1405, 10, 4, 3_000_000L, foodCategory),
        tx(12L, 1405, 10, 6, 800_000L, transportCategory),
      )

    val result = MonthlyAnalyticsEngine.compute(selectedMonth, today, transactions)
    val forecast = result.nextMonthForecast

    assertEquals(ForecastConfidence.HIGH, forecast.confidence)
    assertEquals(4, forecast.monthsUsed)
    assertEquals(JalaliYearMonth(1405, 11), forecast.targetMonth)
    assertTrue(forecast.predictedIncomeRial in 11_000_000L..13_500_000L)
    assertTrue(forecast.predictedExpenseRial in 3_200_000L..4_500_000L)
    assertEquals(
      forecast.predictedIncomeRial - forecast.predictedExpenseRial,
      forecast.predictedBalanceRial,
    )

    val foodForecast = forecast.categoryForecasts.first { it.category.id == foodCategory.id }
    val transportForecast =
      forecast.categoryForecasts.first { it.category.id == transportCategory.id }
    assertEquals(ForecastTrend.UP, foodForecast.trend)
    assertEquals(ForecastTrend.DOWN, transportForecast.trend)
    assertEquals(6, result.monthlyTrend.size)
  }

  @Test
  fun computesCustomMonthlyStartDayAndWeeklyReportsAndPerTransactionExcludeOverride() {
    val selectedMonth = JalaliYearMonth(1405, 9) // Azar 1405
    val today = JalaliDate(1405, 10, 15)

    // Custom monthly period starting on day 25: 25 Azar 1405 -> 24 Dey 1405
    val txBeforeCycle = tx(1L, 1405, 9, 20, 5_000_000L, foodCategory)
    val txInCycleAzar = tx(2L, 1405, 9, 26, 2_000_000L, foodCategory)
    val txInCycleDey = tx(3L, 1405, 10, 10, 3_000_000L, transportCategory)
    val txManuallyExcluded =
      tx(4L, 1405, 10, 11, 9_000_000L, foodCategory).let {
        it.copy(transaction = it.transaction.copy(excludeFromTotals = true))
      }
    val txAfterCycle = tx(5L, 1405, 10, 26, 4_000_000L, foodCategory)

    val monthly =
      MonthlyAnalyticsEngine.compute(
        selectedMonth = selectedMonth,
        today = today,
        windowTransactions =
          listOf(txBeforeCycle, txInCycleAzar, txInCycleDey, txManuallyExcluded, txAfterCycle),
        periodType = ReportPeriodType.MONTHLY,
        monthStartDay = 25,
      )

    assertEquals(5_000_000L, monthly.expenseRial)
    assertEquals(2, monthly.expenseCount)
    assertEquals(3, monthly.periodTransactions.size) // includes the manually excluded tx for PDF/list
    assertEquals(JalaliCalendar.toGregorian(1405, 9, 25).toEpochDay(), monthly.periodStartEpochDay)
    assertEquals(JalaliCalendar.toGregorian(1405, 10, 24).toEpochDay(), monthly.periodEndEpochDay)

    // Weekly report anchored on 10 Dey 1405
    val anchorEpoch = JalaliCalendar.toGregorian(1405, 10, 10).toEpochDay()
    val weekly =
      MonthlyAnalyticsEngine.compute(
        selectedMonth = JalaliYearMonth(1405, 10),
        today = today,
        windowTransactions = listOf(txInCycleDey, txManuallyExcluded),
        periodType = ReportPeriodType.WEEKLY,
        weekAnchorEpochDay = anchorEpoch,
      )

    assertEquals(ReportPeriodType.WEEKLY, weekly.periodType)
    assertEquals(7, weekly.dailyExpenses.size)
    assertEquals("شنبه", weekly.dailyExpenses.first().label)
    assertEquals("جمعه", weekly.dailyExpenses.last().label)
    assertEquals(3_000_000L, weekly.expenseRial)
  }
}
