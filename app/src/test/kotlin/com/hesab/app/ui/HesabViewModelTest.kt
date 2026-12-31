package com.hesab.app.ui

import com.hesab.app.analytics.ForecastConfidence
import com.hesab.app.data.DeleteCategoryResult
import com.hesab.app.data.HesabRepository
import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.DefaultCategories
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.data.model.TransactionType
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.JalaliDate
import com.hesab.app.util.JalaliYearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HesabViewModelTest {
  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun editingInTomanKeepsTheHiddenRialDigit() =
    runTest(testDispatcher) {
      val repo = FakeHesabRepository()
      val vm = HesabViewModel(repo, initialMonth = JalaliYearMonth(1405, 10))
      val stateJob = launch { vm.uiState.collect {} }
      val loansJob = launch { vm.loans.collect {} }
      advanceUntilIdle()
      val food = vm.uiState.value.categories.first { it.type == TransactionType.EXPENSE }
      val day = JalaliCalendar.toGregorian(1405, 10, 5).toEpochDay()

      vm.toggleCurrencyUnit() // Enter both amounts in rial
      vm.saveTransaction(0L, "123457", TransactionType.EXPENSE, food.id, "", day)
      vm.saveLoan(0L, "وام", "1234567", day, day + 40, food.id, null, "")
      advanceUntilIdle()
      vm.toggleCurrencyUnit() // Edit them in toman
      val id = vm.uiState.value.transactions.single().transaction.id

      vm.saveTransaction(id, "12345", TransactionType.EXPENSE, food.id, "note", day)
      vm.saveLoan(1L, "وام مسکن", "123456", day, day + 40, food.id, null, "")
      advanceUntilIdle()
      val edited = vm.uiState.value.transactions.single().transaction
      assertEquals("note", edited.note)
      assertEquals(123_457L, edited.amountRial)
      assertEquals("وام مسکن", vm.loans.value.single().loan.title)
      assertEquals(1_234_567L, vm.loans.value.single().loan.monthlyAmountRial)

      vm.saveTransaction(id, "40000", TransactionType.EXPENSE, food.id, "note", day)
      advanceUntilIdle()
      assertEquals(400_000L, vm.uiState.value.transactions.single().transaction.amountRial)

      stateJob.cancel()
      loansJob.cancel()
    }

  @Test
  fun calculatesMonthlySummaryAndExpenseBreakdown() =
    runTest(testDispatcher) {
      val repo = FakeHesabRepository()
      val month = JalaliYearMonth(1405, 10)
      val vm = HesabViewModel(repo, initialMonth = month)

      val collectJob = launch { vm.uiState.collect {} }
      advanceUntilIdle()

      val categories = vm.uiState.value.categories
      val food = categories.first { it.type == TransactionType.EXPENSE }
      val salary = categories.first { it.type == TransactionType.INCOME }
      val dayInMonth = JalaliCalendar.toGregorian(1405, 10, 5).toEpochDay()

      assertTrue(vm.saveTransaction(0L, "1000000", TransactionType.INCOME, salary.id, "حقوق", dayInMonth))
      assertTrue(vm.saveTransaction(0L, "250000", TransactionType.EXPENSE, food.id, "ناهار", dayInMonth))
      advanceUntilIdle()

      val state = vm.uiState.value
      assertEquals(10_000_000L, state.totalIncomeRial)
      assertEquals(2_500_000L, state.totalExpenseRial)
      assertEquals(7_500_000L, state.balanceRial)
      assertEquals(1, state.expenseBreakdown.size)
      assertEquals(food.id, state.expenseBreakdown.first().category.id)
      assertEquals(1.0f, state.expenseBreakdown.first().share, 0.001f)

      vm.toggleCurrencyUnit()
      advanceUntilIdle()
      assertEquals(CurrencyUnit.RIAL, vm.uiState.value.currencyUnit)

      collectJob.cancel()
    }

  @Test
  fun blocksDeletingCategoryWithExistingTransactions() =
    runTest(testDispatcher) {
      val repo = FakeHesabRepository()
      val month = JalaliYearMonth(1405, 10)
      val vm = HesabViewModel(repo, initialMonth = month)

      val collectJob = launch { vm.uiState.collect {} }
      advanceUntilIdle()

      assertTrue(vm.addCategory("کافه", TransactionType.EXPENSE, "coffee", 0xFF6A1B9AL))
      advanceUntilIdle()
      val customCategory = vm.uiState.value.categories.first { it.name == "کافه" }
      val dayInMonth = JalaliCalendar.toGregorian(1405, 10, 5).toEpochDay()

      vm.saveTransaction(0L, "120000", TransactionType.EXPENSE, customCategory.id, "", dayInMonth)
      advanceUntilIdle()

      vm.deleteCategory(customCategory)
      advanceUntilIdle()

      assertTrue(vm.uiState.value.categories.any { it.id == customCategory.id })
      assertEquals("این دسته‌بندی تراکنش دارد و قابل حذف نیست.", vm.uiState.value.snackbarMessage)

      collectJob.cancel()
    }

  @Test
  fun editsDefaultAndCustomCategories() =
    runTest(testDispatcher) {
      val repo = FakeHesabRepository()
      val vm = HesabViewModel(repo, initialMonth = JalaliYearMonth(1405, 10))

      val collectJob = launch { vm.uiState.collect {} }
      advanceUntilIdle()

      val defaultCat = vm.uiState.value.categories.first { it.isDefault }
      assertFalse(vm.updateCategory(defaultCat, "   ", "coffee", 0xFF007AFFL))
      assertTrue(vm.updateCategory(defaultCat, "  ناهار و شام  ", "coffee", 0xFF34C759L))
      advanceUntilIdle()

      val updated = vm.uiState.value.categories.first { it.id == defaultCat.id }
      assertEquals("ناهار و شام", updated.name)
      assertEquals("coffee", updated.iconKey)
      assertEquals(0xFF34C759L, updated.colorHex)
      assertEquals("دسته‌بندی «ناهار و شام» ویرایش شد.", vm.uiState.value.snackbarMessage)

      collectJob.cancel()
    }

  @Test
  fun deletesDefaultCategoryAndBlocksDeletingLastCategoryOfType() =
    runTest(testDispatcher) {
      val repo = FakeHesabRepository()
      val vm = HesabViewModel(repo, initialMonth = JalaliYearMonth(1405, 10))

      val collectJob = launch { vm.uiState.collect {} }
      advanceUntilIdle()

      val incomeCategories = vm.uiState.value.categories.filter { it.type == TransactionType.INCOME }
      assertTrue(incomeCategories.size >= 2)

      // Delete all income categories except the last one (all are default starter categories)
      for (category in incomeCategories.dropLast(1)) {
        vm.deleteCategory(category)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.categories.any { it.id == category.id })
      }

      // Attempting to delete the last remaining income category is blocked
      val lastIncome = incomeCategories.last()
      vm.deleteCategory(lastIncome)
      advanceUntilIdle()

      assertTrue(vm.uiState.value.categories.any { it.id == lastIncome.id })
      assertEquals(
        "حداقل یک دسته‌بندی برای هر نوع تراکنش باید وجود داشته باشد.",
        vm.uiState.value.snackbarMessage,
      )

      collectJob.cancel()
    }

  @Test
  fun exposesMonthlyAnalyticsAndNextMonthForecast() =
    runTest(testDispatcher) {
      val repo = FakeHesabRepository()
      val month = JalaliYearMonth(1405, 10)
      val vm =
        HesabViewModel(
          repository = repo,
          initialMonth = month,
          todayProvider = { JalaliDate(1405, 10, 15) },
        )

      val uiJob = launch { vm.uiState.collect {} }
      val analyticsJob = launch { vm.analytics.collect {} }
      advanceUntilIdle()

      val categories = vm.uiState.value.categories
      val food = categories.first { it.type == TransactionType.EXPENSE }
      val salary = categories.first { it.type == TransactionType.INCOME }
      val prevDay = JalaliCalendar.toGregorian(1405, 9, 10).toEpochDay()
      val currDay = JalaliCalendar.toGregorian(1405, 10, 10).toEpochDay()

      assertTrue(vm.saveTransaction(0L, "1000000", TransactionType.INCOME, salary.id, "", prevDay))
      assertTrue(vm.saveTransaction(0L, "400000", TransactionType.EXPENSE, food.id, "", prevDay))
      assertTrue(vm.saveTransaction(0L, "1200000", TransactionType.INCOME, salary.id, "", currDay))
      assertTrue(vm.saveTransaction(0L, "300000", TransactionType.EXPENSE, food.id, "", currDay))
      advanceUntilIdle()

      val analytics = vm.analytics.value
      assertEquals(12_000_000L, analytics.incomeRial)
      assertEquals(3_000_000L, analytics.expenseRial)
      assertEquals(6_000_000L, analytics.projectedMonthEndExpenseRial)
      assertEquals(ForecastConfidence.MEDIUM, analytics.nextMonthForecast.confidence)
      assertEquals(JalaliYearMonth(1405, 11), analytics.nextMonthForecast.targetMonth)
      assertTrue(analytics.nextMonthForecast.predictedExpenseRial > 0L)

      analyticsJob.cancel()
      uiJob.cancel()
    }

  @Test
  fun excludesLiquidityManagementTransactionsFromTotalsBreakdownAndAnalytics() =
    runTest(testDispatcher) {
      val repo = FakeHesabRepository()
      val month = JalaliYearMonth(1405, 10)
      val vm =
        HesabViewModel(
          repository = repo,
          initialMonth = month,
          todayProvider = { JalaliDate(1405, 10, 15) },
        )

      val uiJob = launch { vm.uiState.collect {} }
      val analyticsJob = launch { vm.analytics.collect {} }
      advanceUntilIdle()

      val categories = vm.uiState.value.categories
      val food = categories.first { it.type == TransactionType.EXPENSE && !it.excludeFromTotals }
      val salary = categories.first { it.type == TransactionType.INCOME && !it.excludeFromTotals }
      val liquidityOut =
        categories.first {
          it.type == TransactionType.EXPENSE && it.name == "مدیریت نقدینگی" && it.excludeFromTotals
        }
      val liquidityIn =
        categories.first {
          it.type == TransactionType.INCOME && it.name == "مدیریت نقدینگی" && it.excludeFromTotals
        }
      val dayInMonth = JalaliCalendar.toGregorian(1405, 10, 10).toEpochDay()

      assertTrue(vm.saveTransaction(0L, "1000000", TransactionType.INCOME, salary.id, "حقوق", dayInMonth))
      assertTrue(vm.saveTransaction(0L, "200000", TransactionType.EXPENSE, food.id, "ناهار", dayInMonth))
      // Internal account transfer: withdraw 5,000,000 Toman and deposit 5,000,000 Toman
      assertTrue(
        vm.saveTransaction(0L, "5000000", TransactionType.EXPENSE, liquidityOut.id, "انتقال به بلو", dayInMonth)
      )
      assertTrue(
        vm.saveTransaction(0L, "5000000", TransactionType.INCOME, liquidityIn.id, "واریز از ملت", dayInMonth)
      )
      advanceUntilIdle()

      val state = vm.uiState.value
      // All 4 transactions are still visible in the list
      assertEquals(4, state.transactions.size)
      // Totals and breakdown ONLY count the real income/expense
      assertEquals(10_000_000L, state.totalIncomeRial)
      assertEquals(2_000_000L, state.totalExpenseRial)
      assertEquals(8_000_000L, state.balanceRial)
      assertEquals(1, state.expenseBreakdown.size)
      assertEquals(food.id, state.expenseBreakdown.first().category.id)

      val analytics = vm.analytics.value
      assertEquals(10_000_000L, analytics.incomeRial)
      assertEquals(2_000_000L, analytics.expenseRial)
      assertEquals(1, analytics.expenseCount)
      assertEquals(1, analytics.incomeCount)

      // Per-transaction override: exclude a normal expense AND force-include a liquidity expense
      assertTrue(
        vm.saveTransaction(
          id = 0L,
          amountInput = "900000",
          type = TransactionType.EXPENSE,
          categoryId = food.id,
          note = "هزینه آزمایشی خارج از جمع",
          epochDay = dayInMonth,
          excludeFromTotals = true,
        )
      )
      assertTrue(
        vm.saveTransaction(
          id = 0L,
          amountInput = "100000",
          type = TransactionType.EXPENSE,
          categoryId = liquidityOut.id,
          note = "کارمزد محاسبه‌شده",
          epochDay = dayInMonth,
          excludeFromTotals = false,
        )
      )
      advanceUntilIdle()

      // Total expense increases by 100,000 Toman (1,000,000 Rial) only — the 900,000 Toman excluded tx is ignored
      assertEquals(3_000_000L, vm.uiState.value.totalExpenseRial)
      assertEquals(3_000_000L, vm.analytics.value.expenseRial)

      analyticsJob.cancel()
      uiJob.cancel()
    }
}

