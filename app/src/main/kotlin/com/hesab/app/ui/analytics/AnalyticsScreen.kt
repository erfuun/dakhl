package com.hesab.app.ui.analytics

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hesab.app.analytics.CategoryForecast
import com.hesab.app.analytics.DailyExpensePoint
import com.hesab.app.analytics.ForecastConfidence
import com.hesab.app.analytics.ForecastTrend
import com.hesab.app.analytics.MonthTrendPoint
import com.hesab.app.analytics.MonthlyAnalytics
import com.hesab.app.analytics.NextMonthForecast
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

private enum class AnalyticsTab(val label: String) {
  CURRENT_MONTH("تحلیل ماه"),
  NEXT_MONTH_FORECAST("پیش‌بینی ماه بعد"),
}

@Composable
fun AnalyticsScreen(
  analytics: MonthlyAnalytics,
  currencyUnit: CurrencyUnit,
  onBack: () -> Unit,
  onPreviousMonth: () -> Unit,
  onNextMonth: () -> Unit,
  onToggleCurrency: () -> Unit,
) {
  val colors = AppleTheme.colors
  var selectedTab by remember { mutableStateOf(AnalyticsTab.CURRENT_MONTH) }

  Scaffold(containerColor = colors.groupedBackground) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .statusBarsPadding()
          .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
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
          text = "داشبورد و تحلیل",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )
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

      // Month Switcher
      AppleGroupedCard(cornerRadius = 12.dp) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          IconButton(onClick = onPreviousMonth) {
            Icon(
              imageVector = Icons.Rounded.ChevronRight,
              contentDescription = "ماه قبل",
              tint = colors.systemBlue,
            )
          }
          Text(
            text = analytics.selectedMonth.format(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.label,
          )
          IconButton(onClick = onNextMonth) {
            Icon(
              imageVector = Icons.Rounded.ChevronLeft,
              contentDescription = "ماه بعد",
              tint = colors.systemBlue,
            )
          }
        }
      }

      AppleSegmentedControl(
        options = listOf(AnalyticsTab.CURRENT_MONTH, AnalyticsTab.NEXT_MONTH_FORECAST),
        selected = selectedTab,
        labelFor = { it.label },
        onSelect = { selectedTab = it },
      )

      LazyColumn(
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        when (selectedTab) {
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
}

@Composable
private fun CurrentMonthSummaryCard(
  analytics: MonthlyAnalytics,
  unit: CurrencyUnit,
) {
  val colors = AppleTheme.colors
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
            text = "تراز ماهانه",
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
          accent = colors.systemGreen,
          isIncome = true,
        )
        SummaryDeltaTile(
          modifier = Modifier.weight(1f),
          title = "هزینه",
          amount = formatAmount(analytics.expenseRial, unit, includeUnit = true),
          changePercent = analytics.expenseChangePercent,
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
        text = "$sign${toPersianDigits(abs(changePercent).toString())}٪ نسبت به ماه قبل",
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
  unit: CurrencyUnit,
) {
  val colors = AppleTheme.colors
  val peakPoint = remember(dailyExpenses) { dailyExpenses.maxByOrNull { it.amountRial } }
  val maxAmount = (peakPoint?.amountRial ?: 0L).coerceAtLeast(1L)

  Column {
    AppleSectionHeader(title = "روند هزینه روزانه")
    AppleGroupedCard {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
          val count = dailyExpenses.size.coerceAtLeast(1)
          val slotWidth = size.width / count.toFloat()
          val barWidth = (slotWidth * 0.58f).coerceIn(3.dp.toPx(), 10.dp.toPx())
          val chartHeight = size.height

          if (dailyAverageRial > 0L) {
            val avgRatio = (dailyAverageRial.toDouble() / maxAmount.toDouble()).toFloat().coerceIn(0f, 1f)
            val avgY = chartHeight * (1f - avgRatio)
            drawLine(
              color = colors.secondaryLabel.copy(alpha = 0.55f),
              start = Offset(0f, avgY),
              end = Offset(size.width, avgY),
              strokeWidth = 1.dp.toPx(),
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
          }

          dailyExpenses.forEachIndexed { index, point ->
            val ratio = (point.amountRial.toDouble() / maxAmount.toDouble()).toFloat().coerceIn(0f, 1f)
            val barHeight = if (point.amountRial > 0L) (chartHeight * ratio).coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()
            val x = index * slotWidth + (slotWidth - barWidth) / 2f
            val y = chartHeight - barHeight
            val isPeak = peakPoint != null && point.dayOfMonth == peakPoint.dayOfMonth && point.amountRial > 0L
            val barColor =
              when {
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

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "روز ۱",
            style = MaterialTheme.typography.labelSmall,
            color = colors.tertiaryLabel,
          )
          Text(
            text = "روز ۱۵",
            style = MaterialTheme.typography.labelSmall,
            color = colors.tertiaryLabel,
          )
          Text(
            text = "روز ${toPersianDigits(dailyExpenses.size.toString())}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.tertiaryLabel,
          )
        }

        AppleHairlineDivider()

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text =
              if (peakPoint != null && peakPoint.amountRial > 0L) {
                "اوج هزینه: روز ${toPersianDigits(peakPoint.dayOfMonth.toString())} (${formatAmount(peakPoint.amountRial, unit, includeUnit = true)})"
              } else {
                "اوج هزینه: —"
              },
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondaryLabel,
          )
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

  Column {
    AppleSectionHeader(title = "روند ۶ ماهه و پیش‌بینی")
    AppleGroupedCard {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          LegendDot(label = "درآمد", color = colors.systemGreen)
          LegendDot(label = "هزینه", color = colors.systemRed)
          LegendDot(label = "پیش‌بینی", color = colors.systemBlue.copy(alpha = 0.25f))
        }

        Canvas(modifier = Modifier.fillMaxWidth().height(150.dp)) {
          val count = points.size.coerceAtLeast(1)
          val slotWidth = size.width / count.toFloat()
          val barWidth = (slotWidth * 0.26f).coerceIn(6.dp.toPx(), 16.dp.toPx())
          val barGap = 3.dp.toPx()
          val chartHeight = size.height

          points.forEachIndexed { index, point ->
            val isForecast = index == points.lastIndex
            val slotLeft = index * slotWidth
            if (isForecast) {
              drawRoundRect(
                color = colors.systemBlue.copy(alpha = 0.10f),
                topLeft = Offset(slotLeft + 2.dp.toPx(), 0f),
                size = Size(slotWidth - 4.dp.toPx(), chartHeight),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
              )
            }

            val incomeRatio = (point.incomeRial.toDouble() / maxVal.toDouble()).toFloat().coerceIn(0f, 1f)
            val expenseRatio = (point.expenseRial.toDouble() / maxVal.toDouble()).toFloat().coerceIn(0f, 1f)
            val incomeHeight = if (point.incomeRial > 0L) (chartHeight * incomeRatio).coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()
            val expenseHeight = if (point.expenseRial > 0L) (chartHeight * expenseRatio).coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()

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
            Text(
              text = JalaliCalendar.monthName(point.month.month).take(5),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = if (isForecast) FontWeight.Bold else FontWeight.Normal,
              color = if (isForecast) colors.systemBlue else colors.secondaryLabel,
              textAlign = TextAlign.Center,
              maxLines = 1,
              modifier = Modifier.weight(1f),
            )
          }
        }

        Text(
          text = "سقف نمودار: ${formatAmount(maxVal, unit, includeUnit = true)}",
          style = MaterialTheme.typography.labelSmall,
          color = colors.tertiaryLabel,
        )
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
