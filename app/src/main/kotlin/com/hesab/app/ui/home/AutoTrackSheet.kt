package com.hesab.app.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hesab.app.HesabApplication
import com.hesab.app.data.SmsSyncResult
import com.hesab.app.quicknote.QuickNotePrefs
import com.hesab.app.sms.AutoTrackPrefs
import com.hesab.app.sms.BankMessageReading
import com.hesab.app.sms.BankSmsParser
import com.hesab.app.sms.MessageOrigin
import com.hesab.app.sms.SenderFilterMode
import com.hesab.app.sms.SmsInboxScanner
import com.hesab.app.sms.SmsSenderPrefs
import com.hesab.app.ui.components.AppleGroupedCard
import com.hesab.app.ui.components.AppleHairlineDivider
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.update.AppUpdater
import com.hesab.app.util.toPersianDigits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoTrackSheet(
  onDismiss: () -> Unit,
  onStatusChanged: () -> Unit,
  onOpenUpdate: () -> Unit,
  onReviewMessages: () -> Unit,
  onMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val app = context.applicationContext as HesabApplication
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = AppleTheme.colors

  var hasReceiveSmsPermission by remember {
    mutableStateOf(AutoTrackPrefs.hasReceiveSmsPermission(context))
  }
  var hasSmsPermission by remember { mutableStateOf(AutoTrackPrefs.hasSmsPermissions(context)) }
  var isSmsEnabled by remember { mutableStateOf(AutoTrackPrefs.isEnabled(context)) }
  var hasNotificationAccess by remember {
    mutableStateOf(AutoTrackPrefs.hasNotificationAccess(context))
  }
  var isNotificationEnabled by remember {
    mutableStateOf(AutoTrackPrefs.isNotificationEnabled(context))
  }
  var hasPostNotificationPermission by remember {
    mutableStateOf(QuickNotePrefs.hasPostNotificationPermission(context))
  }
  var isQuickNoteEnabled by remember {
    mutableStateOf(QuickNotePrefs.isNotificationEnabled(context))
  }
  var isNightlyReminderEnabled by remember {
    mutableStateOf(QuickNotePrefs.isNightlyReminderEnabled(context))
  }
  var hasOverlayPermission by remember {
    mutableStateOf(QuickNotePrefs.hasOverlayPermission(context))
  }
  var isOverlayEnabled by remember { mutableStateOf(QuickNotePrefs.isOverlayEnabled(context)) }
  var isScanning by remember { mutableStateOf(false) }
  var pastedSms by remember { mutableStateOf("") }
  var showSenderManager by remember { mutableStateOf(false) }
  var senderSummary by remember { mutableStateOf(buildSenderFilterSummary(context)) }

  // The setting to turn on once notifications are allowed. It stays off if they are denied.
  var settingAwaitingPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
  val postNotificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      hasPostNotificationPermission = QuickNotePrefs.hasPostNotificationPermission(context)
      if (hasPostNotificationPermission) {
        settingAwaitingPermission?.invoke()
      } else {
        onMessage("برای نمایش اعلان، دسترسی اعلان لازم است.")
      }
      settingAwaitingPermission = null
    }

  fun withNotificationPermission(turnOn: () -> Unit) {
    if (hasPostNotificationPermission) {
      turnOn()
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      settingAwaitingPermission = turnOn
      postNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  fun setNightlyReminderEnabled(enabled: Boolean) {
    QuickNotePrefs.setNightlyReminderEnabled(context, enabled)
    isNightlyReminderEnabled = enabled
  }

  fun setQuickNoteEnabled(enabled: Boolean) {
    QuickNotePrefs.setNotificationEnabled(context, enabled)
    isQuickNoteEnabled = enabled
  }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      hasReceiveSmsPermission = AutoTrackPrefs.hasReceiveSmsPermission(context)
      hasSmsPermission = AutoTrackPrefs.hasSmsPermissions(context)
      if (hasReceiveSmsPermission) {
        AutoTrackPrefs.setEnabled(context, true)
        isSmsEnabled = true
        onStatusChanged()
        onMessage("ردیابی خودکار پیامک بانکی فعال شد.")
      } else {
        onMessage("برای ثبت خودکار پیامک، دسترسی پیامک لازم است.")
      }
    }

  // Syncing only needs the permissions. Unlike the switch, it doesn't turn on live tracking.
  val syncPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      hasReceiveSmsPermission = AutoTrackPrefs.hasReceiveSmsPermission(context)
      hasSmsPermission = AutoTrackPrefs.hasSmsPermissions(context)
      onStatusChanged()
      if (!hasSmsPermission) {
        onMessage("برای همگام‌سازی پیامک‌ها، دسترسی پیامک لازم است.")
      }
    }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        hasPostNotificationPermission = QuickNotePrefs.hasPostNotificationPermission(context)
        hasOverlayPermission = QuickNotePrefs.hasOverlayPermission(context)
        hasNotificationAccess = AutoTrackPrefs.hasNotificationAccess(context)
        hasReceiveSmsPermission = AutoTrackPrefs.hasReceiveSmsPermission(context)
        hasSmsPermission = AutoTrackPrefs.hasSmsPermissions(context)
        onStatusChanged()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
        Spacer(modifier = Modifier.width(56.dp))
        Text(
          text = "ردیابی خودکار",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )
        TextButton(onClick = onDismiss) {
          Text(
            text = "بستن",
            color = colors.systemBlue,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      AppleGroupedCard {
        // 1. Bank SMS Auto-Track
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.systemGreen.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Sms,
              contentDescription = null,
              tint = colors.systemGreen,
              modifier = Modifier.size(20.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "ثبت خودکار از پیامک بانکی",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.label,
            )
            Text(
              text =
                if (hasReceiveSmsPermission && isSmsEnabled) "فعال برای پیامک‌های جدید"
                else "پیامک برداشت و واریز را خودکار ثبت می‌کند",
              style = MaterialTheme.typography.bodySmall,
              color = colors.secondaryLabel,
            )
          }
          Switch(
            checked = hasReceiveSmsPermission && isSmsEnabled,
            onCheckedChange = { checked ->
              if (checked && !hasReceiveSmsPermission) {
                permissionLauncher.launch(
                  arrayOf(
                    Manifest.permission.RECEIVE_SMS,
                    Manifest.permission.READ_SMS,
                  )
                )
              } else {
                AutoTrackPrefs.setEnabled(context, checked)
                isSmsEnabled = checked
                onStatusChanged()
              }
            },
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.systemGreen,
              ),
          )
        }

        AppleHairlineDivider(insetStart = 66.dp)

        // 2. Notification Auto-Track (Bank apps + SMS notifications)
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.systemGreen.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.NotificationsActive,
              contentDescription = null,
              tint = colors.systemGreen,
              modifier = Modifier.size(20.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "ثبت خودکار از اعلان‌های بانکی",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.label,
            )
            Text(
              text =
                if (hasNotificationAccess && isNotificationEnabled)
                  "فعال برای اعلان اپ‌های بانکی و پیامک‌ها"
                else "اعلان اپ‌های بانکی (بلوبانک، ویپاد و...) را خودکار ثبت می‌کند",
              style = MaterialTheme.typography.bodySmall,
              color = colors.secondaryLabel,
            )
          }
          Switch(
            checked = hasNotificationAccess && isNotificationEnabled,
            onCheckedChange = { checked ->
              if (checked && !hasNotificationAccess) {
                AutoTrackPrefs.setNotificationEnabled(context, true)
                isNotificationEnabled = true
                AutoTrackPrefs.openNotificationListenerSettings(context)
                onMessage("در تنظیمات اندروید، دسترسی اعلان را برای Dakhl فعال کنید.")
              } else {
                AutoTrackPrefs.setNotificationEnabled(context, checked)
                isNotificationEnabled = checked
                onStatusChanged()
              }
            },
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.systemGreen,
              ),
          )
        }

        AppleHairlineDivider(insetStart = 66.dp)

        // 3. Sync Last 30 Days SMS Inbox
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable(enabled = !isScanning) {
                if (!hasSmsPermission) {
                  syncPermissionLauncher.launch(
                    arrayOf(
                      Manifest.permission.RECEIVE_SMS,
                      Manifest.permission.READ_SMS,
                    )
                  )
                } else {
                  isScanning = true
                  scope.launch {
                    val result = SmsInboxScanner.syncRecentBankSms(context, app.repository)
                    isScanning = false
                    onMessage(formatSmsSyncSummary(result))
                    onDismiss()
                  }
                }
              }
              .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.systemBlue.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            if (isScanning) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = colors.systemBlue,
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.MarkEmailRead,
                contentDescription = null,
                tint = colors.systemBlue,
                modifier = Modifier.size(20.dp),
              )
            }
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "همگام‌سازی پیامک‌های ۳۰ روز اخیر",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.systemBlue,
            )
            Text(
              text = "تراکنش‌های جدید را اضافه، تغییرات را بروزرسانی و موارد غیرمجاز را حذف می‌کند",
              style = MaterialTheme.typography.bodySmall,
              color = colors.secondaryLabel,
            )
          }
        }

        AppleHairlineDivider(insetStart = 66.dp)

        // 4. Manage Allowed / Blocked SMS Senders
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable { showSenderManager = true }
              .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.systemOrange.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Tune,
              contentDescription = null,
              tint = colors.systemOrange,
              modifier = Modifier.size(20.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "مدیریت شماره‌های پیامک",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.label,
            )
            Text(
              text = senderSummary,
              style = MaterialTheme.typography.bodySmall,
              color = colors.secondaryLabel,
            )
          }
          Icon(
            imageVector = Icons.Rounded.ChevronLeft,
            contentDescription = null,
            tint = colors.tertiaryLabel,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      // Quick Note Card
      AppleGroupedCard {
        // Notification for a new expense
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.systemBlue.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.NotificationsNone,
              contentDescription = null,
              tint = colors.systemBlue,
              modifier = Modifier.size(20.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "اعلان یادداشت سریع",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.label,
            )
            Text(
              text =
                if (isQuickNoteEnabled && !hasPostNotificationPermission)
                  "اعلان‌های Dakhl در تنظیمات اندروید بسته است"
                else "پس از ثبت خودکار هر هزینه، اعلانی برای نوشتن یادداشت نشان می‌دهد",
              style = MaterialTheme.typography.bodySmall,
              color = colors.secondaryLabel,
            )
          }
          Switch(
            checked = isQuickNoteEnabled,
            onCheckedChange = { checked ->
              if (checked) withNotificationPermission { setQuickNoteEnabled(true) }
              else setQuickNoteEnabled(false)
            },
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.systemGreen,
              ),
          )
        }

        AppleHairlineDivider(insetStart = 66.dp)

        // 9 PM reminder for expenses without a note
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.systemOrange.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Alarm,
              contentDescription = null,
              tint = colors.systemOrange,
              modifier = Modifier.size(20.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "یادآوری شبانه ساعت ۲۱:۰۰",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.label,
            )
            Text(
              text =
                if (isNightlyReminderEnabled && !hasPostNotificationPermission)
                  "اعلان‌های Dakhl در تنظیمات اندروید بسته است"
                else "اگر هزینه‌های امروز بدون یادداشت باشند ساعت ۹ شب یادآوری می‌کند",
              style = MaterialTheme.typography.bodySmall,
              color = colors.secondaryLabel,
            )
          }
          Switch(
            checked = isNightlyReminderEnabled,
            onCheckedChange = { checked ->
              if (checked) withNotificationPermission { setNightlyReminderEnabled(true) }
              else setNightlyReminderEnabled(false)
            },
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.systemGreen,
              ),
          )
        }

        AppleHairlineDivider(insetStart = 66.dp)

        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.systemIndigo.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Bolt,
              contentDescription = null,
              tint = colors.systemIndigo,
              modifier = Modifier.size(20.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "پاپ‌آپ بالای صفحه",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.label,
            )
            Text(
              text =
                if (hasOverlayPermission && isOverlayEnabled)
                  "هنگام روشن بودن گوشی، برای ثبت فوری یادداشت ظاهر می‌شود"
                else if (!hasOverlayPermission)
                  "نیاز به مجوز نمایش روی سایر برنامه‌ها دارد"
                else "غیرفعال است",
              style = MaterialTheme.typography.bodySmall,
              color = colors.secondaryLabel,
            )
          }
          Switch(
            checked = hasOverlayPermission && isOverlayEnabled,
            onCheckedChange = { checked ->
              QuickNotePrefs.setOverlayEnabled(context, checked)
              isOverlayEnabled = checked
              if (checked && !hasOverlayPermission) {
                QuickNotePrefs.openOverlaySettings(context)
                onMessage("مجوز نمایش روی سایر برنامه‌ها را برای Dakhl فعال کنید.")
              }
            },
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.systemGreen,
              ),
          )
        }
      }

      // Paste Bank SMS Card
      AppleGroupedCard {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier =
                Modifier.size(34.dp)
                  .clip(RoundedCornerShape(9.dp))
                  .background(colors.systemBlue.copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentPaste,
                contentDescription = null,
                tint = colors.systemBlue,
                modifier = Modifier.size(18.dp),
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text(
                text = "ثبت سریع از متن پیامک",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.label,
              )
              Text(
                text = "متن پیامک بانکی را جای‌گذاری کنید تا خودکار تحلیل و ثبت شود",
                style = MaterialTheme.typography.bodySmall,
                color = colors.secondaryLabel,
              )
            }
          }

          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.secondaryFill)
                .padding(12.dp)
          ) {
            BasicTextField(
              value = pastedSms,
              onValueChange = { pastedSms = it },
              minLines = 3,
              maxLines = 5,
              textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.label),
              cursorBrush = SolidColor(colors.systemBlue),
              modifier = Modifier.fillMaxWidth(),
              decorationBox = { inner ->
                if (pastedSms.isEmpty()) {
                  Text(
                    text = "متن پیامک بانکی را اینجا وارد کنید...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.tertiaryLabel,
                  )
                }
                inner()
              },
            )
          }

          Button(
            onClick = {
              val text = pastedSms
              val reading =
                BankSmsParser.read(
                  sender = "",
                  body = text,
                  timestampMillis = System.currentTimeMillis(),
                  origin = MessageOrigin.PASTED,
                )
              scope.launch {
                // The message may already be waiting for an answer, with its real time and sender
                val key = BankSmsParser.messageKey(text)
                val isWaiting =
                  app.repository.getPendingUncertainMessages().any { it.messageKey == key }
                when {
                  isWaiting ||
                    (reading is BankMessageReading.Unsure &&
                      app.repository.addUncertainMessage("", text, reading)) -> {
                    onDismiss()
                    onReviewMessages()
                  }
                  reading == BankMessageReading.NotTransaction ->
                    onMessage("تراکنش بانکی معتبری در این متن شناسایی نشد.")
                  reading is BankMessageReading.Transaction &&
                    app.repository.saveParsedSmsTransaction(reading.parsed) -> {
                    onMessage("تراکنش با موفقیت تحلیل و ثبت شد.")
                    onDismiss()
                  }
                  else -> onMessage("این پیام قبلاً ثبت یا بررسی شده است.")
                }
              }
            },
            enabled = pastedSms.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = colors.systemBlue,
                contentColor = Color.White,
              ),
          ) {
            Text(
              text = "تحلیل و ثبت تراکنش",
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Lock,
          contentDescription = null,
          tint = colors.secondaryLabel,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = "همه پیامک‌ها و اعلان‌ها فقط روی گوشی شما پردازش می‌شوند و هیچ اطلاعاتی به بیرون ارسال نمی‌شود.",
          style = MaterialTheme.typography.bodySmall,
          color = colors.secondaryLabel,
        )
      }

      AppleGroupedCard {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable {
                onDismiss()
                onOpenUpdate()
              }
              .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.systemIndigo.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.SystemUpdate,
              contentDescription = null,
              tint = colors.systemIndigo,
              modifier = Modifier.size(20.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "بروزرسانی برنامه",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.label,
            )
            Text(
              text = "نسخه فعلی: ${toPersianDigits(AppUpdater.getInstalledVersionName(context))}",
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

      Spacer(modifier = Modifier.height(20.dp))
    }
  }

  if (showSenderManager) {
    SenderManagerSheet(
      onDismiss = { hasChanges ->
        showSenderManager = false
        if (hasChanges) {
          isScanning = true
          val appContext = context.applicationContext
          CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            try {
              val result = SmsInboxScanner.syncRecentBankSms(appContext, app.repository)
              onMessage(formatSmsSyncSummary(result))
            } finally {
              isScanning = false
            }
          }
        }
      },
      onChanged = { senderSummary = buildSenderFilterSummary(context) },
    )
  }
}

