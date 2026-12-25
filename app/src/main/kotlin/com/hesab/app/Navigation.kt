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
import androidx.compose.runtime.getValue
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
import com.hesab.app.ui.HesabViewModel
import com.hesab.app.ui.analytics.AnalyticsScreen
import com.hesab.app.ui.categories.CategoriesScreen
import com.hesab.app.ui.home.HomeScreen
import com.hesab.app.ui.loans.LoansScreen
import com.hesab.app.ui.theme.AppleTheme

@Composable
fun MainNavigation() {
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
  val backStack = rememberNavBackStack(HomeRoute)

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
