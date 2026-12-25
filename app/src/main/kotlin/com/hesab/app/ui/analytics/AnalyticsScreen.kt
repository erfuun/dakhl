package com.hesab.app.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hesab.app.analytics.CategoryForecast
import com.hesab.app.analytics.DailyExpensePoint
import com.hesab.app.analytics.ForecastConfidence
import com.hesab.app.analytics.ForecastTrend
import com.hesab.app.analytics.MonthTrendPoint
import com.hesab.app.analytics.MonthlyAnalytics
import com.hesab.app.analytics.NextMonthForecast
import com.hesab.app.analytics.ReportPdfExporter
import com.hesab.app.analytics.ReportPeriodType
import com.hesab.app.ui.CategoryBreakdown
import com.hesab.app.ui.components.AppleGroupedCard
import com.hesab.app.ui.components.AppleHairlineDivider
import com.hesab.app.ui.components.AppleSectionHeader
import com.hesab.app.ui.components.AppleSegmentedControl
import com.hesab.app.ui.components.categoryIconFor
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.formatAmount
import com.hesab.app.util.toPersianDigits
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private enum class AnalyticsTab(val label: String) {
  CURRENT_MONTH("تحلیل دوره"),
  NEXT_MONTH_FORECAST("پیش‌بینی ماه بعد"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnalyticsScreen(
  analytics: MonthlyAnalytics,
  currencyUnit: CurrencyUnit,
  onBack: () -> Unit,
  onPreviousPeriod: () -> Unit,
  onNextPeriod: () -> Unit,
  onSelectPeriodType: (ReportPeriodType) -> Unit,
  onSelectMonthStartDay: (Int) -> Unit,
  onToggleCurrency: () -> Unit,
) {
  val colors = AppleTheme.colors
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  var selectedTab by remember { mutableStateOf(AnalyticsTab.CURRENT_MONTH) }
  var showStartDayDialog by remember { mutableStateOf(false) }
  var isExportingPdf by remember { mutableStateOf(false) }

  val effectiveTab =
    if (analytics.periodType == ReportPeriodType.WEEKLY) AnalyticsTab.CURRENT_MONTH else selectedTab

  Scaffold(
    containerColor = colors.groupedBackground,
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .statusBarsPadding()
          .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // iOS Navigation Bar
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier =
            Modifier.clip(RoundedCornerShape(8.dp))
              .clickable(onClick = onBack)
              .padding(horizontal = 4.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "بازگشت",
            tint = colors.systemBlue,
          )
          Text(
            text = "دخل",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.systemBlue,
          )
        }
        Text(
          text = "داشبورد و گزارش",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            onClick = {
              if (!isExportingPdf) {
                isExportingPdf = true
                scope.launch {
                  try {
                    val file = ReportPdfExporter.exportReport(context, analytics, currencyUnit)
                    ReportPdfExporter.sharePdf(context, file)
                  } catch (_: Exception) {
                    snackbarHostState.showSnackbar("خطا در ساخت فایل PDF گزارش.")
                  } finally {
                    isExportingPdf = false
                  }
                }
              }
            },
            shape = CircleShape,
            color = colors.systemRed.copy(alpha = 0.12f),
            contentColor = colors.systemRed,
          ) {
            Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
              if (isExportingPdf) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                  color = colors.systemRed,
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.PictureAsPdf,
                  contentDescription = "خروجی PDF",
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
          Surface(
            onClick = onToggleCurrency,
            shape = CircleShape,
            color = colors.systemBlue.copy(alpha = 0.12f),
            contentColor = colors.systemBlue,
          ) {
            Text(
              text = currencyUnit.label,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            )
          }
        }
      }

      // Monthly / Weekly Report Switcher
      AppleSegmentedControl(
        options = listOf(ReportPeriodType.MONTHLY, ReportPeriodType.WEEKLY),
        selected = analytics.periodType,
        labelFor = { "گزارش ${it.persianLabel}" },
        onSelect = onSelectPeriodType,
      )

      // Period Navigator + Monthly Start Day Setting
      AppleGroupedCard(cornerRadius = 12.dp) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            IconButton(onClick = onPreviousPeriod) {
              Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "دوره قبل",
                tint = colors.systemBlue,
              )
            }
            Text(
              text = analytics.periodLabel,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = colors.label,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onNextPeriod) {
              Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = "دوره بعد",
                tint = colors.systemBlue,
              )
            }
          }
          if (analytics.periodType == ReportPeriodType.MONTHLY) {
            AppleHairlineDivider(insetStart = 14.dp)
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable { showStartDayDialog = true }
                  .padding(horizontal = 14.dp, vertical = 9.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.CalendarMonth,
                  contentDescription = null,
                  tint = colors.systemBlue,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "روز شروع گزارش ماهانه",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.secondaryLabel,
                )
              }
              Text(
                text = "روز ${toPersianDigits(analytics.monthStartDay.toString())} ماه",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.systemBlue,
              )
            }
          }
        }
      }

      if (analytics.periodType == ReportPeriodType.MONTHLY) {
        AppleSegmentedControl(
          options = listOf(AnalyticsTab.CURRENT_MONTH, AnalyticsTab.NEXT_MONTH_FORECAST),
          selected = selectedTab,
          labelFor = { it.label },
          onSelect = { selectedTab = it },
        )
      }

      LazyColumn(
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        when (effectiveTab) {
          AnalyticsTab.CURRENT_MONTH -> {
            item { CurrentMonthSummaryCard(analytics = analytics, unit = currencyUnit) }
            if (analytics.expenseBreakdown.isNotEmpty()) {
              item {
                CategoryDistributionCard(
                  breakdown = analytics.expenseBreakdown,
                  totalExpenseRial = analytics.expenseRial,
                  unit = currencyUnit,
                )
              }
            }
            if (analytics.expenseRial > 0L) {
              item {
                DailySpendingChartCard(
                  dailyExpenses = analytics.dailyExpenses,
                  dailyAverageRial = analytics.dailyAverageExpenseRial,
                  periodType = analytics.periodType,
                  unit = currencyUnit,
                )
              }
            }
            if (analytics.insights.isNotEmpty()) {
              item { InsightsCard(insights = analytics.insights) }
            }
          }

          AnalyticsTab.NEXT_MONTH_FORECAST -> {
            item {
              NextMonthForecastHeroCard(
                forecast = analytics.nextMonthForecast,
                unit = currencyUnit,
              )
            }
            if (analytics.nextMonthForecast.hasEnoughData) {
              item {
                MonthlyTrendChartCard(
                  trend = analytics.monthlyTrend,
                  forecast = analytics.nextMonthForecast,
                  unit = currencyUnit,
                )
              }
              if (analytics.nextMonthForecast.categoryForecasts.isNotEmpty()) {
                item {
                  CategoryForecastCard(
                    forecasts = analytics.nextMonthForecast.categoryForecasts,
                    unit = currencyUnit,
                  )
                }
              }
              item { ForecastMethodologyCard(forecast = analytics.nextMonthForecast) }
            }
          }
        }
      }
    }
  }

  if (showStartDayDialog) {
    AlertDialog(
      onDismissRequest = { showStartDayDialog = false },
      containerColor = colors.elevatedBackground,
      shape = RoundedCornerShape(18.dp),
      title = {
        Text(
          text = "روز شروع گزارش ماهانه",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "برای مثال اگر حقوق شما ۲۵ هر ماه واریز می‌شود، روز ۲۵ را انتخاب کنید.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondaryLabel,
          )
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            for (day in 1..29) {
              val selected = day == analytics.monthStartDay
              Box(
                modifier =
                  Modifier.size(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) colors.systemBlue else colors.secondaryFill)
                    .clickable {
                      onSelectMonthStartDay(day)
                      showStartDayDialog = false
                    },
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = toPersianDigits(day.toString()),
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  color = if (selected) Color.White else colors.label,
                )
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showStartDayDialog = false }) {
          Text("بستن", color = colors.systemBlue)
        }
      },
    )
  }
}