private class FakeHesabRepository : HesabRepository {
  private val loans = MutableStateFlow<List<com.hesab.app.data.local.LoanWithInstallments>>(emptyList())
  private val categories = MutableStateFlow<List<CategoryEntity>>(emptyList())
  private val transactions = MutableStateFlow<List<TransactionEntity>>(emptyList())
  private var nextCategoryId = 1L
  private var nextTxId = 1L

  override suspend fun ensureDefaultCategories() {
    if (categories.value.isEmpty()) {
      categories.value = DefaultCategories.items.map { it.copy(id = nextCategoryId++) }
    }
  }

  override fun observeTransactionsInRange(
    startEpochDay: Long,
    endEpochDay: Long,
  ): Flow<List<TransactionWithCategory>> =
    combine(transactions, categories) { txs, cats ->
      val catMap = cats.associateBy { it.id }
      txs
        .filter { it.epochDay in startEpochDay..endEpochDay }
        .sortedWith(compareByDescending<TransactionEntity> { it.epochDay }.thenByDescending { it.createdAtMillis })
        .mapNotNull { tx -> catMap[tx.categoryId]?.let { TransactionWithCategory(tx, it) } }
    }

  override fun observeCategories(): Flow<List<CategoryEntity>> = categories

  override suspend fun saveTransaction(transaction: TransactionEntity) {
    if (transaction.id == 0L) {
      transactions.value = transactions.value + transaction.copy(id = nextTxId++)
    } else {
      transactions.value = transactions.value.map { if (it.id == transaction.id) transaction else it }
    }
  }

