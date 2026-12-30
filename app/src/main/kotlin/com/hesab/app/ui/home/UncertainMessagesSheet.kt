package com.hesab.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hesab.app.data.local.UncertainMessageEntity
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.BankMessageDoubt
import com.hesab.app.ui.components.AppleGroupedCard
import com.hesab.app.ui.components.AppleSegmentedControl
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.formatAmount
import com.hesab.app.util.formatTime
import com.hesab.app.util.isolateDirection
import com.hesab.app.util.normalizeDigits
import com.hesab.app.util.parseUserAmountToRial
import com.hesab.app.util.rialToUnitAmount
import java.time.Instant
import java.time.ZoneId

/** Asks the user about messages that may be bank transactions. Closing it leaves them waiting. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UncertainMessagesSheet(
  messages: List<UncertainMessageEntity>,
  currencyUnit: CurrencyUnit,
  onRecord:
    (UncertainMessageEntity, amount: String, TransactionType, trustSender: Boolean) -> Boolean,
  onReject: (UncertainMessageEntity) -> Unit,
  onBlockSender: (UncertainMessageEntity) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = AppleTheme.colors
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = colors.groupedBackground,
    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxWidth(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "این پیام‌ها تراکنش بانکی هستند؟",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.label,
          )
          TextButton(onClick = onDismiss) {
            Text(text = "بعداً", color = colors.systemBlue, fontWeight = FontWeight.SemiBold)
          }
        }
        Text(
          text = "تا وقتی پاسخ ندهید چیزی ثبت نمی‌شود.",
          style = MaterialTheme.typography.bodySmall,
          color = colors.secondaryLabel,
        )
      }
      // The unit is part of the key because the amount field is filled in that unit
      items(messages, key = { "${it.id}-${currencyUnit.name}" }) { message ->
        UncertainMessageCard(
          message = message,
          currencyUnit = currencyUnit,
          onRecord = { amount, type, trust -> onRecord(message, amount, type, trust) },
          onReject = { onReject(message) },
          onBlockSender = { onBlockSender(message) },
        )
      }
    }
  }
}

@Composable
private fun UncertainMessageCard(
  message: UncertainMessageEntity,
  currencyUnit: CurrencyUnit,
  onRecord: (String, TransactionType, Boolean) -> Boolean,
  onReject: () -> Unit,
  onBlockSender: () -> Unit,
) {
  val colors = AppleTheme.colors
  val isSenderDoubtful = message.sender.isNotBlank() && message.doubts.any { it.isAboutSender }

  // A doubtful value starts empty, so that the user can't confirm a wrong guess without noticing
  var amountText by rememberSaveable {
    mutableStateOf(
      if (BankMessageDoubt.AMOUNT in message.doubts) ""
      else rialToUnitAmount(message.amountRial, currencyUnit).toString()
    )
  }
  var type by rememberSaveable {
    mutableStateOf(message.type.takeIf { BankMessageDoubt.TYPE !in message.doubts })
  }
  var trustSender by rememberSaveable {
    mutableStateOf(
      isSenderDoubtful &&
        BankMessageDoubt.PERSONAL_NUMBER !in message.doubts &&
        BankMessageDoubt.LINK !in message.doubts
    )
  }
  var isAnswered by rememberSaveable { mutableStateOf(false) }
  val amountRial = parseUserAmountToRial(amountText, currencyUnit)

  AppleGroupedCard {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
          text =
            if (message.sender.isBlank()) "متن جای‌گذاری‌شده" else isolateDirection(message.sender),
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
          modifier = Modifier.weight(1f),
        )
        val day =
          Instant.ofEpochMilli(message.receivedAtMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
        Text(
          text =
            "${JalaliCalendar.fromGregorian(day).formatShort()} • ${formatTime(message.receivedAtMillis)}",
          style = MaterialTheme.typography.labelSmall,
          color = colors.secondaryLabel,
        )
      }

      Text(
        text = message.body,
        style = MaterialTheme.typography.bodySmall,
        color = colors.label,
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.secondaryFill)
            .padding(12.dp),
      )

      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (doubt in message.doubts) {
          Text(
            text = "• ${doubt.explanation}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.systemOrange,
          )
        }
      }

      AppleSegmentedControl(
        options = listOf<TransactionType?>(TransactionType.EXPENSE, TransactionType.INCOME),
        selected = type,
        labelFor = { it?.persianLabel.orEmpty() },
        onSelect = { type = it },
      )

      Box(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.secondaryFill)
            .padding(12.dp)
      ) {
        BasicTextField(
          value = amountText,
          onValueChange = { input ->
            val digits = normalizeDigits(input)
            if (digits.length <= 14) amountText = digits
          },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.label),
          cursorBrush = SolidColor(colors.systemBlue),
          modifier = Modifier.fillMaxWidth(),
          decorationBox = { inner ->
            if (amountText.isEmpty()) {
              Text(
                text = "مبلغ را از روی پیام وارد کنید (${currencyUnit.label})",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.tertiaryLabel,
              )
            }
            inner()
          },
        )
      }
      if (amountRial != null) {
        Text(
          text = formatAmount(amountRial, currencyUnit),
          style = MaterialTheme.typography.bodySmall,
          color = colors.systemBlue,
        )
      }

      if (isSenderDoubtful) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "این فرستنده بانک من است؛ تراکنش‌های واضح بعدی را بدون پرسش ثبت کن",
            style = MaterialTheme.typography.bodySmall,
            color = colors.label,
            modifier = Modifier.weight(1f),
          )
          Switch(
            checked = trustSender,
            onCheckedChange = { trustSender = it },
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.systemGreen,
              ),
          )
        }
      }

      val selectedType = type
      Button(
        onClick = {
          if (selectedType != null) isAnswered = onRecord(amountText, selectedType, trustSender)
        },
        enabled = !isAnswered && amountRial != null && selectedType != null,
        modifier = Modifier.fillMaxWidth().height(44.dp),
        shape = RoundedCornerShape(12.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = colors.systemBlue,
            contentColor = Color.White,
          ),
      ) {
        Text(text = "بله، ثبت کن", fontWeight = FontWeight.SemiBold)
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(
          onClick = {
            isAnswered = true
            onReject()
          },
          enabled = !isAnswered,
        ) {
          Text(text = "تراکنش نیست", color = colors.label)
        }
        if (isSenderDoubtful) {
          TextButton(
            onClick = {
              isAnswered = true
              onBlockSender()
            },
            enabled = !isAnswered,
          ) {
            Text(text = "مسدود کردن فرستنده", color = colors.systemRed)
          }
        }
      }
    }
  }
}
