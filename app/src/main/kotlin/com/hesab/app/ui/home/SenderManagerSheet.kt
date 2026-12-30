package com.hesab.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hesab.app.sms.AutoTrackPrefs
import com.hesab.app.sms.RecentSmsSender
import com.hesab.app.sms.SenderFilterMode
import com.hesab.app.sms.SmsInboxScanner
import com.hesab.app.sms.SmsSenderPrefs
import com.hesab.app.ui.components.AppleGroupedCard
import com.hesab.app.ui.components.AppleHairlineDivider
import com.hesab.app.ui.components.AppleSectionHeader
import com.hesab.app.ui.components.AppleSegmentedControl
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.formatTime
import com.hesab.app.util.toPersianDigits
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SenderManagerSheet(
  onDismiss: (hasChanges: Boolean) -> Unit,
  onChanged: () -> Unit,
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = AppleTheme.colors

  var mode by remember { mutableStateOf(SmsSenderPrefs.getFilterMode(context)) }
  var blockedSenders by remember {
    mutableStateOf(SmsSenderPrefs.getBlockedSenders(context).sorted())
  }
  var allowedSenders by remember {
    mutableStateOf(SmsSenderPrefs.getAllowedSenders(context).sorted())
  }
  var manualInput by remember { mutableStateOf("") }
  var recentSenders by remember { mutableStateOf<List<RecentSmsSender>>(emptyList()) }
  var expandedSender by remember { mutableStateOf<String?>(null) }
  var hasChanges by remember { mutableStateOf(false) }
  val hasSmsPermission = remember { AutoTrackPrefs.hasSmsPermissions(context) }

  LaunchedEffect(hasSmsPermission) {
    if (hasSmsPermission) {
      recentSenders = SmsInboxScanner.listRecentSenders(context)
    }
  }

  fun refreshLists() {
    blockedSenders = SmsSenderPrefs.getBlockedSenders(context).sorted()
    allowedSenders = SmsSenderPrefs.getAllowedSenders(context).sorted()
    hasChanges = true
    onChanged()
  }

  val activeList = if (mode == SenderFilterMode.BLOCKLIST) blockedSenders else allowedSenders

  ModalBottomSheet(
    onDismissRequest = { onDismiss(hasChanges) },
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
        Spacer(modifier = Modifier.width(56.dp))
        Text(
          text = "مدیریت شماره‌های پیامک",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )
        TextButton(onClick = { onDismiss(hasChanges) }) {
          Text(
            text = if (hasChanges) "اعمال" else "بستن",
            color = colors.systemBlue,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      AppleSegmentedControl(
        options = listOf(SenderFilterMode.BLOCKLIST, SenderFilterMode.ALLOWLIST),
        selected = mode,
        labelFor = { it.persianLabel },
        onSelect = { selected ->
          if (selected != mode) {
            mode = selected
            SmsSenderPrefs.setFilterMode(context, selected)
            hasChanges = true
            onChanged()
          }
        },
      )

      Text(
        text =
          if (mode == SenderFilterMode.BLOCKLIST) {
            "پیامک همه شماره‌های بانکی ثبت می‌شود؛ شماره‌های مسدودشده نادیده گرفته می‌شوند."
          } else {
            "فقط شماره‌های لیست مجاز خودکار ثبت می‌شوند؛ اگر شماره دیگری تراکنش بانکی بفرستد، از شما پرسیده می‌شود."
          },
        style = MaterialTheme.typography.bodySmall,
        color = colors.secondaryLabel,
        modifier = Modifier.padding(horizontal = 6.dp),
      )

      // Add Manual Sender Card
      AppleGroupedCard {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier.weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.secondaryFill)
                .padding(horizontal = 12.dp, vertical = 10.dp)
          ) {
            BasicTextField(
              value = manualInput,
              onValueChange = { manualInput = it },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.label),
              cursorBrush = SolidColor(colors.systemBlue),
              modifier = Modifier.fillMaxWidth(),
              decorationBox = { inner ->
                if (manualInput.isEmpty()) {
                  Text(
                    text = "شماره یا نام فرستنده (مثلاً 200040 یا MCI)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.tertiaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                inner()
              },
            )
          }
          Surface(
            onClick = {
              val added =
                if (mode == SenderFilterMode.BLOCKLIST) {
                  SmsSenderPrefs.addBlockedSender(context, manualInput)
                } else {
                  SmsSenderPrefs.addAllowedSender(context, manualInput)
                }
              if (added) {
                manualInput = ""
                refreshLists()
              }
            },
            shape = CircleShape,
            color =
              if (mode == SenderFilterMode.BLOCKLIST) colors.systemRed.copy(alpha = 0.14f)
              else colors.systemGreen.copy(alpha = 0.14f),
            contentColor =
              if (mode == SenderFilterMode.BLOCKLIST) colors.systemRed else colors.systemGreen,
          ) {
            Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "افزودن شماره",
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      // Active Saved List
      Column {
        AppleSectionHeader(
          title =
            if (mode == SenderFilterMode.BLOCKLIST) {
              "شماره‌های مسدود (${toPersianDigits(blockedSenders.size.toString())})"
            } else {
              "شماره‌های مجاز (${toPersianDigits(allowedSenders.size.toString())})"
            }
        )
        AppleGroupedCard {
          if (activeList.isEmpty()) {
            Text(
              text =
                if (mode == SenderFilterMode.BLOCKLIST) "هنوز شماره‌ای مسدود نشده است."
                else "هنوز شماره‌ای به لیست مجاز اضافه نشده است.",
              style = MaterialTheme.typography.bodyMedium,
              color = colors.secondaryLabel,
              modifier = Modifier.padding(16.dp),
            )
          } else {
            activeList.forEachIndexed { index, sender ->
              val isBlockMode = mode == SenderFilterMode.BLOCKLIST
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector =
                    if (isBlockMode) Icons.Rounded.Block else Icons.Rounded.CheckCircle,
                  contentDescription = null,
                  tint = if (isBlockMode) colors.systemRed else colors.systemGreen,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text = sender,
                  style = MaterialTheme.typography.bodyLarge,
                  color = colors.label,
                  modifier = Modifier.weight(1f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                IconButton(
                  onClick = {
                    if (isBlockMode) {
                      SmsSenderPrefs.removeBlockedSender(context, sender)
                    } else {
                      SmsSenderPrefs.removeAllowedSender(context, sender)
                    }
                    refreshLists()
                  }
                ) {
                  Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "حذف",
                    tint = colors.secondaryLabel,
                    modifier = Modifier.size(19.dp),
                  )
                }
              }
              if (index < activeList.lastIndex) {
                AppleHairlineDivider(insetStart = 44.dp)
              }
            }
          }
        }
      }

      // Recent Senders from SMS Inbox
      if (recentSenders.isNotEmpty()) {
        Column {
          AppleSectionHeader(title = "فرستنده‌های اخیر پیامک (۳۰ روز گذشته)")
          AppleGroupedCard {
            recentSenders.forEachIndexed { index, item ->
              val isInActiveList = item.normalizedAddress in activeList
              val isBlockMode = mode == SenderFilterMode.BLOCKLIST
              val chipColor =
                when {
                  isInActiveList && isBlockMode -> colors.systemRed
                  isInActiveList && !isBlockMode -> colors.systemGreen
                  else -> colors.systemBlue
                }
              val chipLabel =
                when {
                  isInActiveList && isBlockMode -> "مسدود شده"
                  !isInActiveList && isBlockMode -> "مسدود کن"
                  isInActiveList && !isBlockMode -> "مجاز"
                  else -> "مجاز کن"
                }

              val isExpanded = expandedSender == item.normalizedAddress
              val latestMessage = item.recentMessages.firstOrNull()

              Column(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable {
                      expandedSender = if (isExpanded) null else item.normalizedAddress
                    }
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      Text(
                        text = item.displayAddress,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      if (item.recentMessages.isNotEmpty()) {
                        Icon(
                          imageVector =
                            if (isExpanded) Icons.Rounded.ExpandLess
                            else Icons.Rounded.ExpandMore,
                          contentDescription = if (isExpanded) "بستن پیام‌ها" else "نمایش پیام‌ها",
                          tint = colors.tertiaryLabel,
                          modifier = Modifier.size(16.dp),
                        )
                      }
                    }
                    Text(
                      text = "${toPersianDigits(item.messageCount.toString())} پیامک",
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.secondaryLabel,
                    )
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Box(
                    modifier =
                      Modifier.clip(RoundedCornerShape(8.dp))
                        .background(
                          if (isInActiveList) chipColor.copy(alpha = 0.16f)
                          else colors.secondaryFill
                        )
                        .clickable {
                          if (isBlockMode) {
                            if (isInActiveList) {
                              SmsSenderPrefs.removeBlockedSender(context, item.normalizedAddress)
                            } else {
                              SmsSenderPrefs.addBlockedSender(context, item.normalizedAddress)
                            }
                          } else {
                            if (isInActiveList) {
                              SmsSenderPrefs.removeAllowedSender(context, item.normalizedAddress)
                            } else {
                              SmsSenderPrefs.addAllowedSender(context, item.normalizedAddress)
                            }
                          }
                          refreshLists()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                  ) {
                    Text(
                      text = chipLabel,
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.SemiBold,
                      color = chipColor,
                    )
                  }
                }

                // Always show a compact snippet of the latest message when collapsed
                if (!isExpanded && latestMessage != null) {
                  Text(
                    text = latestMessage.body.replace('\n', ' '),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryLabel,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                // Expanded view: show up to 3 most recent full messages with Jalali date + time
                if (isExpanded && item.recentMessages.isNotEmpty()) {
                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (msg in item.recentMessages) {
                      val localDate =
                        Instant.ofEpochMilli(msg.timestampMillis)
                          .atZone(ZoneId.systemDefault())
                          .toLocalDate()
                      val dateLabel =
                        "${JalaliCalendar.fromGregorian(localDate).formatShort()} • ${formatTime(msg.timestampMillis)}"
                      Column(
                        modifier =
                          Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.secondaryFill)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        Text(
                          text = dateLabel,
                          style = MaterialTheme.typography.labelSmall,
                          color = colors.tertiaryLabel,
                        )
                        Text(
                          text = msg.body,
                          style = MaterialTheme.typography.bodySmall,
                          color = colors.label,
                        )
                      }
                    }
                  }
                }
              }
              if (index < recentSenders.lastIndex) {
                AppleHairlineDivider(insetStart = 16.dp)
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}
