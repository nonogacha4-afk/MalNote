package com.malnote.app

import com.malnote.app.data.AppUpdater
import com.malnote.app.domain.DownloadProgressSnapshot
import com.malnote.app.domain.DownloadProgressTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun extractSemver_parsesTaggedAndPreReleaseVersions() {
        assertEquals("0.1.1", AppUpdater.extractSemver("v0.1.1-debug"))
        assertEquals("1.2.3", AppUpdater.extractSemver("release-1.2.3"))
        assertEquals("0.0.0", AppUpdater.extractSemver("invalid"))
    }

    @Test
    fun compareSemver_comparesMajorMinorPatchAccurately() {
        assertTrue(AppUpdater.compareSemver("0.1.2", "0.1.1") > 0)
        assertTrue(AppUpdater.compareSemver("1.0.0", "0.9.9") > 0)
        assertEquals(0, AppUpdater.compareSemver("0.1.1", "0.1.1"))
        assertTrue(AppUpdater.compareSemver("0.1.0", "0.2.0") < 0)
    }

    @Test
    fun extractThenCompare_ordersGithubReleaseTags() {
        val current = AppUpdater.extractSemver("0.1.0")
        val latest = AppUpdater.extractSemver("v0.1.1-debug")
        assertTrue(AppUpdater.compareSemver(latest, current) > 0)
    }

    @Test
    fun computeRate_handlesZeroOrNegativeElapsedSafely() {
        assertEquals(0L, DownloadProgressTracker.computeRate(1000L, 0L))
        assertEquals(0L, DownloadProgressTracker.computeRate(1000L, -50L))
        assertEquals(0L, DownloadProgressTracker.computeRate(0L, 1000L))
        assertEquals(2048L, DownloadProgressTracker.computeRate(4096L, 2000L))
    }

    @Test
    fun formatSpeed_distinguishesKbAndMbPerSec() {
        assertEquals("", DownloadProgressTracker.formatSpeed(0L))
        assertEquals("512 KB/s", DownloadProgressTracker.formatSpeed(512L * 1024L))
        assertEquals("2.5 MB/s", DownloadProgressTracker.formatSpeed((2.5 * 1024.0 * 1024.0).toLong()))
    }

    @Test
    fun formatProgressLabel_includesPercentSizeAndSpeedWhenKnown() {
        val label = DownloadProgressTracker.formatProgressLabel(
            DownloadProgressSnapshot(
                downloadedBytes = 8L * 1024L * 1024L,
                totalBytes = 16L * 1024L * 1024L,
                bytesPerSecond = 2L * 1024L * 1024L
            )
        )
        assertEquals("50% · 8.0 / 16.0 MB · 2.0 MB/s", label)
    }

    @Test
    fun formatProgressLabel_fallsBackCleanlyWhenTotalUnknown() {
        val label = DownloadProgressTracker.formatProgressLabel(
            DownloadProgressSnapshot(
                downloadedBytes = 3L * 1024L * 1024L,
                totalBytes = 0L,
                bytesPerSecond = 0L
            )
        )
        assertEquals("3.0 MB 내려받는 중…", label)
    }

    @Test
    fun validateDownloadedApk_rejectsEmptyOrTruncatedFiles() {
        assertFalse(DownloadProgressTracker.validateDownloadedApk(0L, 0L))
        assertFalse(DownloadProgressTracker.validateDownloadedApk(512L, 0L))
        assertFalse(DownloadProgressTracker.validateDownloadedApk(10_000L, 20_000L))
        assertTrue(DownloadProgressTracker.validateDownloadedApk(20_000L, 20_000L))
    }
}
