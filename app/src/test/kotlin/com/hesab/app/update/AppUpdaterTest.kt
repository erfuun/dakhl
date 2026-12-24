package com.hesab.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
  @Test
  fun comparesSemanticVersionsCorrectly() {
    assertTrue(VersionComparator.isNewer("v1.1.0", "1.0"))
    assertTrue(VersionComparator.isNewer("1.0.1", "1.0"))
    assertTrue(VersionComparator.isNewer("v1.10.0", "1.2.0"))
    assertTrue(VersionComparator.isNewer("2.0.0", "1.9.9"))

    assertFalse(VersionComparator.isNewer("1.0.0", "1.0"))
    assertFalse(VersionComparator.isNewer("v1.0", "1.0.0"))
    assertFalse(VersionComparator.isNewer("v0.9.5", "1.0"))
  }

  @Test
  fun parsesGitHubReleaseJsonWithApkAsset() {
    val json =
      """
      {
        "tag_name": "v1.2.0",
        "html_url": "https://github.com/erfuun/dakhl/releases/tag/v1.2.0",
        "body": "رفع باگ‌ها و بهبود سرعت",
        "assets": [
          {
            "name": "checksums.txt",
            "size": 128,
            "browser_download_url": "https://github.com/erfuun/dakhl/releases/download/v1.2.0/checksums.txt"
          },
          {
            "name": "dakhl-v1.2.0.apk",
            "size": 18500000,
            "browser_download_url": "https://github.com/erfuun/dakhl/releases/download/v1.2.0/dakhl-v1.2.0.apk"
          }
        ]
      }
      """
        .trimIndent()

    val info = AppUpdater.parseReleaseJson(json)
    assertNotNull(info)
    assertEquals("v1.2.0", info!!.versionTag)
    assertEquals("رفع باگ‌ها و بهبود سرعت", info.releaseNotes)
    assertEquals(18_500_000L, info.apkSizeBytes)
    assertEquals(
      "https://github.com/erfuun/dakhl/releases/download/v1.2.0/dakhl-v1.2.0.apk",
      info.apkDownloadUrl,
    )
  }

  @Test
  fun returnsNullWhenReleaseHasNoApkAsset() {
    val json =
      """
      {
        "tag_name": "v1.2.0",
        "body": "Source only",
        "assets": [
          {
            "name": "notes.txt",
            "size": 100,
            "browser_download_url": "https://github.com/erfuun/dakhl/releases/download/v1.2.0/notes.txt"
          }
        ]
      }
      """
        .trimIndent()

    assertNull(AppUpdater.parseReleaseJson(json))
  }
}
