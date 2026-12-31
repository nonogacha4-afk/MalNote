package com.malnote.app

import com.malnote.app.domain.NoteSearchEngine
import com.malnote.app.domain.NoteSearchFilter
import com.malnote.app.domain.PlaceAlias
import com.malnote.app.domain.TimeOfDayBucket
import com.malnote.app.domain.VoiceNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class NoteSearchEngineTest {

    private val zone = ZoneId.of("Asia/Seoul")

    private fun millis(year: Int, month: Int, day: Int, hour: Int): Long =
        LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun sampleNotes(): List<VoiceNote> = listOf(
        VoiceNote(
            id = 1L,
            title = "소아과 진료 메모",
            createdAtMillis = millis(2026, 12, 5, 10),
            durationMs = 120_000L,
            timeOfDay = TimeOfDayBucket.MORNING,
            placeLabel = "병원",
            audioPath = "a.m4a",
            transcriptText = "삼성서울병원에서 다음주 예방접종 안내 받음"
        ),
        VoiceNote(
            id = 2L,
            title = "저녁 아이디어",
            createdAtMillis = millis(2026, 12, 5, 21),
            durationMs = 45_000L,
            timeOfDay = TimeOfDayBucket.EVENING,
            placeLabel = "집",
            audioPath = "b.m4a",
            transcriptText = "말노트 검색 화면을 더 깔끔하게 다듬기"
        ),
        VoiceNote(
            id = 3L,
            title = "주간 회의",
            createdAtMillis = millis(2026, 12, 18, 14),
            durationMs = 900_000L,
            timeOfDay = TimeOfDayBucket.AFTERNOON,
            placeLabel = "회사",
            audioPath = "c.m4a",
            transcriptText = "연말 배포 일정 점검 및 병원 복지 항목 확인"
        )
    )

    @Test
    fun matches_findsKoreanSubstringsInsideCompounds() {
        val note = sampleNotes().first()
        assertTrue(NoteSearchEngine.matches(note, NoteSearchFilter(query = "병원")))
        assertTrue(NoteSearchEngine.matches(note, NoteSearchFilter(query = "예방접종 안내")))
        assertFalse(NoteSearchEngine.matches(note, NoteSearchFilter(query = "카페")))
    }

    @Test
    fun matches_supportsMultiTokenAndCompoundFilters() {
        val notes = sampleNotes()
        val filter = NoteSearchFilter(
            query = "병원",
            startDateMillis = millis(2026, 12, 1, 0),
            endDateMillis = millis(2026, 12, 10, 23),
            placeLabel = "병원",
            timeOfDay = TimeOfDayBucket.MORNING
        )
        val result = NoteSearchEngine.filterAndSort(notes, filter)
        assertEquals(listOf(1L), result.map { it.id })
    }

    @Test
    fun filterAndSort_ordersNewestFirst() {
        val result = NoteSearchEngine.filterAndSort(sampleNotes(), NoteSearchFilter())
        assertEquals(listOf(3L, 2L, 1L), result.map { it.id })
    }

    @Test
    fun computeDayCounts_aggregatesPerDayWithinSelectedMonth() {
        val counts = NoteSearchEngine.computeDayCounts(sampleNotes(), 2026, 12, zone)
        assertEquals(mapOf(5 to 2, 18 to 1), counts)
        assertTrue(NoteSearchEngine.computeDayCounts(sampleNotes(), 2026, 11, zone).isEmpty())
    }

    @Test
    fun summarizePlaces_groupsByPlaceAndSortsByCountThenRecency() {
        val notes = sampleNotes() + VoiceNote(
            id = 4L,
            title = "아침 기록",
            createdAtMillis = millis(2026, 12, 20, 8),
            durationMs = 15_000L,
            timeOfDay = TimeOfDayBucket.MORNING,
            placeLabel = "집",
            audioPath = "d.m4a",
            transcriptText = "우유 사기"
        )
        val places = NoteSearchEngine.summarizePlaces(notes)
        assertEquals("집", places.first().placeLabel)
        assertEquals(2, places.first().noteCount)
        assertEquals(3, places.size)
    }

    @Test
    fun haversineMeters_returnsAccurateShortDistance() {
        // ~111m difference along latitude (0.001 degree)
        val dist = NoteSearchEngine.haversineMeters(37.4980, 127.0276, 37.4990, 127.0276)
        assertTrue("Expected ~111m, got $dist", dist in 105.0..118.0)
    }

    @Test
    fun matchPlaceAlias_returnsNearestAliasWithin150Meters() {
        val aliases = listOf(
            PlaceAlias(id = 1L, label = "집", latitude = 37.4980, longitude = 127.0276, radiusMeters = 150.0),
            PlaceAlias(id = 2L, label = "카페", latitude = 37.4984, longitude = 127.0276, radiusMeters = 150.0)
        )
        val hit = NoteSearchEngine.matchPlaceAlias(37.49835, 127.0276, aliases)
        assertNotNull(hit)
        assertEquals("카페", hit?.label)

        val miss = NoteSearchEngine.matchPlaceAlias(37.5200, 127.0500, aliases)
        assertNull(miss)
    }
}
