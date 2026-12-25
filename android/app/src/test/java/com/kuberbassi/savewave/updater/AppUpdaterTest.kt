package com.kuberbassi.savewave.updater

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun semverComparisonHandlesTagsAndMultiDigit() {
        assertTrue(AppUpdater.isNewerVersion("2.0.4", "v2.0.5"))
        assertTrue(AppUpdater.isNewerVersion("2.0.9", "v2.0.10"))
        assertTrue(AppUpdater.isNewerVersion("2.0.4", "v2.1.0-beta.1"))
        assertFalse(AppUpdater.isNewerVersion("2.0.4", "v2.0.4"))
        assertFalse(AppUpdater.isNewerVersion("2.1.0", "v2.0.9"))
        assertFalse(AppUpdater.isNewerVersion("2.0.4", "invalid"))
    }

    @Test
    fun selectApkAssetPrefersUniversalApkAndParsesDigest() {
        val assets = JSONArray().apply {
            put(
                JSONObject()
                    .put("name", "Savewave-2.0.5-android-arm64.apk")
                    .put("browser_download_url", "https://github.com/kuberbassi/savewave/releases/download/v2.0.5/Savewave-2.0.5-android-arm64.apk")
                    .put("size", 10L)
            )
            put(
                JSONObject()
                    .put("name", "Savewave-2.0.5-android-universal.apk")
                    .put("browser_download_url", "https://github.com/kuberbassi/savewave/releases/download/v2.0.5/Savewave-2.0.5-android-universal.apk")
                    .put("size", 20L)
                    .put("digest", "sha256:ABCDEF123456")
            )
        }
        val picked = AppUpdater.selectApkAsset(assets)!!
        assertEquals("Savewave-2.0.5-android-universal.apk", picked.name)
        assertEquals(20L, picked.size)
        assertEquals("abcdef123456", picked.sha256Digest)
    }

    @Test
    fun downloadUrlAllowlistRejectsUntrustedOrigins() {
        assertTrue(
            AppUpdater.isAllowedDownloadUrl(
                "https://github.com/kuberbassi/savewave/releases/download/v2.0.5/Savewave-2.0.5-android-universal.apk"
            )
        )
        assertTrue(
            AppUpdater.isAllowedDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/123"
            )
        )
        assertFalse(
            AppUpdater.isAllowedDownloadUrl(
                "https://github.com/other/repo/releases/download/v2.0.5/app.apk"
            )
        )
        assertFalse(AppUpdater.isAllowedDownloadUrl("https://evil.example.com/app.apk"))
        assertFalse(
            AppUpdater.isAllowedDownloadUrl(
                "http://github.com/kuberbassi/savewave/releases/download/v2.0.5/app.apk"
            )
        )
    }

    @Test
    fun checksumManifestLookupMatchesAssetName() {
        val hash = "a".repeat(64)
        val manifest = "${"b".repeat(64)}  Savewave-2.0.5-windows-x64-setup.exe\n$hash  Savewave-2.0.5-android-universal.apk\n"
        assertEquals(hash, AppUpdater.findChecksumInManifest(manifest, "Savewave-2.0.5-android-universal.apk"))
        assertNull(AppUpdater.findChecksumInManifest(manifest, "Savewave-9.9.9-android-universal.apk"))
    }
}
