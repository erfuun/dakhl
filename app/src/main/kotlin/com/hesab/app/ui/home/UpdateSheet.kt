package com.hesab.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.hesab.app.ui.components.AppleGroupedCard
import com.hesab.app.ui.components.AppleHairlineDivider
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.update.AppUpdater
import com.hesab.app.update.ReleaseInfo
import com.hesab.app.update.UpdateCheckResult
import com.hesab.app.util.toPersianDigits
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSheet(
  initialRelease: ReleaseInfo?,
  onDismiss: () -> Unit,
  onMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = AppleTheme.colors
  val currentVersion = remember { AppUpdater.getInstalledVersionName(context) }

  var isChecking by remember { mutableStateOf(initialRelease == null) }
  var availableRelease by remember { mutableStateOf(initialRelease) }
  var statusError by remember { mutableStateOf<String?>(null) }
  var isDownloading by remember { mutableStateOf(false) }
  var downloadProgress by remember { mutableFloatStateOf(0f) }

  fun triggerCheck() {
    scope.launch {
      isChecking = true
      statusError = null
      when (val result = AppUpdater.checkForUpdate(currentVersion)) {
        is UpdateCheckResult.UpdateAvailable -> {
          availableRelease = result.release
        }
        UpdateCheckResult.UpToDate -> {
          availableRelease = null
        }
        is UpdateCheckResult.Error -> {
          statusError = result.message
        }
      }
      isChecking = false
    }
  }

  LaunchedEffect(Unit) {
    if (initialRelease == null) {
      triggerCheck()
    }
  }

  ModalBottomSheet(
    onDismissRequest = { if (!isDownloading) onDismiss() },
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
          text = "بروزرسانی برنامه",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )
        TextButton(onClick = onDismiss, enabled = !isDownloading) {
          Text("بستن", color = colors.systemBlue, fontWeight = FontWeight.SemiBold)
        }
      }

      AppleGroupedCard {
        Row(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val hasUpdate = availableRelease != null
          val badgeColor = if (hasUpdate) colors.systemBlue else colors.systemGreen
          Box(
            modifier =
              Modifier.size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(badgeColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            if (isChecking) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = colors.systemBlue,
              )
            } else {
              Icon(
                imageVector = if (hasUpdate) Icons.Rounded.SystemUpdate else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(24.dp),
              )
            }
          }
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                when {
                  isChecking -> "در حال بررسی نسخه جدید..."
                  statusError != null -> statusError!!
                  availableRelease != null -> "نسخه ${availableRelease!!.versionTag} آماده نصب است"
                  else -> "برنامه به‌روز است"
                },
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.SemiBold,
              color = colors.label,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = "نسخه فعلی: ${toPersianDigits(currentVersion)}",
              style = MaterialTheme.typography.bodySmall,
              color = colors.secondaryLabel,
            )
          }
        }

        val release = availableRelease
        if (release != null) {
          if (release.releaseNotes.isNotBlank()) {
            AppleHairlineDivider(insetStart = 16.dp)
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
              Text(
                text = "تغییرات این نسخه",
                style = MaterialTheme.typography.labelMedium,
                color = colors.secondaryLabel,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Box(
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState())
              ) {
                Text(
                  text = release.releaseNotes,
                  style = MaterialTheme.typography.bodyMedium,
                  color = colors.label,
                )
              }
            }
          }

          if (isDownloading) {
            AppleHairlineDivider(insetStart = 16.dp)
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              val pct = (downloadProgress * 100f).roundToInt()
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "در حال دانلود بروزرسانی...",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.secondaryLabel,
                )
                Text(
                  text = "${toPersianDigits(pct.toString())}٪",
                  style = MaterialTheme.typography.bodySmall,
                  fontWeight = FontWeight.SemiBold,
                  color = colors.systemBlue,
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
                    Modifier.fillMaxWidth(downloadProgress.coerceIn(0.02f, 1f))
                      .height(6.dp)
                      .clip(CircleShape)
                      .background(colors.systemBlue)
                )
              }
            }
          }
        }
      }

      val release = availableRelease
      if (release != null) {
        Button(
          onClick = {
            if (!AppUpdater.canInstallPackages(context)) {
              onMessage("لطفاً اجازه نصب از منابع ناشناس را برای «دخل» فعال کنید و دوباره بزنید.")
              AppUpdater.openUnknownSourcesSettings(context)
              return@Button
            }
            scope.launch {
              isDownloading = true
              downloadProgress = 0f
              try {
                val apk =
                  AppUpdater.downloadApk(context, release.apkDownloadUrl) { progress ->
                    downloadProgress = progress
                  }
                isDownloading = false
                AppUpdater.installApk(context, apk)
                onDismiss()
              } catch (_: Exception) {
                isDownloading = false
                statusError = "دانلود بروزرسانی ناموفق بود. دوباره تلاش کنید."
              }
            }
          },
          enabled = !isDownloading,
          modifier = Modifier.fillMaxWidth().height(48.dp),
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colors.systemBlue,
              contentColor = Color.White,
            ),
        ) {
          Text(
            text = if (isDownloading) "در حال دانلود..." else "دانلود و نصب بروزرسانی",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      } else if (!isChecking) {
        Button(
          onClick = { triggerCheck() },
          modifier = Modifier.fillMaxWidth().height(48.dp),
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colors.systemBlue.copy(alpha = 0.14f),
              contentColor = colors.systemBlue,
            ),
        ) {
          Text(
            text = "بررسی مجدد",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }

      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}
