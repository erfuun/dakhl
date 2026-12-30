package com.hesab.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hesab.app.analytics.MonthlyAnalytics
import com.hesab.app.analytics.MonthlyAnalyticsEngine
import com.hesab.app.analytics.ReportPeriodType
import com.hesab.app.data.DeleteCategoryResult
import com.hesab.app.data.HesabRepository
import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.LoanEntity
import com.hesab.app.data.local.LoanInstallmentEntity
import com.hesab.app.data.local.LoanWithInstallments
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.data.local.UncertainMessageEntity
import com.hesab.app.data.model.TransactionType
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.JalaliDate
import com.hesab.app.util.JalaliYearMonth
import com.hesab.app.util.keepHiddenRial
import com.hesab.app.util.parseUserAmountToRial
import com.hesab.app.util.toPersianDigits
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CategoryBreakdown(
  val category: CategoryEntity,
  val totalRial: Long,
  val share: Float,
)

data class HesabUiState(
  val isLoading: Boolean = true,
  val selectedMonth: JalaliYearMonth = JalaliCalendar.today().toYearMonth(),
  val currencyUnit: CurrencyUnit = CurrencyUnit.TOMAN,
  val totalIncomeRial: Long = 0L,
  val totalExpenseRial: Long = 0L,
  val balanceRial: Long = 0L,
  val transactions: List<TransactionWithCategory> = emptyList(),
  val expenseBreakdown: List<CategoryBreakdown> = emptyList(),
  val categories: List<CategoryEntity> = emptyList(),
  val snackbarMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HesabViewModel(
  private val repository: HesabRepository,
  initialMonth: JalaliYearMonth = JalaliCalendar.today().toYearMonth(),
  private val todayProvider: () -> JalaliDate = { JalaliCalendar.today() },
  initialMonthStartDay: Int = 1,
) : ViewModel() {

  private val selectedMonth = MutableStateFlow(initialMonth)
  private val currencyUnit = MutableStateFlow(CurrencyUnit.TOMAN)
  private val snackbarMessage = MutableStateFlow<String?>(null)
  private val reportPeriodType = MutableStateFlow(ReportPeriodType.MONTHLY)
  private val monthStartDay = MutableStateFlow(initialMonthStartDay.coerceIn(1, 29))
  private val selectedWeekAnchorEpochDay =
    MutableStateFlow(todayProvider().toLocalDate().toEpochDay())

  private val monthTransactions =
    selectedMonth.flatMapLatest { month ->
      val (startDay, endDay) = month.epochDayRange()
      repository.observeTransactionsInRange(startDay, endDay)
    }

  private val reportParams =
    combine(selectedMonth, reportPeriodType, monthStartDay, selectedWeekAnchorEpochDay) {
      month,
      periodType,
      startDay,
      weekAnchor ->
      ReportQueryParams(month, periodType, startDay, weekAnchor)
    }

  private val historyTransactions =
    reportParams.flatMapLatest { params ->
      val (startDay, endDay) =
        MonthlyAnalyticsEngine.historyWindowRange(
          selectedMonth = params.month,
          periodType = params.periodType,
          monthStartDay = params.monthStartDay,
          weekAnchorEpochDay = params.weekAnchorEpochDay,
        )
      repository.observeTransactionsInRange(startDay, endDay)
    }

  val loans: StateFlow<List<LoanWithInstallments>> =
    repository
      .observeLoans()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList(),
      )

  /** Messages waiting for the user's answer, or null until they are loaded. */
  val uncertainMessages: StateFlow<List<UncertainMessageEntity>?> =
    repository
      .observeUncertainMessages()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
      )

  val analytics: StateFlow<MonthlyAnalytics> =
    combine(reportParams, historyTransactions) { params, transactions ->
        MonthlyAnalyticsEngine.compute(
          selectedMonth = params.month,
          today = todayProvider(),
          windowTransactions = transactions,
          periodType = params.periodType,
          monthStartDay = params.monthStartDay,
          weekAnchorEpochDay = params.weekAnchorEpochDay,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue =
          MonthlyAnalyticsEngine.compute(
            selectedMonth = initialMonth,
            today = todayProvider(),
            windowTransactions = emptyList(),
            monthStartDay = initialMonthStartDay.coerceIn(1, 29),
          ),
      )

  val uiState: StateFlow<HesabUiState> =
    combine(
        selectedMonth,
        currencyUnit,
        monthTransactions,
        repository.observeCategories(),
        snackbarMessage,
      ) { month, unit, transactions, categories, message ->
        val countableTransactions = transactions.filterNot { it.isExcludedFromTotals }
        val totalIncome =
          countableTransactions
            .filter { it.transaction.type == TransactionType.INCOME }
            .sumOf { it.transaction.amountRial }
        val totalExpense =
          countableTransactions
            .filter { it.transaction.type == TransactionType.EXPENSE }
            .sumOf { it.transaction.amountRial }

        val breakdown =
          if (totalExpense > 0L) {
            countableTransactions
              .filter { it.transaction.type == TransactionType.EXPENSE }
              .groupBy { it.category }
              .map { (category, items) ->
                val sum = items.sumOf { it.transaction.amountRial }
                CategoryBreakdown(
                  category = category,
                  totalRial = sum,
                  share = (sum.toDouble() / totalExpense.toDouble()).toFloat(),
                )
              }
              .sortedByDescending { it.totalRial }
          } else {
            emptyList()
          }

        HesabUiState(
          isLoading = false,
          selectedMonth = month,
          currencyUnit = unit,
          totalIncomeRial = totalIncome,
          totalExpenseRial = totalExpense,
          balanceRial = totalIncome - totalExpense,
          transactions = transactions,
          expenseBreakdown = breakdown,
          categories = categories,
          snackbarMessage = message,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HesabUiState(selectedMonth = initialMonth),
      )

  init {
    viewModelScope.launch { repository.ensureDefaultCategories() }
  }

  fun previousMonth() {
    selectedMonth.value = selectedMonth.value.previous()
  }

  fun nextMonth() {
    selectedMonth.value = selectedMonth.value.next()
  }

  fun setReportPeriodType(type: ReportPeriodType) {
    reportPeriodType.value = type
  }

  fun setMonthStartDay(day: Int) {
    monthStartDay.value = day.coerceIn(1, 29)
  }

  fun previousReportPeriod() {
    if (reportPeriodType.value == ReportPeriodType.WEEKLY) {
      selectedWeekAnchorEpochDay.value -= 7L
    } else {
      previousMonth()
    }
  }

  fun nextReportPeriod() {
    if (reportPeriodType.value == ReportPeriodType.WEEKLY) {
      selectedWeekAnchorEpochDay.value += 7L
    } else {
      nextMonth()
    }
  }

  fun toggleCurrencyUnit() {
    currencyUnit.value =
      if (currencyUnit.value == CurrencyUnit.TOMAN) CurrencyUnit.RIAL else CurrencyUnit.TOMAN
  }

  fun saveTransaction(
    id: Long,
    amountInput: String,
    type: TransactionType,
    categoryId: Long,
    note: String,
    epochDay: Long,
    createdAtMillis: Long = System.currentTimeMillis(),
    bankName: String? = null,
    smsHash: String? = null,
    excludeFromTotals: Boolean? = null,
  ): Boolean {
    val unit = currencyUnit.value
    val amountRial = parseUserAmountToRial(amountInput, unit) ?: return false
    if (categoryId <= 0L) return false
    val cleanedBank = bankName?.trim()?.takeIf { it.isNotEmpty() }
    viewModelScope.launch {
      val original = if (id > 0L) getTransaction(id)?.transaction else null
      repository.saveTransaction(
        TransactionEntity(
          id = id,
          amountRial = keepHiddenRial(amountRial, original?.amountRial, unit),
          type = type,
          categoryId = categoryId,
          note = note.trim(),
          epochDay = epochDay,
          createdAtMillis = createdAtMillis,
          smsHash = smsHash,
          bankName = cleanedBank,
          excludeFromTotals = excludeFromTotals,
        )
      )
    }
    return true
  }

  /** Notes saved outside the sheet of this transaction, e.g. from its notification. */
  fun outsideNotes(transactionId: Long): Flow<String> =
    repository.noteChanges.filter { it.transactionId == transactionId }.map { it.note }

  /** Returns false if the amount is invalid. With [trustSender], also records its other clear messages. */
  fun recordUncertainMessage(
    message: UncertainMessageEntity,
    amountInput: String,
    type: TransactionType,
    trustSender: Boolean,
  ): Boolean {
    val unit = currencyUnit.value
    val inputRial = parseUserAmountToRial(amountInput, unit) ?: return false
    val amountRial = keepHiddenRial(inputRial, message.amountRial, unit)
    viewModelScope.launch {
      val recorded = repository.recordUncertainMessage(message.id, amountRial, type)
      val others =
        if (trustSender) repository.recordUncertainMessagesFrom(setOf(message.sender)) else 0
      snackbarMessage.value =
        when {
          !recorded -> "تراکنش مشابهی قبلاً ثبت شده است."
          others > 0 -> "این تراکنش و ${toPersianDigits(others.toString())} تراکنش دیگر ثبت شد."
          else -> "تراکنش ثبت شد."
        }
    }
    return true
  }

  fun rejectUncertainMessage(message: UncertainMessageEntity) {
    viewModelScope.launch { repository.rejectUncertainMessage(message.id) }
  }

  fun rejectUncertainMessagesFrom(sender: String) {
    viewModelScope.launch { repository.rejectUncertainMessagesFrom(setOf(sender)) }
  }

  suspend fun getTransaction(id: Long): TransactionWithCategory? =
    repository.getTransactionWithCategory(id)

  fun deleteTransaction(transaction: TransactionEntity) {
    viewModelScope.launch { repository.deleteTransaction(transaction) }
  }

  fun addCategory(
    name: String,
    type: TransactionType,
    iconKey: String,
    colorHex: Long,
  ): Boolean {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return false
    viewModelScope.launch { repository.addCategory(trimmed, type, iconKey, colorHex) }
    return true
  }

  fun updateCategory(
    category: CategoryEntity,
    name: String,
    iconKey: String,
    colorHex: Long,
  ): Boolean {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return false
    viewModelScope.launch {
      repository.updateCategory(
        category.copy(name = trimmed, iconKey = iconKey, colorHex = colorHex)
      )
      snackbarMessage.value = "دسته‌بندی «$trimmed» ویرایش شد."
    }
    return true
  }

  fun deleteCategory(category: CategoryEntity) {
    viewModelScope.launch {
      when (repository.deleteCategory(category)) {
        DeleteCategoryResult.Deleted -> {
          snackbarMessage.value = "دسته‌بندی «${category.name}» حذف شد."
        }
        DeleteCategoryResult.HasTransactions -> {
          snackbarMessage.value = "این دسته‌بندی تراکنش دارد و قابل حذف نیست."
        }
        DeleteCategoryResult.LastCategoryOfType -> {
          snackbarMessage.value = "حداقل یک دسته‌بندی برای هر نوع تراکنش باید وجود داشته باشد."
        }
      }
    }
  }

  fun saveLoan(
    id: Long,
    title: String,
    monthlyAmountInput: String,
    startEpochDay: Long,
    endEpochDay: Long,
    categoryId: Long,
    bankName: String?,
    note: String,
  ): Boolean {
    val trimmedTitle = title.trim()
    if (trimmedTitle.isEmpty()) return false
    val unit = currencyUnit.value
    val inputRial = parseUserAmountToRial(monthlyAmountInput, unit) ?: return false
    val original = loans.value.firstOrNull { it.loan.id == id }?.loan
    val amountRial = keepHiddenRial(inputRial, original?.monthlyAmountRial, unit)
    if (categoryId <= 0L || endEpochDay < startEpochDay) return false
    val cleanedBank = bankName?.trim()?.takeIf { it.isNotEmpty() }
    viewModelScope.launch {
      repository.saveLoan(
        LoanEntity(
          id = id,
          title = trimmedTitle,
          monthlyAmountRial = amountRial,
          startEpochDay = startEpochDay,
          endEpochDay = endEpochDay,
          categoryId = categoryId,
          bankName = cleanedBank,
          note = note.trim(),
        )
      )
      snackbarMessage.value =
        if (id == 0L) "وام «$trimmedTitle» ثبت شد." else "وام «$trimmedTitle» ویرایش شد."
    }
    return true
  }

  fun deleteLoan(loan: LoanEntity) {
    viewModelScope.launch {
      repository.deleteLoan(loan)
      snackbarMessage.value = "وام «${loan.title}» حذف شد."
    }
  }

  fun toggleInstallmentPaid(installment: LoanInstallmentEntity) {
    viewModelScope.launch {
      if (installment.isPaid) {
        repository.unmarkInstallmentPaid(installment.id)
        snackbarMessage.value = "پرداخت قسط لغو شد."
      } else {
        val marked = repository.markInstallmentPaid(installment.id)
        if (marked) {
          snackbarMessage.value = "قسط به‌عنوان پرداخت‌شده ثبت شد."
        }
      }
    }
  }

  fun showSnackbar(message: String) {
    snackbarMessage.value = message
  }

  fun clearSnackbar() {
    snackbarMessage.value = null
  }

  companion object {
    fun factory(
      repository: HesabRepository,
      initialMonthStartDay: Int = 1,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          HesabViewModel(
            repository = repository,
            initialMonthStartDay = initialMonthStartDay,
          ) as T
      }
  }
}

private data class ReportQueryParams(
  val month: JalaliYearMonth,
  val periodType: ReportPeriodType,
  val monthStartDay: Int,
  val weekAnchorEpochDay: Long,
)
