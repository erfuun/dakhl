package com.hesab.app.ui.loans

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hesab.app.data.LoanScheduleEngine
import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.LoanEntity
import com.hesab.app.data.local.LoanWithInstallments
import com.hesab.app.data.model.TransactionType
import com.hesab.app.ui.components.AppleGroupedCard
import com.hesab.app.ui.components.AppleHairlineDivider
import com.hesab.app.ui.components.AppleSectionHeader
import com.hesab.app.ui.components.categoryIconFor
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.normalizeDigits
import com.hesab.app.util.rialToUnitAmount
import com.hesab.app.util.toPersianDigits
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LoanSheet(
  initial: LoanWithInstallments?,
  categories: List<CategoryEntity>,
  currencyUnit: CurrencyUnit,
  onDismiss: () -> Unit,
  onSave: (Long, String, String, Long, Long, Long, String?, String) -> Boolean,
  onDelete: (LoanEntity) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = AppleTheme.colors
  val expenseCategories = remember(categories) { categories.filter { it.type == TransactionType.EXPENSE } }

  val defaultStart = remember { LocalDate.now().toEpochDay() }
  val defaultEnd = remember {
    val startJ = JalaliCalendar.today()
    var ym = startJ.toYearMonth()
    repeat(11) { ym = ym.next() }
    val day = startJ.day.coerceAtMost(JalaliCalendar.monthLength(ym.year, ym.month))
    JalaliCalendar.toGregorian(ym.year, ym.month, day).toEpochDay()
  }

  var title by remember { mutableStateOf(initial?.loan?.title ?: "") }
  var amountText by remember {
    mutableStateOf(
      initial?.loan?.monthlyAmountRial?.let { rialToUnitAmount(it, currencyUnit).toString() } ?: ""
    )
  }
  var startEpochDay by remember { mutableLongStateOf(initial?.loan?.startEpochDay ?: defaultStart) }
  var endEpochDay by remember { mutableLongStateOf(initial?.loan?.endEpochDay ?: defaultEnd) }
  var bankName by remember { mutableStateOf(initial?.loan?.bankName ?: "") }
  var note by remember { mutableStateOf(initial?.loan?.note ?: "") }
  var selectedCategoryId by remember {
    mutableLongStateOf(initial?.loan?.categoryId ?: expenseCategories.firstOrNull()?.id ?: 0L)
  }
  var errorText by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(expenseCategories) {
    if (selectedCategoryId == 0L || expenseCategories.none { it.id == selectedCategoryId }) {
      selectedCategoryId = expenseCategories.firstOrNull()?.id ?: 0L
    }
  }

  val previewSchedule =
    remember(startEpochDay, endEpochDay) {
      LoanScheduleEngine.generateSchedule(startEpochDay, endEpochDay)
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colors.groupedBackground,
    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(onClick = onDismiss) {
          Text("انصراف", color = colors.secondaryLabel)
        }
        Text(
          text = if (initial == null) "افزودن وام جدید" else "ویرایش وام",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )
        TextButton(
          onClick = {
            if (title.isBlank()) {
              errorText = "عنوان وام را وارد کنید."
              return@TextButton
            }
            if (endEpochDay < startEpochDay || previewSchedule.isEmpty()) {
              errorText = "تاریخ پایان باید برابر یا بعد از تاریخ شروع باشد."
              return@TextButton
            }
            val saved =
              onSave(
                initial?.loan?.id ?: 0L,
                title,
                amountText,
                startEpochDay,
                endEpochDay,
                selectedCategoryId,
                bankName,
                note,
              )
            if (!saved) {
              errorText = "مبلغ قسط ماهانه معتبر نیست."
            }
          }
        ) {
          Text("ذخیره", color = colors.systemBlue, fontWeight = FontWeight.SemiBold)
        }
      }

      if (errorText != null) {
        Text(
          text = errorText!!,
          style = MaterialTheme.typography.bodySmall,
          color = colors.systemRed,
          modifier = Modifier.padding(horizontal = 6.dp),
        )
      }

      // Title & Amount Card
      AppleGroupedCard {
        Column(modifier = Modifier.fillMaxWidth()) {
          LoanInputRow(
            label = "عنوان وام",
            value = title,
            placeholder = "مثلاً وام مسکن یا قسط گوشی",
            onValueChange = {
              title = it
              errorText = null
            },
          )
          AppleHairlineDivider(insetStart = 16.dp)
          LoanInputRow(
            label = "مبلغ دقیق هر قسط (${currencyUnit.label})",
            value = amountText,
            placeholder = "مثلاً 5000000",
            keyboardType = KeyboardType.Number,
            onValueChange = { raw ->
              amountText = normalizeDigits(raw).filter { it.isDigit() }
              errorText = null
            },
          )
        }
      }

      // Start & End Date Card
      Column {
        AppleSectionHeader(
          title =
            "بازه ماهانه (${toPersianDigits(previewSchedule.size.toString())} قسط ماهانه)"
        )
        AppleGroupedCard {
          JalaliDateStepperRow(
            label = "تاریخ شروع (اولین قسط)",
            epochDay = startEpochDay,
            onChangeEpochDay = {
              startEpochDay = it
              if (endEpochDay < it) endEpochDay = it
              errorText = null
            },
          )
          AppleHairlineDivider(insetStart = 16.dp)
          JalaliDateStepperRow(
            label = "تاریخ پایان (آخرین قسط)",
            epochDay = endEpochDay,
            onChangeEpochDay = {
              endEpochDay = it
              errorText = null
            },
          )
        }
      }

      // Optional Bank Name for stricter matching
      AppleGroupedCard {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.AccountBalance,
            contentDescription = null,
            tint = colors.systemBlue,
            modifier = Modifier.size(19.dp),
          )
          Box(modifier = Modifier.weight(1f)) {
            BasicTextField(
              value = bankName,
              onValueChange = { bankName = it },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.label),
              cursorBrush = SolidColor(colors.systemBlue),
              modifier = Modifier.fillMaxWidth(),
              decorationBox = { inner ->
                if (bankName.isEmpty()) {
                  Text(
                    text = "نام بانک (اختیاری، برای تطبیق دقیق‌تر پیامک)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.tertiaryLabel,
                  )
                }
                inner()
              },
            )
          }
        }
      }

      // Expense Category Picker
      if (expenseCategories.isNotEmpty()) {
        Column {
          AppleSectionHeader(title = "دسته‌بندی قسط")
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            expenseCategories.forEach { cat ->
              val selected = cat.id == selectedCategoryId
              val tint = Color(cat.colorHex)
              Row(
                modifier =
                  Modifier.clip(RoundedCornerShape(10.dp))
                    .background(if (selected) tint.copy(alpha = 0.16f) else colors.cardBackground)
                    .border(
                      width = if (selected) 1.5.dp else 0.dp,
                      color = if (selected) tint else Color.Transparent,
                      shape = RoundedCornerShape(10.dp),
                    )
                    .clickable { selectedCategoryId = cat.id }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = categoryIconFor(cat.iconKey),
                  contentDescription = null,
                  tint = tint,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = cat.name,
                  style = MaterialTheme.typography.labelMedium,
                  color = colors.label,
                )
              }
            }
          }
        }
      }

      // Optional Note
      AppleGroupedCard {
        LoanInputRow(
          label = "توضیحات (اختیاری)",
          value = note,
          placeholder = "شماره قرارداد یا یادداشت...",
          onValueChange = { note = it },
        )
      }

      if (initial != null) {
        Button(
          onClick = { onDelete(initial.loan) },
          modifier = Modifier.fillMaxWidth().height(46.dp),
          shape = RoundedCornerShape(12.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colors.systemRed.copy(alpha = 0.12f),
              contentColor = colors.systemRed,
            ),
        ) {
          Text("حذف این وام", fontWeight = FontWeight.SemiBold)
        }
      }

      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}

