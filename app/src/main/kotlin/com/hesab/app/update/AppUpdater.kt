package com.hesab.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class ReleaseInfo(
  val versionTag: String,
  val releaseNotes: String,
  val apkDownloadUrl: String,
  val apkSizeBytes: Long,
  val htmlUrl: String,
)

sealed interface UpdateCheckResult {
  data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult
  data object UpToDate : UpdateCheckResult
  data class Error(val message: String) : UpdateCheckResult
}

@Serializable
private data class GitHubReleaseDto(
  @SerialName("tag_name") val tagName: String = "",
  @SerialName("body") val body: String = "",
  @SerialName("html_url") val htmlUrl: String = "https://github.com/erfuun/dakhl/releases",
  @SerialName("assets") val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
private data class GitHubAssetDto(
  @SerialName("name") val name: String = "",
  @SerialName("size") val size: Long = 0L,
  @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

object VersionComparator {
  fun parseVersion(raw: String): List<Int> {
    val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
    if (cleaned.isEmpty()) return listOf(0)
    return cleaned.split(".").map { part -> part.filter { it.isDigit() }.toIntOrNull() ?: 0 }
  }

  fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
    val remote = parseVersion(remoteVersion)
    val current = parseVersion(currentVersion)
    val maxLen = maxOf(remote.size, current.size)
    for (i in 0 until maxLen) {
      val r = remote.getOrElse(i) { 0 }
      val c = current.getOrElse(i) { 0 }
      if (r != c) return r > c
    }
    return false
  }
}

object AppUpdater {
  private const val LATEST_RELEASE_URL =
    "https://api.github.com/repos/erfuun/dakhl/releases/latest"

  private val json = Json { ignoreUnknownKeys = true }

  fun getInstalledVersionName(context: Context): String =
    try {
      context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
    } catch (_: Exception) {
      "1.0"
    }

  fun parseReleaseJson(jsonText: String): ReleaseInfo? {
    val dto =
      try {
        json.decodeFromString(GitHubReleaseDto.serializer(), jsonText)
      } catch (_: Exception) {
        return null
      }
    val tag = dto.tagName.trim()
    if (tag.isEmpty()) return null

    val apkAsset =
      dto.assets.firstOrNull {
        it.name.endsWith(".apk", ignoreCase = true) &&
          it.browserDownloadUrl.startsWith("https://")
      } ?: return null

    return ReleaseInfo(
      versionTag = tag,
      releaseNotes = dto.body.trim(),
      apkDownloadUrl = apkAsset.browserDownloadUrl,
      apkSizeBytes = apkAsset.size,
      htmlUrl = dto.htmlUrl,
    )
  }

  suspend fun checkForUpdate(currentVersion: String): UpdateCheckResult =
    withContext(Dispatchers.IO) {
      try {
        val connection =
          (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Dakhl-Android/$currentVersion")
          }
        try {
          val code = connection.responseCode
          if (code == HttpURLConnection.HTTP_NOT_FOUND) {
            return@withContext UpdateCheckResult.UpToDate
          }
          if (code !in 200..299) {
            return@withContext UpdateCheckResult.Error("خطا در بررسی نسخه جدید (کد $code)")
          }
          val body = connection.inputStream.bufferedReader().use { it.readText() }
          val release = parseReleaseJson(body) ?: return@withContext UpdateCheckResult.UpToDate
          if (VersionComparator.isNewer(release.versionTag, currentVersion)) {
            UpdateCheckResult.UpdateAvailable(release)
          } else {
            UpdateCheckResult.UpToDate
          }
        } finally {
          connection.disconnect()
        }
      } catch (_: Exception) {
        UpdateCheckResult.Error("عدم دسترسی به اینترنت برای بررسی بروزرسانی")
      }
    }

  fun openReleasePage(context: Context, release: ReleaseInfo) {
    val targetUrl =
      release.htmlUrl.takeIf { it.startsWith("https://") }
        ?: "https://github.com/erfuun/dakhl/releases"
    val intent =
      Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(intent)
  }
}