internal fun formatSmsSyncSummary(result: SmsSyncResult): String {
  if (!result.hasChanges) {
    return "تغییری در تراکنش‌ها لازم نبود."
  }
  val parts = buildList {
    if (result.added > 0) add("${toPersianDigits(result.added.toString())} افزوده")
    if (result.updated > 0) add("${toPersianDigits(result.updated.toString())} بروزرسانی")
    if (result.removed > 0) add("${toPersianDigits(result.removed.toString())} حذف")
    if (result.uncertain > 0) {
      add("${toPersianDigits(result.uncertain.toString())} پیام نیازمند تأیید")
    }
  }
  return "همگام‌سازی انجام شد: ${parts.joinToString("، ")}."
}

private fun buildSenderFilterSummary(context: android.content.Context): String {
  val mode = SmsSenderPrefs.getFilterMode(context)
  return when (mode) {
    SenderFilterMode.BLOCKLIST -> {
      val count = SmsSenderPrefs.getBlockedSenders(context).size
      if (count == 0) "همه شماره‌ها فعال (بدون مسدودی)"
      else "همه شماره‌ها به‌جز ${toPersianDigits(count.toString())} شماره مسدود"
    }
    SenderFilterMode.ALLOWLIST -> {
      val count = SmsSenderPrefs.getAllowedSenders(context).size
      "فقط ${toPersianDigits(count.toString())} شماره مجاز"
    }
  }
}
