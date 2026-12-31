package com.hesab.app.ui.home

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.AutoTrackPrefs
import com.hesab.app.ui.CategoryBreakdown
import com.hesab.app.ui.HesabUiState
import com.hesab.app.ui.components.AppleGroupedCard
import com.hesab.app.ui.components.AppleHairlineDivider
import com.hesab.app.ui.components.AppleSectionHeader
import com.hesab.app.ui.components.categoryIconFor
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.update.AppUpdater
import com.hesab.app.update.ReleaseInfo
import com.hesab.app.update.UpdateCheckResult
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.formatAmount
import com.hesab.app.util.formatTime
import com.hesab.app.util.toPersianDigits
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
  uiState: HesabUiState,
  uncertainMessageCount: Int,
  onReviewMessages: () -> Unit,
  onOpenTransaction: (TransactionWithCategory) -> Unit,
  onPreviousMonth: () -> Unit,
  onNextMonth: () -> Unit,
  onToggleCurrency: () -> Unit,
  onOpenCategories: () -> Unit,
  onOpenAnalytics: () -> Unit,
  onOpenLoans: () -> Unit,
  onSaveTransaction: (Long, String, TransactionType, Long, String, Long, Long, String?, String?, Boolean?) -> Boolean,
  onDeleteTransaction: (TransactionEntity) -> Unit,
  onShowMessage: (String) -> Unit,
  onSnackbarShown: () -> Unit,
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  var showAddSheet by remember { mutableStateOf(false) }
  var showAutoTrackSheet by remember { mutableStateOf(false) }
  var showUpdateSheet by remember { mutableStateOf(false) }
  var availableUpdate by remember { mutableStateOf<ReleaseInfo?>(null) }
  var isAutoTrackActive by remember {
    mutableStateOf(AutoTrackPrefs.isAnyAutoTrackActive(context))
  }
  val colors = AppleTheme.colors

  LaunchedEffect(Unit) {
    val currentVersion = AppUpdater.getInstalledVersionName(context)
    val result = AppUpdater.checkForUpdate(currentVersion)
    if (result is UpdateCheckResult.UpdateAvailable) {
      availableUpdate = result.release
    }
  }

  LaunchedEffect(uiState.snackbarMessage) {
    val msg = uiState.snackbarMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      onSnackbarShown()
    }
  }

  Scaffold(
    containerColor = colors.groupedBackground,
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        item {
          AppleHomeHeader(
            currencyLabel = uiState.currencyUnit.label,
            isAutoTrackActive = isAutoTrackActive,
            onToggleCurrency = onToggleCurrency,
            onOpenAutoTrack = { showAutoTrackSheet = true },
            onOpenAnalytics = onOpenAnalytics,
            onOpenLoans = onOpenLoans,
            onOpenCategories = onOpenCategories,
          )
        }

        val pendingUpdate = availableUpdate
        if (pendingUpdate != null) {
          item {
            AppleGroupedCard(cornerRadius = 14.dp) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable { showUpdateSheet = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    Modifier.size(34.dp)
                      .clip(RoundedCornerShape(9.dp))
                      .background(colors.systemBlue.copy(alpha = 0.14f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = colors.systemBlue,
                    modifier = Modifier.size(18.dp),
                  )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "نسخه جدید ${pendingUpdate.versionTag} آماده است",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.label,
                  )
                  Text(
                    text = "برای دانلود و نصب لمس کنید",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryLabel,
                  )
                }
                Text(
                  text = "بروزرسانی",
                  style = MaterialTheme.typography.labelMedium,
                  color = colors.systemBlue,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
          }
        }

        if (uncertainMessageCount > 0) {
          item { UncertainMessagesCard(count = uncertainMessageCount, onClick = onReviewMessages) }
        }

        item {
          AppleMonthSwitcher(
            label = uiState.selectedMonth.format(),
            onPrevious = onPreviousMonth,
            onNext = onNextMonth,
          )
        }

        item {
          AppleBalanceCard(
            balanceRial = uiState.balanceRial,
            incomeRial = uiState.totalIncomeRial,
            expenseRial = uiState.totalExpenseRial,
            unit = uiState.currencyUnit,
            onOpenAnalytics = onOpenAnalytics,
          )
        }

        if (uiState.expenseBreakdown.isNotEmpty()) {
          item {
            Column {
              AppleSectionHeader(title = "تفکیک هزینه‌ها")
              AppleExpenseBreakdownCard(
                breakdown = uiState.expenseBreakdown,
                unit = uiState.currencyUnit,
              )
            }
          }
        }

        item {
          Column {
            AppleSectionHeader(title = "تراکنش‌های این ماه")
            if (uiState.transactions.isEmpty()) {
              AppleGroupedCard {
                Column(
                  modifier =
                    Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 20.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Text(
                    text = "تراکنشی در این ماه ثبت نشده است",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = colors.label,
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "برای شروع دکمه «ثبت تراکنش» را بزنید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryLabel,
                  )
                }
              }
            } else {
              AppleGroupedCard {
                uiState.transactions.forEachIndexed { index, item ->
                  AppleTransactionRow(
                    item = item,
                    unit = uiState.currencyUnit,
                    onClick = { onOpenTransaction(item) },
                  )
                  if (index < uiState.transactions.lastIndex) {
                    AppleHairlineDivider(insetStart = 66.dp)
                  }
                }
              }
            }
          }
        }
      }

      // iOS-style floating pill primary CTA
      Surface(
        onClick = { showAddSheet = true },
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = 18.dp)
            .shadow(elevation = 10.dp, shape = CircleShape, spotColor = colors.systemBlue.copy(alpha = 0.35f)),
        shape = CircleShape,
        color = colors.systemBlue,
        contentColor = Color.White,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = "ثبت تراکنش",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }

  if (showAddSheet) {
    TransactionSheet(
      initial = null,
      categories = uiState.categories,
      currencyUnit = uiState.currencyUnit,
      onDismiss = { showAddSheet = false },
      onSave = { id, amount, type, categoryId, note, epochDay, createdAtMillis, bankName, smsHash, excludeFromTotals ->
        onSaveTransaction(
          id,
          amount,
          type,
          categoryId,
          note,
          epochDay,
          createdAtMillis,
          bankName,
          smsHash,
          excludeFromTotals,
        )
      },
      onDelete = { tx ->
        onDeleteTransaction(tx)
        showAddSheet = false
      },
    )
  }

  if (showAutoTrackSheet) {
    AutoTrackSheet(
      onDismiss = { showAutoTrackSheet = false },
      onStatusChanged = {
        isAutoTrackActive = AutoTrackPrefs.isAnyAutoTrackActive(context)
      },
      onOpenUpdate = { showUpdateSheet = true },
      onReviewMessages = onReviewMessages,
      onMessage = onShowMessage,
    )
  }

  if (showUpdateSheet) {
    UpdateSheet(
      initialRelease = availableUpdate,
      onDismiss = { showUpdateSheet = false },
      onMessage = onShowMessage,
    )
  }
}

