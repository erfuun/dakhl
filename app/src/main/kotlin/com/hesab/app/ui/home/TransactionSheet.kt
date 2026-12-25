package com.hesab.app.ui.home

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
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.data.model.TransactionType
import com.hesab.app.ui.components.AppleGroupedCard
import com.hesab.app.ui.components.AppleHairlineDivider
import com.hesab.app.ui.components.AppleSectionHeader
import com.hesab.app.ui.components.AppleSegmentedControl
import com.hesab.app.ui.components.categoryIconFor
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.formatAmount
import com.hesab.app.util.formatTime
import com.hesab.app.util.normalizeDigits
import com.hesab.app.util.parseUserAmountToRial
import com.hesab.app.util.rialToUnitAmount
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionSheet(
  initial: TransactionWithCategory?,
  categories: List<CategoryEntity>,
  currencyUnit: CurrencyUnit,
  onDismiss: () -> Unit,
  onSave: (Long, String, TransactionType, Long, String, Long, Long, String?, String?, Boolean?) -> Boolean,
  onDelete: (TransactionEntity) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = AppleTheme.colors

  var type by remember { mutableStateOf(initial?.transaction?.type ?: TransactionType.EXPENSE) }
  var amountText by remember {
    mutableStateOf(
      initial?.transaction?.amountRial?.let { rialToUnitAmount(it, currencyUnit).toString() } ?: ""
    )
  }
  var note by remember { mutableStateOf(initial?.transaction?.note ?: "") }
  var bankName by remember { mutableStateOf(initial?.transaction?.bankName ?: "") }
  var epochDay by remember {
    mutableLongStateOf(initial?.transaction?.epochDay ?: LocalDate.now().toEpochDay())
  }
  var createdAtMillis by remember {
    mutableLongStateOf(initial?.transaction?.createdAtMillis ?: System.currentTimeMillis())
  }
  val smsHash = initial?.transaction?.smsHash
  var selectedCategoryId by remember { mutableLongStateOf(initial?.category?.id ?: 0L) }
  var includeInTotals by remember { mutableStateOf(!(initial?.isExcludedFromTotals ?: false)) }
  var userTouchedIncludeToggle by remember { mutableStateOf(initial?.transaction?.excludeFromTotals != null) }
  var errorText by remember { mutableStateOf<String?>(null) }

  val filteredCategories = remember(categories, type) { categories.filter { it.type == type } }

  LaunchedEffect(filteredCategories) {
    if (filteredCategories.none { it.id == selectedCategoryId }) {
      val first = filteredCategories.firstOrNull()
      selectedCategoryId = first?.id ?: 0L
      if (!userTouchedIncludeToggle && first != null) {
        includeInTotals = !first.excludeFromTotals
      }
    }
  }

  val previewRial = parseUserAmountToRial(amountText, currencyUnit)
  val jalaliDate = JalaliCalendar.fromGregorian(LocalDate.ofEpochDay(epochDay))
  val todayEpochDay = LocalDate.now().toEpochDay()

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
      // iOS Modal Navigation Bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(onClick = onDismiss) {
          Text(
            text = "انصراف",
            color = colors.systemBlue,
            style = MaterialTheme.typography.bodyLarge,
          )
        }
        Text(
          text = if (initial == null) "تراکنش جدید" else "ویرایش تراکنش",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )
        TextButton(
          onClick = {
            val selectedCategory = categories.firstOrNull { it.id == selectedCategoryId }
            val defaultExcluded = selectedCategory?.excludeFromTotals ?: false
            val excludeOverride: Boolean? =
              if (!includeInTotals == defaultExcluded) null else !includeInTotals
            val ok =
              onSave(
                initial?.transaction?.id ?: 0L,
                amountText,
                type,
                selectedCategoryId,
                note,
                epochDay,
                createdAtMillis,
                bankName.trim().takeIf { it.isNotEmpty() },
                smsHash,
                excludeOverride,
              )
            if (!ok) {
              errorText = "لطفاً مبلغ معتبر وارد کنید"
            }
          }
        ) {
          Text(
            text = "ذخیره",
            color = colors.systemBlue,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      AppleSegmentedControl(
        options = listOf(TransactionType.EXPENSE, TransactionType.INCOME),
        selected = type,
        labelFor = { it.persianLabel },
        onSelect = { type = it },
      )

      // Grouped iOS Form Card
      AppleGroupedCard {
        // Amount Row
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
          Text(
            text = "مبلغ (${currencyUnit.label})",
            style = MaterialTheme.typography.labelSmall,
            color = if (errorText != null) colors.systemRed else colors.secondaryLabel,
          )
          Spacer(modifier = Modifier.height(6.dp))
          BasicTextField(
            value = amountText,
            onValueChange = { input ->
              val cleaned = normalizeDigits(input)
              if (cleaned.length <= 14) {
                amountText = cleaned
                errorText = null
              }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle =
              MaterialTheme.typography.headlineMedium.copy(
                color = colors.label,
                fontWeight = FontWeight.Bold,
              ),
            cursorBrush = SolidColor(colors.systemBlue),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
              if (amountText.isEmpty()) {
                Text(
                  text = "۰",
                  style = MaterialTheme.typography.headlineMedium,
                  color = colors.tertiaryLabel,
                )
              }
              inner()
            },
          )
          if (errorText != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = errorText!!,
              style = MaterialTheme.typography.bodySmall,
              color = colors.systemRed,
            )
          } else if (previewRial != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = formatAmount(previewRial, currencyUnit, includeUnit = true),
              style = MaterialTheme.typography.bodySmall,
              color = colors.systemBlue,
            )
          }
        }

        AppleHairlineDivider(insetStart = 16.dp)

        // Date Row
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = "تاریخ",
              style = MaterialTheme.typography.labelSmall,
              color = colors.secondaryLabel,
            )
            Text(
              text = jalaliDate.formatFull(),
              style = MaterialTheme.typography.bodyLarge,
              color = colors.label,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (epochDay != todayEpochDay) {
              TextButton(onClick = { epochDay = todayEpochDay }) {
                Text("امروز", color = colors.systemBlue)
              }
            }
            IconButton(onClick = { epochDay -= 1L }) {
              Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = "روز قبل",
                tint = colors.systemBlue,
              )
            }
            IconButton(onClick = { epochDay += 1L }) {
              Icon(
                Icons.Rounded.ChevronLeft,
                contentDescription = "روز بعد",
                tint = colors.systemBlue,
              )
            }
          }
        }

        AppleHairlineDivider(insetStart = 16.dp)

        // Time Row
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Schedule,
              contentDescription = null,
              tint = colors.systemBlue,
              modifier = Modifier.size(18.dp),
            )
            Column {
              Text(
                text = "ساعت تراکنش",
                style = MaterialTheme.typography.labelSmall,
                color = colors.secondaryLabel,
              )
              Text(
                text = formatTime(createdAtMillis),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = colors.label,
              )
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { createdAtMillis -= 15L * 60_000L }) {
              Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = "۱۵ دقیقه قبل",
                tint = colors.systemBlue,
              )
            }
            IconButton(onClick = { createdAtMillis += 15L * 60_000L }) {
              Icon(
                Icons.Rounded.ChevronLeft,
                contentDescription = "۱۵ دقیقه بعد",
                tint = colors.systemBlue,
              )
            }
          }
        }

        AppleHairlineDivider(insetStart = 16.dp)

        // Bank Name Row
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.AccountBalance,
            contentDescription = null,
            tint = colors.systemBlue,
            modifier = Modifier.size(18.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "بانک",
              style = MaterialTheme.typography.labelSmall,
              color = colors.secondaryLabel,
            )
            Spacer(modifier = Modifier.height(4.dp))
            BasicTextField(
              value = bankName,
              onValueChange = { bankName = it },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.label),
              cursorBrush = SolidColor(colors.systemBlue),
              modifier = Modifier.fillMaxWidth(),
              decorationBox = { inner ->
                if (bankName.isEmpty()) {
                  Text(
                    text = "نام بانک (اختیاری)",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.tertiaryLabel,
                  )
                }
                inner()
              },
            )
          }
        }

        AppleHairlineDivider(insetStart = 16.dp)

        // Note Row
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
          Text(
            text = "توضیحات",
            style = MaterialTheme.typography.labelSmall,
            color = colors.secondaryLabel,
          )
          Spacer(modifier = Modifier.height(4.dp))
          BasicTextField(
            value = note,
            onValueChange = { note = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.label),
            cursorBrush = SolidColor(colors.systemBlue),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
              if (note.isEmpty()) {
                Text(
                  text = "یادداشت اختیاری...",
                  style = MaterialTheme.typography.bodyLarge,
                  color = colors.tertiaryLabel,
                )
              }
              inner()
            },
          )
        }
      }

      // Categories Picker Card
      Column {
        AppleSectionHeader(title = "دسته‌بندی")
        AppleGroupedCard {
          FlowRow(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            for (category in filteredCategories) {
              val selected = category.id == selectedCategoryId
              val tint = Color(category.colorHex)
              Row(
                modifier =
                  Modifier.clip(RoundedCornerShape(10.dp))
                    .background(
                      if (selected) tint.copy(alpha = 0.16f) else colors.secondaryFill
                    )
                    .border(
                      width = if (selected) 1.5.dp else 0.dp,
                      color = if (selected) tint else Color.Transparent,
                      shape = RoundedCornerShape(10.dp),
                    )
                    .clickable {
                      selectedCategoryId = category.id
                      if (!userTouchedIncludeToggle) {
                        includeInTotals = !category.excludeFromTotals
                      }
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = categoryIconFor(category.iconKey),
                  contentDescription = null,
                  tint = tint,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = category.name,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                  color = colors.label,
                )
              }
            }
          }
        }
      }

      // Include in Totals & Reports Toggle
      AppleGroupedCard {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "محاسبه در جمع و گزارش‌ها",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.label,
            )
            Text(
              text =
                if (includeInTotals) {
                  "در جمع درآمد/هزینه و نمودارها لحاظ می‌شود"
                } else {
                  "فقط ثبت می‌شود و در جمع و گزارش‌ها حساب نمی‌شود"
                },
              style = MaterialTheme.typography.bodySmall,
              color = colors.secondaryLabel,
            )
          }
          Switch(
            checked = includeInTotals,
            onCheckedChange = {
              includeInTotals = it
              userTouchedIncludeToggle = true
            },
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.systemGreen,
              ),
          )
        }
      }

      if (initial != null) {
        AppleGroupedCard {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clickable { onDelete(initial.transaction) }
                .padding(vertical = 15.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "حذف تراکنش",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.systemRed,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}