  override suspend fun getTransactionWithCategory(transactionId: Long): TransactionWithCategory? {
    val transaction = transactions.value.firstOrNull { it.id == transactionId } ?: return null
    val category = categories.value.firstOrNull { it.id == transaction.categoryId } ?: return null
    return TransactionWithCategory(transaction, category)
  }

  override suspend fun saveParsedSmsTransaction(parsed: com.hesab.app.sms.ParsedBankSms): Boolean {
    if (transactions.value.any { it.smsHash == parsed.smsHash }) return false
    val cat =
      categories.value.firstOrNull { it.type == parsed.type && it.name == parsed.suggestedCategoryName }
        ?: categories.value.firstOrNull { it.type == parsed.type }
        ?: return false
    saveTransaction(
      TransactionEntity(
        amountRial = parsed.amountRial,
        type = parsed.type,
        categoryId = cat.id,
        note = parsed.note,
        epochDay = parsed.epochDay,
        smsHash = parsed.smsHash,
      )
    )
    return true
  }

  override suspend fun reconcileSmsTransactions(
    scannedMessages: List<com.hesab.app.data.ScannedSmsMessage>,
    sinceMillis: Long?,
    isSenderAllowed: (String) -> Boolean,
  ): com.hesab.app.data.SmsSyncResult = com.hesab.app.data.SmsSyncResult()

