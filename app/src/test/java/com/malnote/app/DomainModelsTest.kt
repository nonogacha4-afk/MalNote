package com.malnote.app

import com.malnote.app.domain.NoteSearchFilter
import com.malnote.app.domain.TimeOfDayBucket
import com.malnote.app.domain.TimestampFormatter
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
}
