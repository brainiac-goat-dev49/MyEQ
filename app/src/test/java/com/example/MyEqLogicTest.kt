package com.example

import com.example.data.local.BuiltInPresets
import com.example.data.model.EqPresetDocument
import com.example.data.remote.GitHubUpdateService
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MyEqLogicTest {

  @Test
  fun semverComparisonDetectsNewerReleases() {
    assertTrue(GitHubUpdateService.isNewerVersion("1.0", "v1.1.0"))
    assertTrue(GitHubUpdateService.isNewerVersion("1.0.0", "1.0.1"))
    assertFalse(GitHubUpdateService.isNewerVersion("1.2.0", "v1.2.0"))
    assertFalse(GitHubUpdateService.isNewerVersion("2.0", "1.9.9"))
  }

  @Test
  fun parsesGitHubRepoAndReleasesTagLatestUrl() {
    val fromUrl =
      GitHubUpdateService.parseGitHubTarget(
        "https://github.com/brainiac-goat-dev49/MyEQ/releases/tag/latest"
      )
    assertNotNull(fromUrl)
    assertEquals("brainiac-goat-dev49", fromUrl?.owner)
    assertEquals("MyEQ", fromUrl?.repo)
    assertEquals("latest", fromUrl?.explicitTag)

    val fromSlug = GitHubUpdateService.parseGitHubTarget("brainiac-goat-dev49/MyEQ")
    assertNotNull(fromSlug)
    assertEquals("brainiac-goat-dev49", fromSlug?.owner)
    assertEquals("MyEQ", fromSlug?.repo)
    assertNull(fromSlug?.explicitTag)
  }

  @Test
  fun extractsVersionFromRollingLatestReleaseTitleOrApk() {
    assertEquals(
      "1.2.0",
      GitHubUpdateService.extractSemverFromRelease("latest", "MyEQ v1.2.0", "app-release.apk"),
    )
    assertEquals(
      "1.4.2",
      GitHubUpdateService.extractSemverFromRelease("latest", "Latest Build", "MyEQ-v1.4.2.apk"),
    )
    assertEquals(
      "1.0.7",
      GitHubUpdateService.extractSemverFromRelease(
        "latest",
        "MyEQ v1.0.7 (Build #7)",
        "MyEQ.apk",
      ),
    )
  }

  @Test
  fun extractsMetaVersionAndCleansReleaseNotes() {
    val body =
      """
      <!-- MYEQ_META:version=1.0.12;versionCode=12 -->
      What's New in MyEQ v1.0.12 (Build 12):

      • Improved headphone auto-matching.
      """.trimIndent()

    assertEquals("1.0.12", GitHubUpdateService.extractMetaVersion(body))
    val cleaned = GitHubUpdateService.cleanReleaseNotes(body)
    assertNotNull(cleaned)
    assertFalse(cleaned!!.contains("MYEQ_META"))
    assertTrue(cleaned.contains("Improved headphone auto-matching."))
    assertTrue(GitHubUpdateService.isNewerVersion("1.0", "1.0.12"))
    assertFalse(GitHubUpdateService.isNewerVersion("1.0.12", "1.0.12"))
  }

  @Test
  fun eqDocumentRoundTripPreservesBandsAndBoost() {
    val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter(EqPresetDocument::class.java)

    val original =
      EqPresetDocument(
        name = "Sony XM5 Studio",
        bandsMb = listOf(400, 150, -50, 300, 500),
        bassBoost = 350,
        virtualizer = 250,
        volumeBoostMb = 450,
        recommendedCategory = "BLUETOOTH_OVER_EAR",
      )

    val json = adapter.toJson(original)
    val decoded = adapter.fromJson(json)

    assertEquals(original, decoded)
  }

  @Test
  fun builtInPresetsAllHaveFiveBandsInRange() {
    assertTrue(BuiltInPresets.defaults.isNotEmpty())
    BuiltInPresets.defaults.forEach { preset ->
      assertEquals(5, preset.bandLevelsMb.size)
      preset.bandLevelsMb.forEach { level ->
        assertTrue(level in -1500..1500)
      }
      assertTrue(preset.bassBoost in 0..1000)
      assertTrue(preset.virtualizer in 0..1000)
      assertTrue(preset.volumeBoostMb in 0..1500)
    }
  }
}