@Composable
private fun CurrentMonthSummaryCard(
  analytics: MonthlyAnalytics,
  unit: CurrencyUnit,
) {
  val colors = AppleTheme.colors
  val isWeekly = analytics.periodType == ReportPeriodType.WEEKLY
  val prevComparisonSuffix = if (isWeekly) "نسبت به هفته قبل" else "نسبت به ماه قبل"
  AppleGroupedCard(cornerRadius = 18.dp) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = if (isWeekly) "تراز هفتگی" else "تراز ماهانه",
            style = MaterialTheme.typography.labelMedium,
            color = colors.secondaryLabel,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text =
              formatAmount(
                analytics.balanceRial,
                unit,
                includeUnit = true,
                showSign = analytics.balanceRial > 0L,
              ),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = colors.label,
          )
        }
        val savingsRate = analytics.savingsRatePercent
        if (savingsRate != null) {
          val positive = savingsRate >= 0
          val badgeColor = if (positive) colors.systemGreen else colors.systemRed
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(10.dp))
                .background(badgeColor.copy(alpha = 0.14f))
                .padding(horizontal = 10.dp, vertical = 6.dp)
          ) {
            Text(
              text =
                if (positive) {
                  "پس‌انداز ${toPersianDigits(savingsRate.toString())}٪"
                } else {
                  "کسری ${toPersianDigits(abs(savingsRate).toString())}٪"
                },
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = badgeColor,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SummaryDeltaTile(
          modifier = Modifier.weight(1f),
          title = "درآمد",
          amount = formatAmount(analytics.incomeRial, unit, includeUnit = true),
          changePercent = analytics.incomeChangePercent,
          comparisonSuffix = prevComparisonSuffix,
          accent = colors.systemGreen,
          isIncome = true,
        )
        SummaryDeltaTile(
          modifier = Modifier.weight(1f),
          title = "هزینه",
          amount = formatAmount(analytics.expenseRial, unit, includeUnit = true),
          changePercent = analytics.expenseChangePercent,
          comparisonSuffix = prevComparisonSuffix,
          accent = colors.systemRed,
          isIncome = false,
        )
      }

      AppleHairlineDivider()

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        MiniStatCell(
          modifier = Modifier.weight(1f),
          label = "میانگین هزینه روزانه",
          value = formatAmount(analytics.dailyAverageExpenseRial, unit, includeUnit = true),
        )
        MiniStatCell(
          modifier = Modifier.weight(1f),
          label = if (analytics.isCurrentMonth) "برآورد هزینه پایان ماه" else "تعداد تراکنش‌ها",
          value =
            if (analytics.isCurrentMonth) {
              formatAmount(analytics.projectedMonthEndExpenseRial, unit, includeUnit = true)
            } else {
              "${toPersianDigits((analytics.expenseCount + analytics.incomeCount).toString())} مورد"
            },
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        MiniStatCell(
          modifier = Modifier.weight(1f),
          label = "بیشترین هزینه",
          value =
            analytics.largestExpense?.let {
              "${formatAmount(it.transaction.amountRial, unit, includeUnit = true)} (${it.category.name})"
            } ?: "—",
        )
        MiniStatCell(
          modifier = Modifier.weight(1f),
          label = if (analytics.isCurrentMonth) "روزهای سپری‌شده" else "تعداد هزینه‌ها",
          value =
            if (analytics.isCurrentMonth) {
              "${toPersianDigits(analytics.elapsedDays.toString())} از ${toPersianDigits(analytics.totalDaysInMonth.toString())} روز"
            } else {
              "${toPersianDigits(analytics.expenseCount.toString())} هزینه"
            },
        )
      }
    }
  }
}

