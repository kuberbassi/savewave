package com.kuberbassi.savewave.updater

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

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
        assertTrue(
            AppUpdater.isAllowedDownloadUrl(
                "https://release-assets.githubusercontent.com/github-production-release-asset/456"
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
        val manifest = "${"b".repeat(64)}  Savewave-2.0.5-windows-x64-setup.exe\n$hash *release/Savewave-2.0.5-android-universal.apk\n"
        assertEquals(hash, AppUpdater.findChecksumInManifest(manifest, "Savewave-2.0.5-android-universal.apk"))
        assertNull(AppUpdater.findChecksumInManifest(manifest, "Savewave-9.9.9-android-universal.apk"))
    }

    @Test
    fun embeddedEd25519PublicKeyHasValidSpkiHeader() {
        val spki = AppUpdater.decodeSpkiPublicKey(AppUpdater.UPDATE_SIGNING_PUBLIC_KEY_B64)
        assertEquals(44, spki.size)
        assertTrue(spki.copyOfRange(0, 12).contentEquals(AppUpdater.ED25519_SPKI_PREFIX))
    }

    @Test
    fun resolveExpectedSha256VerifiesEd25519FirstAndRejectsTampering() {
        val kpg = KeyPairGenerator.getInstance("Ed25519")
        val kp = kpg.generateKeyPair()
        val pubB64 = Base64.getEncoder().encodeToString(kp.public.encoded)
        val expectedHash = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val manifest = "$expectedHash  Savewave-2.0.12-android-universal.apk\n".toByteArray(Charsets.UTF_8)

        val signer = Signature.getInstance("Ed25519")
        signer.initSign(kp.private)
        signer.update(manifest)
        val sigB64 = Base64.getEncoder().encodeToString(signer.sign())

        val jvmVerifier: (ByteArray, ByteArray, ByteArray) -> Boolean = { msg, sig, spkiDer ->
            val pub = KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(spkiDer))
            val verifier = Signature.getInstance("Ed25519")
            verifier.initVerify(pub)
            verifier.update(msg)
            verifier.verify(sig)
        }

        assertEquals(
            expectedHash,
            AppUpdater.resolveExpectedSha256(
                manifest,
                sigB64,
                "Savewave-2.0.12-android-universal.apk",
                pubB64,
                jvmVerifier,
            ),
        )
        assertThrows(IllegalStateException::class.java) {
            AppUpdater.resolveExpectedSha256(
                "tampered".toByteArray(Charsets.UTF_8),
                sigB64,
                "Savewave-2.0.12-android-universal.apk",
                pubB64,
                jvmVerifier,
            )
        }
        assertThrows(IllegalStateException::class.java) {
            AppUpdater.resolveExpectedSha256(
                manifest,
                "not-base64!!!",
                "Savewave-2.0.12-android-universal.apk",
                pubB64,
                jvmVerifier,
            )
        }
        assertThrows(IllegalStateException::class.java) {
            AppUpdater.resolveExpectedSha256(
                manifest,
                sigB64,
                "Savewave-2.0.12-android-universal.apk",
                AppUpdater.UPDATE_SIGNING_PUBLIC_KEY_B64,
                jvmVerifier,
            )
        }
        assertThrows(IllegalStateException::class.java) {
            AppUpdater.resolveExpectedSha256(
                manifest,
                sigB64,
                "Missing.apk",
                pubB64,
                jvmVerifier,
            )
        }
    }
}
