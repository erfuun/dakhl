package com.hesab.app.ui.loans

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.LoanEntity
import com.hesab.app.data.local.LoanInstallmentEntity
import com.hesab.app.data.local.LoanWithInstallments
import com.hesab.app.ui.components.AppleGroupedCard
import com.hesab.app.ui.components.AppleHairlineDivider
import com.hesab.app.ui.components.AppleSectionHeader
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.formatAmount
import com.hesab.app.util.toPersianDigits
import java.time.LocalDate

@Composable
fun LoansScreen(
  loans: List<LoanWithInstallments>,
  categories: List<CategoryEntity>,
  currencyUnit: CurrencyUnit,
  snackbarMessage: String?,
  onBack: () -> Unit,
  onSaveLoan: (Long, String, String, Long, Long, Long, String?, String) -> Boolean,
  onDeleteLoan: (LoanEntity) -> Unit,
  onToggleInstallmentPaid: (LoanInstallmentEntity) -> Unit,
  onSnackbarShown: () -> Unit,
) {
  val colors = AppleTheme.colors
  val snackbarHostState = remember { SnackbarHostState() }
  var showLoanSheet by remember { mutableStateOf(false) }
  var editingLoan by remember { mutableStateOf<LoanWithInstallments?>(null) }
  var expandedLoanId by remember { mutableStateOf<Long?>(null) }
  val todayEpochDay = remember { LocalDate.now().toEpochDay() }

  LaunchedEffect(snackbarMessage) {
    if (snackbarMessage != null) {
      snackbarHostState.showSnackbar(snackbarMessage)
      onSnackbarShown()
    }
  }

  val totalRemainingRial = loans.sumOf { it.remainingRial }
  val totalPaidCount = loans.sumOf { it.paidCount }
  val totalInstallmentsCount = loans.sumOf { it.totalCount }

  Scaffold(
    containerColor = colors.groupedBackground,
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { innerPadding ->
    LazyColumn(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .statusBarsPadding()
          .navigationBarsPadding(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "بازگشت",
                tint = colors.systemBlue,
              )
            }
            Text(
              text = "وام و اقساط",
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
              color = colors.label,
            )
          }
          Surface(
            onClick = {
              editingLoan = null
              showLoanSheet = true
            },
            shape = CircleShape,
            color = colors.systemBlue,
            contentColor = Color.White,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "وام جدید",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }

      if (loans.isNotEmpty()) {
        item {
          AppleGroupedCard {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = "مجموع بدهی باقی‌مانده",
                style = MaterialTheme.typography.labelMedium,
                color = colors.secondaryLabel,
              )
              Text(
                text = formatAmount(totalRemainingRial, currencyUnit),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = colors.label,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text =
                    "${toPersianDigits(totalPaidCount.toString())} از ${toPersianDigits(totalInstallmentsCount.toString())} قسط پرداخت شده",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.secondaryLabel,
                )
                Text(
                  text = "${toPersianDigits(loans.size.toString())} وام فعال",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.systemBlue,
                  fontWeight = FontWeight.Medium,
                )
              }
            }
          }
        }
      }

      if (loans.isEmpty()) {
        item {
          AppleGroupedCard {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(52.dp)
                    .clip(CircleShape)
                    .background(colors.systemBlue.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.AccountBalance,
                  contentDescription = null,
                  tint = colors.systemBlue,
                  modifier = Modifier.size(26.dp),
                )
              }
              Text(
                text = "هنوز وامی ثبت نشده است",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.label,
              )
              Text(
                text =
                  "وام‌های ماهانه خود را با تاریخ شروع و پایان ثبت کنید تا اقساط به‌صورت خودکار با تراکنش‌ها تطبیق داده شوند و از ثبت تکراری جلوگیری شود.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.secondaryLabel,
              )
            }
          }
        }
      } else {
        item { AppleSectionHeader(title = "فهرست وام‌ها") }
        items(loans, key = { it.loan.id }) { item ->
          val isExpanded = expandedLoanId == item.loan.id
          LoanCard(
            item = item,
            currencyUnit = currencyUnit,
            todayEpochDay = todayEpochDay,
            isExpanded = isExpanded,
            onToggleExpand = {
              expandedLoanId = if (isExpanded) null else item.loan.id
            },
            onEdit = {
              editingLoan = item
              showLoanSheet = true
            },
            onToggleInstallmentPaid = onToggleInstallmentPaid,
          )
        }
      }
    }
  }

  if (showLoanSheet) {
    LoanSheet(
      initial = editingLoan,
      categories = categories,
      currencyUnit = currencyUnit,
      onDismiss = { showLoanSheet = false },
      onSave = { id, title, amount, startEpoch, endEpoch, categoryId, bankName, note ->
        val ok = onSaveLoan(id, title, amount, startEpoch, endEpoch, categoryId, bankName, note)
        if (ok) showLoanSheet = false
        ok
      },
      onDelete = { loan ->
        onDeleteLoan(loan)
        showLoanSheet = false
      },
    )
  }
}