@Composable
private fun SummaryDeltaTile(
  modifier: Modifier = Modifier,
  title: String,
  amount: String,
  changePercent: Int?,
  comparisonSuffix: String = "نسبت به ماه قبل",
  accent: Color,
  isIncome: Boolean,
) {
  val colors = AppleTheme.colors
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(12.dp))
        .background(accent.copy(alpha = 0.09f))
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = if (isIncome) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(14.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = accent,
        fontWeight = FontWeight.SemiBold,
      )
    }
    Text(
      text = amount,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Bold,
      color = colors.label,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (changePercent != null) {
      val sign = if (changePercent > 0) "+" else if (changePercent < 0) "−" else ""
      Text(
        text = "$sign${toPersianDigits(abs(changePercent).toString())}٪ $comparisonSuffix",
        style = MaterialTheme.typography.labelSmall,
        color = colors.secondaryLabel,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun MiniStatCell(
  modifier: Modifier = Modifier,
  label: String,
  value: String,
) {
  val colors = AppleTheme.colors
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = colors.secondaryLabel,
    )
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

@Composable
private fun CategoryDistributionCard(
  breakdown: List<CategoryBreakdown>,
  totalExpenseRial: Long,
  unit: CurrencyUnit,
) {
  val colors = AppleTheme.colors
  Column {
    AppleSectionHeader(title = "سهم دسته‌بندی‌های هزینه")
    AppleGroupedCard {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Donut Chart
        Box(
          modifier = Modifier.fillMaxWidth().height(176.dp),
          contentAlignment = Alignment.Center,
        ) {
          Canvas(modifier = Modifier.size(160.dp)) {
            val strokeWidth = 24.dp.toPx()
            val diameter = size.minDimension - strokeWidth
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
            val arcSize = Size(diameter, diameter)
            var startAngle = -90f
            val gap = if (breakdown.size > 1) 2.5f else 0f

            for (entry in breakdown) {
              val sweep = (entry.share * 360f - gap).coerceAtLeast(2f)
              drawArc(
                color = Color(entry.category.colorHex),
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
              )
              startAngle += entry.share * 360f
            }
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = "کل هزینه",
              style = MaterialTheme.typography.labelSmall,
              color = colors.secondaryLabel,
            )
            Text(
              text = formatAmount(totalExpenseRial, unit, includeUnit = false),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = colors.label,
            )
            Text(
              text = unit.label,
              style = MaterialTheme.typography.labelSmall,
              color = colors.secondaryLabel,
            )
          }
        }

        AppleHairlineDivider()

        breakdown.forEachIndexed { index, entry ->
          val percent = (entry.share * 100f).roundToInt()
          val barColor = Color(entry.category.colorHex)
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                  "${formatAmount(entry.totalRial, unit, includeUnit = true)} (${toPersianDigits(percent.toString())}٪)",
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
          if (index < breakdown.lastIndex) {
            AppleHairlineDivider(insetStart = 38.dp)
          }
        }
      }
    }
  }
}

@Composable
private fun DailySpendingChartCard(
  dailyExpenses: List<DailyExpensePoint>,
  dailyAverageRial: Long,
  periodType: ReportPeriodType,
  unit: CurrencyUnit,
) {
  val colors = AppleTheme.colors
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val peakPoint = remember(dailyExpenses) { dailyExpenses.maxByOrNull { it.amountRial } }
  val maxAmount = (peakPoint?.amountRial ?: 0L).coerceAtLeast(1L)
  var selectedIndex by remember(dailyExpenses) { mutableStateOf<Int?>(null) }
  val inspected = selectedIndex?.let { dailyExpenses.getOrNull(it) } ?: peakPoint

  Column {
    AppleSectionHeader(title = "روند هزینه روزانه")
    AppleGroupedCard {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Inspection & Scale Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (inspected != null && inspected.amountRial > 0L) {
            val tag = if (selectedIndex != null) inspected.label.ifEmpty { "روز ${toPersianDigits(inspected.dayOfMonth.toString())}" } else "اوج (${inspected.label.ifEmpty { "روز ${toPersianDigits(inspected.dayOfMonth.toString())}" }})"
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(8.dp))
                  .background(colors.systemBlue.copy(alpha = 0.12f))
                  .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
              Text(
                text = "$tag: ${formatAmount(inspected.amountRial, unit, includeUnit = true)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.systemBlue,
              )
            }
          } else {
            Text(
              text = "برای مشاهده جزئیات، روی هر ستون لمس کنید",
              style = MaterialTheme.typography.labelSmall,
              color = colors.tertiaryLabel,
            )
          }
          Text(
            text = "سقف: ${formatAmount(maxAmount, unit, includeUnit = true)}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.tertiaryLabel,
          )
        }

        Canvas(
          modifier =
            Modifier.fillMaxWidth().height(145.dp).pointerInput(dailyExpenses, isRtl) {
              detectTapGestures { offset ->
                val count = dailyExpenses.size
                if (count > 0 && size.width > 0) {
                  val slotWidth = size.width.toFloat() / count.toFloat()
                  val rawIdx = (offset.x / slotWidth).toInt().coerceIn(0, count - 1)
                  val idx = if (isRtl) (count - 1 - rawIdx) else rawIdx
                  selectedIndex = if (selectedIndex == idx) null else idx
                }
              }
            }
        ) {
          val count = dailyExpenses.size.coerceAtLeast(1)
          val slotWidth = size.width / count.toFloat()
          val barWidth =
            if (periodType == ReportPeriodType.WEEKLY) {
              (slotWidth * 0.42f).coerceIn(10.dp.toPx(), 24.dp.toPx())
            } else {
              (slotWidth * 0.58f).coerceIn(3.dp.toPx(), 10.dp.toPx())
            }
          val chartHeight = size.height

          // Horizontal reference gridlines at 100% and 50%
          val gridDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
          drawLine(
            color = colors.separator.copy(alpha = 0.4f),
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = 0.8.dp.toPx(),
            pathEffect = gridDash,
          )
          drawLine(
            color = colors.separator.copy(alpha = 0.4f),
            start = Offset(0f, chartHeight / 2f),
            end = Offset(size.width, chartHeight / 2f),
            strokeWidth = 0.8.dp.toPx(),
            pathEffect = gridDash,
          )

          if (dailyAverageRial > 0L) {
            val avgRatio =
              (dailyAverageRial.toDouble() / maxAmount.toDouble()).toFloat().coerceIn(0f, 1f)
            val avgY = chartHeight * (1f - avgRatio)
            drawLine(
              color = colors.systemOrange.copy(alpha = 0.75f),
              start = Offset(0f, avgY),
              end = Offset(size.width, avgY),
              strokeWidth = 1.2.dp.toPx(),
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
          }

          dailyExpenses.forEachIndexed { index, point ->
            val ratio = (point.amountRial.toDouble() / maxAmount.toDouble()).toFloat().coerceIn(0f, 1f)
            val barHeight =
              if (point.amountRial > 0L) (chartHeight * ratio).coerceAtLeast(4.dp.toPx())
              else 2.dp.toPx()
            val slotLeft =
              if (isRtl) size.width - (index + 1) * slotWidth else index * slotWidth
            val x = slotLeft + (slotWidth - barWidth) / 2f
            val y = chartHeight - barHeight
            val isSelected = selectedIndex == index
            val isPeak =
              peakPoint != null && point.epochDay == peakPoint.epochDay && point.amountRial > 0L
            val barColor =
              when {
                isSelected -> colors.systemIndigo
                isPeak -> colors.systemRed
                point.amountRial > 0L -> colors.systemBlue
                else -> colors.secondaryFill
              }
            drawRoundRect(
              color = barColor,
              topLeft = Offset(x, y),
              size = Size(barWidth, barHeight),
              cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
          }
        }

        if (periodType == ReportPeriodType.WEEKLY) {
          Row(modifier = Modifier.fillMaxWidth()) {
            dailyExpenses.forEachIndexed { idx, point ->
              val isSelected = selectedIndex == idx
              Text(
                text = point.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) colors.systemBlue else colors.tertiaryLabel,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f),
              )
            }
          }
        } else if (dailyExpenses.isNotEmpty()) {
          val first = dailyExpenses.first()
          val mid = dailyExpenses[dailyExpenses.size / 2]
          val last = dailyExpenses.last()
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = first.label.ifEmpty { "روز ${toPersianDigits(first.dayOfMonth.toString())}" },
              style = MaterialTheme.typography.labelSmall,
              color = colors.tertiaryLabel,
            )
            Text(
              text = mid.label.ifEmpty { "روز ${toPersianDigits(mid.dayOfMonth.toString())}" },
              style = MaterialTheme.typography.labelSmall,
              color = colors.tertiaryLabel,
            )
            Text(
              text = last.label.ifEmpty { "روز ${toPersianDigits(last.dayOfMonth.toString())}" },
              style = MaterialTheme.typography.labelSmall,
              color = colors.tertiaryLabel,
            )
          }
        }

        AppleHairlineDivider()

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          LegendDot(
            label = "میانگین: ${formatAmount(dailyAverageRial, unit, includeUnit = true)}",
            color = colors.systemOrange,
          )
          LegendDot(label = "بیشترین روز", color = colors.systemRed)
        }
      }
    }
  }
}

