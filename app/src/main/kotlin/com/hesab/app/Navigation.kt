package com.hesab.app

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.hesab.app.analytics.ReportPrefs
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.quicknote.QuickNoteNotifier
import com.hesab.app.sms.SmsSenderPrefs
import com.hesab.app.ui.HesabViewModel
import com.hesab.app.ui.analytics.AnalyticsScreen
import com.hesab.app.ui.categories.CategoriesScreen
import com.hesab.app.ui.home.HomeScreen
import com.hesab.app.ui.home.TransactionSheet
import com.hesab.app.ui.home.UncertainMessagesSheet
import com.hesab.app.ui.loans.LoansScreen
import com.hesab.app.ui.theme.AppleTheme

@Composable
fun MainNavigation(
  pendingOpenTransactionId: Long? = null,
  onConsumePendingTransactionId: () -> Unit = {},
  isReviewRequested: Boolean = false,
  onConsumeReviewRequest: () -> Unit = {},
) {
  val context = LocalContext.current
  val app = context.applicationContext as HesabApplication
  val viewModel: HesabViewModel =
    viewModel(
      factory =
        HesabViewModel.factory(
          repository = app.repository,
          initialMonthStartDay = ReportPrefs.getMonthStartDay(context),
        )
    )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val analytics by viewModel.analytics.collectAsStateWithLifecycle()
  val loans by viewModel.loans.collectAsStateWithLifecycle()
  val uncertainMessages by viewModel.uncertainMessages.collectAsStateWithLifecycle()
  var showUncertainMessages by remember { mutableStateOf(false) }
  val backStack = rememberNavBackStack(HomeRoute)

  // Each open transaction gets its own sheet. One opened from a notification stacks on top of
  // whatever is already open, so it never replaces fields the user is still editing.
  var openTransactions by remember { mutableStateOf(emptyList<TransactionWithCategory>()) }

  fun openTransaction(item: TransactionWithCategory) {
    if (openTransactions.none { it.transaction.id == item.transaction.id }) {
      openTransactions = openTransactions + item
    }
  }

  fun closeTransaction(id: Long) {
    openTransactions = openTransactions.filterNot { it.transaction.id == id }
  }

  LaunchedEffect(pendingOpenTransactionId) {
    val id = pendingOpenTransactionId ?: return@LaunchedEffect
    val item = viewModel.getTransaction(id)
    if (item != null) {
      openTransaction(item)
    } else {
      viewModel.showSnackbar("این تراکنش دیگر وجود ندارد.")
    }
    onConsumePendingTransactionId()
  }

  LaunchedEffect(isReviewRequested) {
    if (isReviewRequested) {
      showUncertainMessages = true
      onConsumeReviewRequest()
    }
  }

  LaunchedEffect(uncertainMessages, showUncertainMessages) {
    if (uncertainMessages?.isEmpty() == true) {
      showUncertainMessages = false
      QuickNoteNotifier.cancelUncertainMessages(context)
    }
  }

  Crossfade(targetState = uiState.isLoading, label = "app_loading_transition") { loading ->
    if (loading) {
      DakhlLoadingScreen()
    } else {
      NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryProvider =
          entryProvider {
            entry<HomeRoute> {
              HomeScreen(
                uiState = uiState,
                uncertainMessageCount = uncertainMessages?.size ?: 0,
                onReviewMessages = { showUncertainMessages = true },
                onOpenTransaction = ::openTransaction,
                onPreviousMonth = viewModel::previousMonth,
                onNextMonth = viewModel::nextMonth,
                onToggleCurrency = viewModel::toggleCurrencyUnit,
                onOpenCategories = { backStack.add(CategoriesRoute) },
                onOpenAnalytics = { backStack.add(AnalyticsRoute) },
                onOpenLoans = { backStack.add(LoansRoute) },
                onSaveTransaction = viewModel::saveTransaction,
                onDeleteTransaction = viewModel::deleteTransaction,
                onShowMessage = viewModel::showSnackbar,
                onSnackbarShown = viewModel::clearSnackbar,
              )
            }
            entry<CategoriesRoute> {
              CategoriesScreen(
                categories = uiState.categories,
                snackbarMessage = uiState.snackbarMessage,
                onBack = { backStack.removeLastOrNull() },
                onAddCategory = viewModel::addCategory,
                onUpdateCategory = viewModel::updateCategory,
                onDeleteCategory = viewModel::deleteCategory,
                onSnackbarShown = viewModel::clearSnackbar,
              )
            }
            entry<AnalyticsRoute> {
              AnalyticsScreen(
                analytics = analytics,
                currencyUnit = uiState.currencyUnit,
                onBack = { backStack.removeLastOrNull() },
                onPreviousPeriod = viewModel::previousReportPeriod,
                onNextPeriod = viewModel::nextReportPeriod,
                onSelectPeriodType = viewModel::setReportPeriodType,
                onSelectMonthStartDay = { day ->
                  ReportPrefs.setMonthStartDay(context, day)
                  viewModel.setMonthStartDay(day)
                },
                onToggleCurrency = viewModel::toggleCurrencyUnit,
              )
            }
            entry<LoansRoute> {
              LoansScreen(
                loans = loans,
                categories = uiState.categories,
                currencyUnit = uiState.currencyUnit,
                snackbarMessage = uiState.snackbarMessage,
                onBack = { backStack.removeLastOrNull() },
                onSaveLoan = viewModel::saveLoan,
                onDeleteLoan = viewModel::deleteLoan,
                onToggleInstallmentPaid = viewModel::toggleInstallmentPaid,
                onSnackbarShown = viewModel::clearSnackbar,
              )
            }
          },
      )
    }
  }

  val messagesToReview = uncertainMessages.orEmpty()
  if (showUncertainMessages && messagesToReview.isNotEmpty()) {
    UncertainMessagesSheet(
      messages = messagesToReview,
      currencyUnit = uiState.currencyUnit,
      onRecord = { message, amount, type, trustSender ->
        val isValid = viewModel.recordUncertainMessage(message, amount, type, trustSender)
        if (isValid && trustSender) SmsSenderPrefs.addAllowedSender(context, message.sender)
        isValid
      },
      onReject = viewModel::rejectUncertainMessage,
      onBlockSender = { message ->
        SmsSenderPrefs.addBlockedSender(context, message.sender)
        viewModel.rejectUncertainMessagesFrom(message.sender)
      },
      onDismiss = { showUncertainMessages = false },
    )
  }

  // The sheet resets the category if it is missing from the list, so wait for categories to load.
  if (!uiState.isLoading) {
    for (item in openTransactions) {
      key(item.transaction.id) {
        TransactionSheet(
          initial = item,
          categories = uiState.categories,
          currencyUnit = uiState.currencyUnit,
          onDismiss = { closeTransaction(item.transaction.id) },
          onSave = viewModel::saveTransaction,
          onDelete = { transaction ->
            viewModel.deleteTransaction(transaction)
            closeTransaction(transaction.id)
          },
          outsideNotes = remember { viewModel.outsideNotes(item.transaction.id) },
        )
      }
    }
  }
}

@Composable
private fun DakhlLoadingScreen() {
  val colors = AppleTheme.colors
  Box(
    modifier = Modifier.fillMaxSize().background(colors.groupedBackground),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Image(
        painter = painterResource(id = R.drawable.ic_splash_logo),
        contentDescription = "لوگوی دخل",
        modifier = Modifier.size(116.dp),
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = "دخل",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = colors.label,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "مدیریت هوشمند دخل و خرج",
        style = MaterialTheme.typography.bodySmall,
        color = colors.secondaryLabel,
      )
      Spacer(modifier = Modifier.height(28.dp))
      CircularProgressIndicator(
        modifier = Modifier.size(22.dp),
        strokeWidth = 2.2.dp,
        color = colors.systemBlue,
      )
    }
  }
}