  override suspend fun deleteTransaction(transaction: TransactionEntity) {
    transactions.value = transactions.value.filterNot { it.id == transaction.id }
  }

  override suspend fun addCategory(
    name: String,
    type: TransactionType,
    iconKey: String,
    colorHex: Long,
  ): Long {
    val id = nextCategoryId++
    categories.value =
      categories.value +
        CategoryEntity(
          id = id,
          name = name,
          type = type,
          iconKey = iconKey,
          colorHex = colorHex,
          isDefault = false,
        )
    return id
  }

  override suspend fun updateCategory(category: CategoryEntity) {
    categories.value =
      categories.value.map {
        if (it.id == category.id) category.copy(name = category.name.trim()) else it
      }
  }

  override suspend fun deleteCategory(category: CategoryEntity): DeleteCategoryResult {
    if (transactions.value.any { it.categoryId == category.id }) {
      return DeleteCategoryResult.HasTransactions
    }
    if (categories.value.count { it.type == category.type } <= 1) {
      return DeleteCategoryResult.LastCategoryOfType
    }
    categories.value = categories.value.filterNot { it.id == category.id }
    return DeleteCategoryResult.Deleted
  }

  override fun observeLoans(): Flow<List<com.hesab.app.data.local.LoanWithInstallments>> = loans

  override suspend fun saveLoan(loan: com.hesab.app.data.local.LoanEntity): Long {
    val saved = loan.copy(id = 1L)
    val category = categories.value.first { it.id == saved.categoryId }
    loans.value =
      listOf(
        com.hesab.app.data.local.LoanWithInstallments(
          loan = saved,
          category = category,
          installments = emptyList(),
        )
      )
    return saved.id
  }

  override suspend fun deleteLoan(loan: com.hesab.app.data.local.LoanEntity) {}

  override suspend fun markInstallmentPaid(installmentId: Long): Boolean = true

  override suspend fun unmarkInstallmentPaid(installmentId: Long) {}
}