@Composable
private fun LoanCard(
  item: LoanWithInstallments,
  currencyUnit: CurrencyUnit,
  todayEpochDay: Long,
  isExpanded: Boolean,
  onToggleExpand: () -> Unit,
  onEdit: () -> Unit,
  onToggleInstallmentPaid: (LoanInstallmentEntity) -> Unit,
) {
  val colors = AppleTheme.colors
  val loan = item.loan
  val installments = item.sortedInstallments
  val progress =
    if (item.totalCount > 0) item.paidCount.toFloat() / item.totalCount.toFloat() else 0f
  val startLabel =
    JalaliCalendar.fromGregorian(LocalDate.ofEpochDay(loan.startEpochDay)).formatFull()
  val endLabel = JalaliCalendar.fromGregorian(LocalDate.ofEpochDay(loan.endEpochDay)).formatFull()

  AppleGroupedCard {
    Column(modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .clickable(onClick = onToggleExpand)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = loan.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (!loan.bankName.isNullOrBlank()) {
                Box(
                  modifier =
                    Modifier.clip(RoundedCornerShape(6.dp))
                      .background(colors.secondaryFill)
                      .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                  Text(
                    text = loan.bankName,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondaryLabel,
                  )
                }
              }
            }
            Text(
              text = "قسط ماهانه: ${formatAmount(loan.monthlyAmountRial, currencyUnit)}",
              style = MaterialTheme.typography.bodyMedium,
              color = colors.systemBlue,
              fontWeight = FontWeight.Medium,
            )
            Text(
              text = "$startLabel تا $endLabel",
              style = MaterialTheme.typography.labelSmall,
              color = colors.secondaryLabel,
            )
          }
          IconButton(onClick = onEdit) {
            Icon(
              imageVector = Icons.Rounded.Edit,
              contentDescription = "ویرایش وام",
              tint = colors.secondaryLabel,
              modifier = Modifier.size(19.dp),
            )
          }
          Icon(
            imageVector =
              if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = if (isExpanded) "بستن اقساط" else "نمایش اقساط",
            tint = colors.tertiaryLabel,
            modifier = Modifier.size(22.dp),
          )
        }

        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
          color = colors.systemGreen,
          trackColor = colors.secondaryFill,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text =
              "${toPersianDigits(item.paidCount.toString())} از ${toPersianDigits(item.totalCount.toString())} قسط پرداخت شده",
            style = MaterialTheme.typography.labelSmall,
            color = colors.secondaryLabel,
          )
          Text(
            text = "مانده: ${formatAmount(item.remainingRial, currencyUnit)}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = if (item.remainingRial == 0L) colors.systemGreen else colors.label,
          )
        }
      }

      if (isExpanded && installments.isNotEmpty()) {
        AppleHairlineDivider(insetStart = 16.dp)
        installments.forEachIndexed { index, inst ->
          InstallmentRow(
            installment = inst,
            currencyUnit = currencyUnit,
            todayEpochDay = todayEpochDay,
            onTogglePaid = { onToggleInstallmentPaid(inst) },
          )
          if (index < installments.lastIndex) {
            AppleHairlineDivider(insetStart = 48.dp)
          }
        }
      }
    }
  }
}

@Composable
private fun InstallmentRow(
  installment: LoanInstallmentEntity,
  currencyUnit: CurrencyUnit,
  todayEpochDay: Long,
  onTogglePaid: () -> Unit,
) {
  val colors = AppleTheme.colors
  val dueDate = JalaliCalendar.fromGregorian(LocalDate.ofEpochDay(installment.dueEpochDay))
  val isOverdue = !installment.isPaid && installment.dueEpochDay < todayEpochDay
  val statusText =
    when {
      installment.isPaid && installment.linkedTransactionId != null -> "پرداخت شده • متصل به تراکنش"
      installment.isPaid -> "پرداخت شده"
      isOverdue -> "سررسید گذشته"
      else -> "در انتظار پرداخت"
    }
  val statusColor =
    when {
      installment.isPaid -> colors.systemGreen
      isOverdue -> colors.systemRed
      else -> colors.secondaryLabel
    }

  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector =
        if (installment.isPaid) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
      contentDescription = null,
      tint = statusColor,
      modifier = Modifier.size(20.dp),
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text =
          "قسط ${toPersianDigits(installment.installmentNumber.toString())} • ${dueDate.formatFull()}",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = colors.label,
      )
      Text(
        text = "$statusText • ${formatAmount(installment.amountRial, currencyUnit)}",
        style = MaterialTheme.typography.labelSmall,
        color = statusColor,
      )
    }
    Spacer(modifier = Modifier.width(8.dp))
    Box(
      modifier =
        Modifier.clip(RoundedCornerShape(8.dp))
          .background(
            if (installment.isPaid) colors.secondaryFill
            else colors.systemGreen.copy(alpha = 0.14f)
          )
          .clickable(onClick = onTogglePaid)
          .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
      Text(
        text = if (installment.isPaid) "لغو پرداخت" else "پرداخت شد",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = if (installment.isPaid) colors.secondaryLabel else colors.systemGreen,
      )
    }
  }
}
