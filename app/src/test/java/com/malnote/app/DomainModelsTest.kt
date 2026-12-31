package com.malnote.app

import com.malnote.app.domain.NoteSearchFilter
import com.malnote.app.domain.StorageStatsHelper
import com.malnote.app.domain.ThemePreference
import com.malnote.app.domain.TimeOfDayBucket
import com.malnote.app.domain.TimestampFormatter
import com.malnote.app.domain.VoiceNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainModelsTest {

    @Test
    fun timeOfDayBucket_mapsAllHoursAndNormalizesOutOfRange() {
        assertEquals(TimeOfDayBucket.DAWN, TimeOfDayBucket.fromHour(0))
        assertEquals(TimeOfDayBucket.DAWN, TimeOfDayBucket.fromHour(5))
        assertEquals(TimeOfDayBucket.MORNING, TimeOfDayBucket.fromHour(6))
        assertEquals(TimeOfDayBucket.MORNING, TimeOfDayBucket.fromHour(11))
        assertEquals(TimeOfDayBucket.AFTERNOON, TimeOfDayBucket.fromHour(12))
        assertEquals(TimeOfDayBucket.AFTERNOON, TimeOfDayBucket.fromHour(17))
        assertEquals(TimeOfDayBucket.EVENING, TimeOfDayBucket.fromHour(18))
        assertEquals(TimeOfDayBucket.EVENING, TimeOfDayBucket.fromHour(23))
        assertEquals(TimeOfDayBucket.DAWN, TimeOfDayBucket.fromHour(24))
        assertEquals(TimeOfDayBucket.EVENING, TimeOfDayBucket.fromHour(-1))
    }

    @Test
    fun timestampFormatter_formatsSubHourAndMultiHourAndClampsNegative() {
        assertEquals("00:00", TimestampFormatter.formatMs(-500L))
        assertEquals("00:09", TimestampFormatter.formatMs(9_400L))
        assertEquals("03:45", TimestampFormatter.formatMs(225_000L))
        assertEquals("1:02:05", TimestampFormatter.formatMs(3_725_000L))
    }

    @Test
    fun noteSearchFilter_detectsAnyActiveFilterAccurately() {
        assertFalse(NoteSearchFilter().hasActiveFilters)
        assertFalse(NoteSearchFilter(query = "   ", placeLabel = "").hasActiveFilters)

        assertTrue(NoteSearchFilter(query = "병원").hasActiveFilters)
        assertTrue(NoteSearchFilter(startDateMillis = 1000L).hasActiveFilters)
        assertTrue(NoteSearchFilter(endDateMillis = 2000L).hasActiveFilters)
        assertTrue(NoteSearchFilter(placeLabel = "집").hasActiveFilters)
        assertTrue(NoteSearchFilter(timeOfDay = TimeOfDayBucket.MORNING).hasActiveFilters)
    }

    @Test
    fun themePreference_exposesKoreanLabelsInExpectedOrder() {
        assertEquals(listOf("시스템", "라이트", "다크"), ThemePreference.entries.map { it.label })
    }

    @Test
    fun storageStatsHelper_formatsZeroKbAndMbAccurately() {
        assertEquals("0 MB", StorageStatsHelper.formatStorageMb(-100L))
        assertEquals("0 MB", StorageStatsHelper.formatStorageMb(0L))
        assertEquals("512 KB", StorageStatsHelper.formatStorageMb(512L * 1024L))
        assertEquals("18.5 MB", StorageStatsHelper.formatStorageMb((18.5 * 1024.0 * 1024.0).toLong()))
    }

    @Test
    fun storageStatsHelper_findsOnlyNotesOlderThanCutoffWithAudioPath() {
        val notes = listOf(
            VoiceNote(1L, "오래됨", 1_000L, 1000L, TimeOfDayBucket.MORNING, "집", audioPath = "old.m4a", transcriptText = "a"),
            VoiceNote(2L, "경계", 5_000L, 1000L, TimeOfDayBucket.MORNING, "집", audioPath = "edge.m4a", transcriptText = "b"),
            VoiceNote(3L, "최신", 9_000L, 1000L, TimeOfDayBucket.MORNING, "집", audioPath = "new.m4a", transcriptText = "c"),
            VoiceNote(4L, "경로없음", 500L, 1000L, TimeOfDayBucket.MORNING, "집", audioPath = "", transcriptText = "d")
        )
        val matched = StorageStatsHelper.findAudioFilesOlderThan(notes, cutoffMillis = 5_000L)
        assertEquals(listOf(1L), matched.map { it.id })
    }
}