@Composable
private fun InsightsCard(insights: List<String>) {
  val colors = AppleTheme.colors
  Column {
    AppleSectionHeader(title = "نکات کلیدی")
    AppleGroupedCard {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        for (insight in insights) {
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = colors.systemBlue,
              modifier = Modifier.padding(top = 2.dp).size(16.dp),
            )
            Text(
              text = insight,
              style = MaterialTheme.typography.bodyMedium,
              color = colors.label,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun NextMonthForecastHeroCard(
  forecast: NextMonthForecast,
  unit: CurrencyUnit,
) {
  val colors = AppleTheme.colors
  if (!forecast.hasEnoughData) {
    AppleGroupedCard(cornerRadius = 18.dp) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.AutoAwesome,
          contentDescription = null,
          tint = colors.systemBlue,
          modifier = Modifier.size(32.dp),
        )
        Text(
          text = "داده کافی برای پیش‌بینی وجود ندارد",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )
        Text(
          text = "برای پیش‌بینی ${forecast.targetMonth.format()}، حداقل چند تراکنش در ماه جاری یا ماه‌های اخیر ثبت کنید.",
          style = MaterialTheme.typography.bodySmall,
          color = colors.secondaryLabel,
          textAlign = TextAlign.Center,
        )
      }
    }
    return
  }

  val (confidenceLabel, confidenceColor) =
    when (forecast.confidence) {
      ForecastConfidence.HIGH -> "اطمینان بالا" to colors.systemGreen
      ForecastConfidence.MEDIUM -> "اطمینان متوسط" to colors.systemBlue
      ForecastConfidence.LOW -> "اطمینان پایین" to Color(0xFFFF9500L)
      ForecastConfidence.NONE -> "نامشخص" to colors.secondaryLabel
    }

  AppleGroupedCard(cornerRadius = 18.dp) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "پیش‌بینی ${forecast.targetMonth.format()}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.label,
          )
          Text(
            text = "بر اساس داده‌های ${toPersianDigits(forecast.monthsUsed.toString())} ماه اخیر",
            style = MaterialTheme.typography.labelSmall,
            color = colors.secondaryLabel,
          )
        }
        Box(
          modifier =
            Modifier.clip(RoundedCornerShape(10.dp))
              .background(confidenceColor.copy(alpha = 0.14f))
              .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
          Text(
            text = confidenceLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = confidenceColor,
          )
        }
      }

      Column {
        Text(
          text = "تراز پیش‌بینی‌شده",
          style = MaterialTheme.typography.labelSmall,
          color = colors.secondaryLabel,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text =
            formatAmount(
              forecast.predictedBalanceRial,
              unit,
              includeUnit = true,
              showSign = forecast.predictedBalanceRial > 0L,
            ),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = if (forecast.predictedBalanceRial >= 0L) colors.systemGreen else colors.systemRed,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SummaryDeltaTile(
          modifier = Modifier.weight(1f),
          title = "درآمد تخمینی",
          amount = formatAmount(forecast.predictedIncomeRial, unit, includeUnit = true),
          changePercent = null,
          accent = colors.systemGreen,
          isIncome = true,
        )
        SummaryDeltaTile(
          modifier = Modifier.weight(1f),
          title = "هزینه تخمینی",
          amount = formatAmount(forecast.predictedExpenseRial, unit, includeUnit = true),
          changePercent = null,
          accent = colors.systemRed,
          isIncome = false,
        )
      }
    }
  }
}

