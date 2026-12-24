package com.hesab.app.ui.home

import android.Manifest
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SystemUpdate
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hesab.app.HesabApplication
import com.hesab.app.sms.AutoTrackPrefs
import com.hesab.app.sms.SmsInboxScanner
import com.hesab.app.ui.components.AppleGroupedCard
import com.hesab.app.ui.components.AppleHairlineDivider
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.update.AppUpdater
import com.hesab.app.util.toPersianDigits
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoTrackSheet(
  onDismiss: () -> Unit,
  onStatusChanged: () -> Unit,
  onOpenUpdate: () -> Unit,
  onMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val app = context.applicationContext as HesabApplication
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = AppleTheme.colors

  var hasPermission by remember { mutableStateOf(AutoTrackPrefs.hasSmsPermissions(context)) }
  var isEnabled by remember { mutableStateOf(AutoTrackPrefs.isEnabled(context)) }
  var isScanning by remember { mutableStateOf(false) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      hasPermission = AutoTrackPrefs.hasSmsPermissions(context)
      if (hasPermission) {
        AutoTrackPrefs.setEnabled(context, true)
        isEnabled = true
        onStatusChanged()
        onMessage("ردیابی خودکار پیامک بانکی فعال شد.")
      } else {
        onMessage("برای ثبت خودکار، دسترسی پیامک لازم است.")
      }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colors.groupedBackground,
    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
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
                if (hasPermission && isEnabled) "فعال برای پیامک‌های جدید"
                else "پیامک برداشت و واریز را خودکار ثبت می‌کند",
              style = MaterialTheme.typography.bodySmall,
              color = colors.secondaryLabel,
            )
          }
          Switch(
            checked = hasPermission && isEnabled,
            onCheckedChange = { checked ->
              if (checked && !hasPermission) {
                permissionLauncher.launch(
                  arrayOf(
                    Manifest.permission.RECEIVE_SMS,
                    Manifest.permission.READ_SMS,
                  )
                )
              } else {
                AutoTrackPrefs.setEnabled(context, checked)
                isEnabled = checked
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

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable(enabled = !isScanning) {
                if (!hasPermission) {
                  permissionLauncher.launch(
                    arrayOf(
                      Manifest.permission.RECEIVE_SMS,
                      Manifest.permission.READ_SMS,
                    )
                  )
                } else {
                  isScanning = true
                  scope.launch {
                    val count = SmsInboxScanner.scanRecentBankSms(context, app.repository)
                    isScanning = false
                    val msg =
                      if (count > 0) {
                        "${toPersianDigits(count.toString())} تراکنش جدید از پیامک‌ها ثبت شد."
                      } else {
                        "تراکنش جدیدی در پیامک‌های ۳۰ روز اخیر پیدا نشد."
                      }
                    onMessage(msg)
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
              text = "اسکن پیامک‌های ۳۰ روز اخیر",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.systemBlue,
            )
            Text(
              text = "تراکنش‌های تکراری به‌صورت خودکار نادیده گرفته می‌شوند",
              style = MaterialTheme.typography.bodySmall,
              color = colors.secondaryLabel,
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
          text = "همه پیامک‌ها فقط روی گوشی شما پردازش می‌شوند و هیچ اطلاعاتی به بیرون ارسال نمی‌شود.",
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
}