@Composable
private fun UncertainMessagesCard(count: Int, onClick: () -> Unit) {
  val colors = AppleTheme.colors
  AppleGroupedCard(cornerRadius = 14.dp) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clickable(onClick = onClick)
          .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(colors.systemOrange.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.QuestionMark,
          contentDescription = null,
          tint = colors.systemOrange,
          modifier = Modifier.size(18.dp),
        )
      }
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${toPersianDigits(count.toString())} پیام نیاز به تأیید شما دارد",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )
        Text(
          text = "شاید تراکنش بانکی باشند و هنوز ثبت نشده‌اند",
          style = MaterialTheme.typography.bodySmall,
          color = colors.secondaryLabel,
        )
      }
      Text(
        text = "بررسی",
        style = MaterialTheme.typography.labelMedium,
        color = colors.systemBlue,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
private fun AppleHomeHeader(
  currencyLabel: String,
  isAutoTrackActive: Boolean,
  onToggleCurrency: () -> Unit,
  onOpenAutoTrack: () -> Unit,
  onOpenAnalytics: () -> Unit,
  onOpenLoans: () -> Unit,
  onOpenCategories: () -> Unit,
) {
  val colors = AppleTheme.colors
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "دخل",
      style = MaterialTheme.typography.displaySmall,
      color = colors.label,
    )
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        onClick = onToggleCurrency,
        shape = CircleShape,
        color = colors.systemBlue.copy(alpha = 0.12f),
        contentColor = colors.systemBlue,
      ) {
        Text(
          text = currencyLabel,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
      }
      Surface(
        onClick = onOpenAutoTrack,
        shape = CircleShape,
        color = colors.cardBackground,
        contentColor = if (isAutoTrackActive) colors.systemGreen else colors.systemBlue,
      ) {
        Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.Sms,
            contentDescription = "ردیابی خودکار پیامک",
            modifier = Modifier.size(19.dp),
          )
          if (isAutoTrackActive) {
            Box(
              modifier =
                Modifier.align(Alignment.TopEnd)
                  .padding(top = 6.dp, end = 6.dp)
                  .size(7.dp)
                  .clip(CircleShape)
                  .background(colors.systemGreen)
            )
          }
        }
      }
      Surface(
        onClick = onOpenLoans,
        shape = CircleShape,
        color = colors.cardBackground,
        contentColor = colors.systemBlue,
      ) {
        Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.AccountBalance,
            contentDescription = "وام و اقساط",
            modifier = Modifier.size(19.dp),
          )
        }
      }
      Surface(
        onClick = onOpenAnalytics,
        shape = CircleShape,
        color = colors.cardBackground,
        contentColor = colors.systemBlue,
      ) {
        Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.Insights,
            contentDescription = "داشبورد و تحلیل",
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Surface(
        onClick = onOpenCategories,
        shape = CircleShape,
        color = colors.cardBackground,
        contentColor = colors.systemBlue,
      ) {
        Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.GridView,
            contentDescription = "دسته‌بندی‌ها",
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun AppleMonthSwitcher(
  label: String,
  onPrevious: () -> Unit,
  onNext: () -> Unit,
) {
  val colors = AppleTheme.colors
  AppleGroupedCard(cornerRadius = 12.dp) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      IconButton(onClick = onPrevious) {
        Icon(
          imageVector = Icons.Rounded.ChevronRight,
          contentDescription = "ماه قبل",
          tint = colors.systemBlue,
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = colors.label,
      )
      IconButton(onClick = onNext) {
        Icon(
          imageVector = Icons.Rounded.ChevronLeft,
          contentDescription = "ماه بعد",
          tint = colors.systemBlue,
        )
      }
    }
  }
}

@Composable
private fun AppleBalanceCard(
  balanceRial: Long,
  incomeRial: Long,
  expenseRial: Long,
  unit: CurrencyUnit,
  onOpenAnalytics: () -> Unit,
) {
  val colors = AppleTheme.colors
  AppleGroupedCard(cornerRadius = 20.dp) {
    Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
      Text(
        text = "تراز ماهانه",
        style = MaterialTheme.typography.labelMedium,
        color = colors.secondaryLabel,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = formatAmount(balanceRial, unit, includeUnit = true, showSign = balanceRial > 0L),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = colors.label,
      )
      Spacer(modifier = Modifier.height(18.dp))
      AppleHairlineDivider()
      Spacer(modifier = Modifier.height(16.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        AppleMetricItem(
          modifier = Modifier.weight(1f),
          label = "درآمد",
          value = formatAmount(incomeRial, unit, includeUnit = true),
          accent = colors.systemGreen,
          isIncome = true,
        )
        AppleMetricItem(
          modifier = Modifier.weight(1f),
          label = "هزینه",
          value = formatAmount(expenseRial, unit, includeUnit = true),
          accent = colors.systemRed,
          isIncome = false,
        )
      }
      Spacer(modifier = Modifier.height(14.dp))
      AppleHairlineDivider()
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenAnalytics)
            .padding(top = 12.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Insights,
            contentDescription = null,
            tint = colors.systemBlue,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "داشبورد، تحلیل و پیش‌بینی ماه بعد",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.systemBlue,
          )
        }
        Icon(
          imageVector = Icons.Rounded.ChevronLeft,
          contentDescription = null,
          tint = colors.systemBlue,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun AppleMetricItem(
  modifier: Modifier = Modifier,
  label: String,
  value: String,
  accent: Color,
  isIncome: Boolean,
) {
  val colors = AppleTheme.colors
  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(12.dp))
        .background(accent.copy(alpha = 0.09f))
        .padding(horizontal = 10.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier.size(26.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = if (isIncome) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(15.dp),
      )
    }
    Spacer(modifier = Modifier.width(8.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = accent,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = colors.label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun AppleExpenseBreakdownCard(
  breakdown: List<CategoryBreakdown>,
  unit: CurrencyUnit,
) {
  val colors = AppleTheme.colors
  AppleGroupedCard {
    val visible = breakdown.take(5)
    visible.forEachIndexed { index, entry ->
      val percent = (entry.share * 100f).roundToInt()
      val barColor = Color(entry.category.colorHex)
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier =
                Modifier.size(28.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(barColor.copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = categoryIconFor(entry.category.iconKey),
                contentDescription = null,
                tint = barColor,
                modifier = Modifier.size(16.dp),
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = entry.category.name,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
              color = colors.label,
            )
          }
          Text(
            text =
              "${formatAmount(entry.totalRial, unit, includeUnit = true)}  (${toPersianDigits(percent.toString())}٪)",
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondaryLabel,
          )
        }
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(6.dp)
              .clip(CircleShape)
              .background(colors.secondaryFill)
        ) {
          Box(
            modifier =
              Modifier.fillMaxWidth(entry.share.coerceIn(0.03f, 1f))
                .height(6.dp)
                .clip(CircleShape)
                .background(barColor)
          )
        }
      }
      if (index < visible.lastIndex) {
        AppleHairlineDivider(insetStart = 54.dp)
      }
    }
  }
}

@Composable
private fun AppleTransactionRow(
  item: TransactionWithCategory,
  unit: CurrencyUnit,
  onClick: () -> Unit,
) {
  val colors = AppleTheme.colors
  val isIncome = item.transaction.type == TransactionType.INCOME
  val isExcluded = item.isExcludedFromTotals
  val amountColor =
    when {
      isExcluded -> colors.secondaryLabel
      isIncome -> colors.systemGreen
      else -> colors.label
    }
  val signedAmount =
    if (isIncome) item.transaction.amountRial else -item.transaction.amountRial
  val jalaliDate = JalaliCalendar.fromGregorian(LocalDate.ofEpochDay(item.transaction.epochDay))
  val categoryColor = Color(item.category.colorHex)

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(38.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(categoryColor.copy(alpha = 0.14f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = categoryIconFor(item.category.iconKey),
        contentDescription = null,
        tint = categoryColor,
        modifier = Modifier.size(20.dp),
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = item.category.name,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        color = colors.label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      val timeText = formatTime(item.transaction.createdAtMillis)
      val dateAndTime = "${jalaliDate.formatShort()} • $timeText"
      val bankPrefix = item.transaction.bankName?.takeIf { it.isNotBlank() }
      val noteText = item.transaction.note.trim()
      val detailPart =
        when {
          bankPrefix != null && noteText.isNotEmpty() && noteText.startsWith(bankPrefix) -> noteText
          bankPrefix != null && noteText.isNotEmpty() -> "$bankPrefix • $noteText"
          bankPrefix != null -> bankPrefix
          noteText.isNotEmpty() -> noteText
          else -> null
        }
      val baseSubtitle = if (detailPart != null) "$detailPart • $dateAndTime" else dateAndTime
      val subtitle = if (isExcluded) "بدون محاسبه در جمع • $baseSubtitle" else baseSubtitle
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = colors.secondaryLabel,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = formatAmount(signedAmount, unit, includeUnit = true, showSign = true),
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
      color = amountColor,
    )
    Spacer(modifier = Modifier.width(4.dp))
    Icon(
      imageVector = Icons.Rounded.ChevronLeft,
      contentDescription = null,
      tint = colors.tertiaryLabel,
      modifier = Modifier.size(18.dp),
    )
  }
}