@Composable
private fun MonthlyTrendChartCard(
  trend: List<MonthTrendPoint>,
  forecast: NextMonthForecast,
  unit: CurrencyUnit,
) {
  val colors = AppleTheme.colors
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val points =
    remember(trend, forecast) {
      trend.takeLast(5) +
        MonthTrendPoint(
          month = forecast.targetMonth,
          incomeRial = forecast.predictedIncomeRial,
          expenseRial = forecast.predictedExpenseRial,
        )
    }
  val maxVal =
    remember(points) {
      points.maxOfOrNull { maxOf(it.incomeRial, it.expenseRial) }?.coerceAtLeast(1L) ?: 1L
    }
  var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
  val inspected = selectedIndex?.let { points.getOrNull(it) }

  Column {
    AppleSectionHeader(title = "روند ۶ ماهه و پیش‌بینی")
    AppleGroupedCard {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            LegendDot(label = "درآمد", color = colors.systemGreen)
            LegendDot(label = "هزینه", color = colors.systemRed)
            LegendDot(label = "پیش‌بینی", color = colors.systemBlue.copy(alpha = 0.25f))
          }
          Text(
            text = "سقف: ${formatAmount(maxVal, unit, includeUnit = true)}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.tertiaryLabel,
          )
        }

        if (inspected != null) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.secondaryFill)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = inspected.month.format(),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = colors.label,
            )
            Text(
              text =
                "درآمد: ${formatAmount(inspected.incomeRial, unit, includeUnit = false)} • هزینه: ${formatAmount(inspected.expenseRial, unit, includeUnit = true)}",
              style = MaterialTheme.typography.labelSmall,
              color = colors.secondaryLabel,
            )
          }
        }

        Canvas(
          modifier =
            Modifier.fillMaxWidth().height(155.dp).pointerInput(points, isRtl) {
              detectTapGestures { offset ->
                val count = points.size
                if (count > 0 && size.width > 0) {
                  val slotWidth = size.width.toFloat() / count.toFloat()
                  val rawIdx = (offset.x / slotWidth).toInt().coerceIn(0, count - 1)
                  val idx = if (isRtl) (count - 1 - rawIdx) else rawIdx
                  selectedIndex = if (selectedIndex == idx) null else idx
                }
              }
            }
        ) {
          val count = points.size.coerceAtLeast(1)
          val slotWidth = size.width / count.toFloat()
          val barWidth = (slotWidth * 0.26f).coerceIn(6.dp.toPx(), 16.dp.toPx())
          val barGap = 3.dp.toPx()
          val chartHeight = size.height

          val gridDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
          drawLine(
            color = colors.separator.copy(alpha = 0.4f),
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = 0.8.dp.toPx(),
            pathEffect = gridDash,
          )
          drawLine(
            color = colors.separator.copy(alpha = 0.4f),
            start = Offset(0f, chartHeight / 2f),
            end = Offset(size.width, chartHeight / 2f),
            strokeWidth = 0.8.dp.toPx(),
            pathEffect = gridDash,
          )

          points.forEachIndexed { index, point ->
            val isForecast = index == points.lastIndex
            val isSelected = selectedIndex == index
            // Match RTL layout direction so bars align 1-to-1 with labels below!
            val slotLeft =
              if (isRtl) size.width - (index + 1) * slotWidth else index * slotWidth
            if (isForecast || isSelected) {
              drawRoundRect(
                color =
                  if (isSelected) colors.systemIndigo.copy(alpha = 0.14f)
                  else colors.systemBlue.copy(alpha = 0.10f),
                topLeft = Offset(slotLeft + 2.dp.toPx(), 0f),
                size = Size(slotWidth - 4.dp.toPx(), chartHeight),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
              )
            }

            val incomeRatio = (point.incomeRial.toDouble() / maxVal.toDouble()).toFloat().coerceIn(0f, 1f)
            val expenseRatio = (point.expenseRial.toDouble() / maxVal.toDouble()).toFloat().coerceIn(0f, 1f)
            val incomeHeight =
              if (point.incomeRial > 0L) (chartHeight * incomeRatio).coerceAtLeast(4.dp.toPx())
              else 2.dp.toPx()
            val expenseHeight =
              if (point.expenseRial > 0L) (chartHeight * expenseRatio).coerceAtLeast(4.dp.toPx())
              else 2.dp.toPx()

            val groupWidth = barWidth * 2f + barGap
            val groupLeft = slotLeft + (slotWidth - groupWidth) / 2f

            drawRoundRect(
              color = colors.systemGreen.copy(alpha = if (isForecast) 0.72f else 1f),
              topLeft = Offset(groupLeft, chartHeight - incomeHeight),
              size = Size(barWidth, incomeHeight),
              cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
            drawRoundRect(
              color = colors.systemRed.copy(alpha = if (isForecast) 0.72f else 1f),
              topLeft = Offset(groupLeft + barWidth + barGap, chartHeight - expenseHeight),
              size = Size(barWidth, expenseHeight),
              cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
          points.forEachIndexed { index, point ->
            val isForecast = index == points.lastIndex
            val isSelected = selectedIndex == index
            Text(
              text = JalaliCalendar.monthName(point.month.month).take(5),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = if (isForecast || isSelected) FontWeight.Bold else FontWeight.Normal,
              color =
                when {
                  isSelected -> colors.systemIndigo
                  isForecast -> colors.systemBlue
                  else -> colors.secondaryLabel
                },
              textAlign = TextAlign.Center,
              maxLines = 1,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun LegendDot(label: String, color: Color) {
  val colors = AppleTheme.colors
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = colors.secondaryLabel,
    )
  }
}

@Composable
private fun CategoryForecastCard(
  forecasts: List<CategoryForecast>,
  unit: CurrencyUnit,
) {
  val colors = AppleTheme.colors
  Column {
    AppleSectionHeader(title = "پیش‌بینی هزینه به تفکیک دسته‌بندی")
    AppleGroupedCard {
      forecasts.forEachIndexed { index, entry ->
        val tint = Color(entry.category.colorHex)
        val (trendIcon, trendLabel, trendColor) =
          when (entry.trend) {
            ForecastTrend.UP ->
              Triple(Icons.AutoMirrored.Rounded.TrendingUp, "افزایشی", colors.systemRed)
            ForecastTrend.DOWN ->
              Triple(Icons.AutoMirrored.Rounded.TrendingDown, "کاهشی", colors.systemGreen)
            ForecastTrend.STABLE ->
              Triple(Icons.AutoMirrored.Rounded.TrendingFlat, "ثابت", colors.secondaryLabel)
          }

        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = categoryIconFor(entry.category.iconKey),
              contentDescription = null,
              tint = tint,
              modifier = Modifier.size(18.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = entry.category.name,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
              color = colors.label,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = trendIcon,
                contentDescription = null,
                tint = trendColor,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = trendLabel,
                style = MaterialTheme.typography.labelSmall,
                color = trendColor,
              )
            }
          }
          Text(
            text = formatAmount(entry.predictedRial, unit, includeUnit = true),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.label,
          )
        }
        if (index < forecasts.lastIndex) {
          AppleHairlineDivider(insetStart = 62.dp)
        }
      }
    }
  }
}

@Composable
private fun ForecastMethodologyCard(forecast: NextMonthForecast) {
  val colors = AppleTheme.colors
  AppleGroupedCard {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = "روش پیش‌بینی",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = colors.label,
      )
      Text(
        text =
          "این پیش‌بینی با میانگین متحرک وزن‌دار تا ۶ ماه گذشته (با وزن بیشتر برای ماه‌های اخیر) و تعدیل روند محاسبه شده است. برای ماه جاری در حال اجرا، هزینه بر اساس نرخ روزانه تا پایان ماه برآورد می‌شود (${toPersianDigits(forecast.monthsUsed.toString())} ماه داده فعال).",
        style = MaterialTheme.typography.bodySmall,
        color = colors.secondaryLabel,
      )
    }
  }
}