@Composable
private fun LoanInputRow(
  label: String,
  value: String,
  placeholder: String,
  keyboardType: KeyboardType = KeyboardType.Text,
  onValueChange: (String) -> Unit,
) {
  val colors = AppleTheme.colors
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = colors.secondaryLabel,
    )
    BasicTextField(
      value = value,
      onValueChange = onValueChange,
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
      textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.label),
      cursorBrush = SolidColor(colors.systemBlue),
      modifier = Modifier.fillMaxWidth(),
      decorationBox = { inner ->
        if (value.isEmpty()) {
          Text(
            text = placeholder,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.tertiaryLabel,
          )
        }
        inner()
      },
    )
  }
}

@Composable
private fun JalaliDateStepperRow(
  label: String,
  epochDay: Long,
  onChangeEpochDay: (Long) -> Unit,
) {
  val colors = AppleTheme.colors
  val jalali = JalaliCalendar.fromGregorian(LocalDate.ofEpochDay(epochDay))

  fun shiftMonth(delta: Int) {
    val targetYm =
      if (delta > 0) jalali.toYearMonth().next() else jalali.toYearMonth().previous()
    val clampedDay = jalali.day.coerceAtMost(JalaliCalendar.monthLength(targetYm.year, targetYm.month))
    onChangeEpochDay(JalaliCalendar.toGregorian(targetYm.year, targetYm.month, clampedDay).toEpochDay())
  }

  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = colors.secondaryLabel,
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { shiftMonth(-1) }, modifier = Modifier.size(32.dp)) {
          Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "ماه قبل",
            tint = colors.systemBlue,
          )
        }
        Text(
          text = jalali.formatFull(),
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )
        IconButton(onClick = { shiftMonth(1) }, modifier = Modifier.size(32.dp)) {
          Icon(
            imageVector = Icons.Rounded.ChevronLeft,
            contentDescription = "ماه بعد",
            tint = colors.systemBlue,
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
          modifier =
            Modifier.clip(RoundedCornerShape(8.dp))
              .background(colors.secondaryFill)
              .clickable { onChangeEpochDay(epochDay - 1L) }
              .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
          Text("روز-", style = MaterialTheme.typography.labelSmall, color = colors.label)
        }
        Box(
          modifier =
            Modifier.clip(RoundedCornerShape(8.dp))
              .background(colors.secondaryFill)
              .clickable { onChangeEpochDay(epochDay + 1L) }
              .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
          Text("روز+", style = MaterialTheme.typography.labelSmall, color = colors.label)
        }
      }
    }
  }
}
