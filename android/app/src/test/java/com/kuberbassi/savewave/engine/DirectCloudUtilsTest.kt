package com.kuberbassi.savewave.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectCloudUtilsTest {
    @Test
    fun resolvesGoogleDriveAndDocsUrls() {
        val driveFile = resolveCloudDirectUrl("https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQr/view?usp=sharing")
        assertEquals(
            "https://drive.usercontent.google.com/download?id=1AbCdEfGhIjKlMnOpQr&export=download&confirm=t",
            driveFile?.first,
        )
        assertEquals("Google Drive", driveFile?.second)

        val driveOpen = resolveCloudDirectUrl("https://drive.google.com/open?id=1AbCdEfGhIjKlMnOpQr")
        assertEquals(
            "https://drive.usercontent.google.com/download?id=1AbCdEfGhIjKlMnOpQr&export=download&confirm=t",
            driveOpen?.first,
        )

        val doc = resolveCloudDirectUrl("https://docs.google.com/document/d/1AbCdEfGhIjKlMnOpQr/edit")
        assertEquals("https://docs.google.com/document/d/1AbCdEfGhIjKlMnOpQr/export?format=docx", doc?.first)
        assertEquals("Google Doc", doc?.second)

        val sheet = resolveCloudDirectUrl("https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQr/edit#gid=0")
        assertEquals("https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQr/export?format=xlsx", sheet?.first)

        val slides = resolveCloudDirectUrl("https://docs.google.com/presentation/d/1AbCdEfGhIjKlMnOpQr/edit")
        assertEquals("https://docs.google.com/presentation/d/1AbCdEfGhIjKlMnOpQr/export?format=pptx", slides?.first)
    }

    @Test
    fun resolvesDropboxAndGithubBlobUrls() {
        val dropbox = resolveCloudDirectUrl("https://www.dropbox.com/s/abc123/archive.zip?dl=0")
        assertEquals("https://www.dropbox.com/s/abc123/archive.zip?dl=1", dropbox?.first)

        val gh = resolveCloudDirectUrl("https://github.com/kuberbassi/plico/blob/main/docs/guide.pdf")
        assertEquals("https://raw.githubusercontent.com/kuberbassi/plico/main/docs/guide.pdf", gh?.first)

        // Regular README markdown shouldn't auto-convert to direct file download
        assertNull(resolveCloudDirectUrl("https://github.com/kuberbassi/plico/blob/main/README.md"))
    }

    @Test
    fun detectsDirectFileExtensionsAndStreams() {
        assertTrue(isDirectDownloadExtension("https://archive.org/download/demo/game.gba"))
        assertTrue(isDirectDownloadExtension("https://example.com/files/report.pdf?download=1"))
        assertTrue(isDirectDownloadExtension("https://example.com/app/build.apk"))
        assertTrue(isDirectDownloadExtension("https://example.com/pack/data.7z"))
        assertFalse(isDirectDownloadExtension("https://example.com/articles/hello-world"))
        assertFalse(isDirectDownloadExtension("https://example.com/about.html"))
        assertTrue(isStreamManifestUrl("https://cdn.example.com/live/playlist.m3u8?token=abc"))
        assertTrue(isStreamManifestUrl("https://cdn.example.com/video/manifest.mpd"))
        assertFalse(isStreamManifestUrl("https://cdn.example.com/video/clip.mp4"))
    }

    @Test
    fun guardsAgainstCloudHtmlLoginPages() {
        assertTrue(isCloudHtmlBlock("https://drive.google.com/file/d/abc/view", "text/html; charset=utf-8"))
        assertTrue(isCloudHtmlBlock("https://docs.google.com/document/d/abc/export?format=docx", "text/html"))
        assertTrue(isCloudHtmlBlock("https://www.dropbox.com/s/abc/file.zip?dl=1", "application/xhtml+xml"))
        assertFalse(isCloudHtmlBlock("https://drive.usercontent.google.com/download?id=abc", "application/octet-stream"))
        assertFalse(isCloudHtmlBlock("https://example.com/page.html", "text/html"))
    }

    @Test
    fun parsesContentDispositionAndCloudFallbacks() {
        assertEquals(
            "quarterly-report.pdf",
            parseContentDispositionFilename("attachment; filename=\"quarterly-report.pdf\""),
        )
        assertEquals(
            "notes file.docx",
            parseContentDispositionFilename("attachment; filename=\"fallback.docx\"; filename*=UTF-8''notes%20file.docx"),
        )
        assertEquals("google-doc.docx", cloudFallbackFilename("https://docs.google.com/document/d/abc/export?format=docx"))
        assertEquals("google-sheet.xlsx", cloudFallbackFilename("https://docs.google.com/spreadsheets/d/abc/export?format=xlsx"))
        assertEquals("google-slides.pptx", cloudFallbackFilename("https://docs.google.com/presentation/d/abc/export?format=pptx"))
        assertEquals("google-drive-file.bin", cloudFallbackFilename("https://drive.usercontent.google.com/download?id=abc"))
    }

    @Test
    fun checksInstagramReelOnlyFilter() {
        assertTrue(isSupportedInstagramReelUrl("https://www.instagram.com/reel/Cx1234567/"))
        assertTrue(isSupportedInstagramReelUrl("https://instagram.com/reels/Cx1234567"))
        assertFalse(isSupportedInstagramReelUrl("https://www.instagram.com/p/Cx1234567/"))
    }

    @Test
    fun extractsLastJsonObjectLineFromYtDlpStdout() {
        val noisy = """
            WARNING: some notice
            {"title": "Me at the zoo", "ext": "webm"}
        """.trimIndent()
        assertEquals("{\"title\": \"Me at the zoo\", \"ext\": \"webm\"}", extractJsonPayload(noisy))
        assertNull(extractJsonPayload("no json here"))
    }
}
