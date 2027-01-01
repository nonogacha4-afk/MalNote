package com.malnote.app.domain

import java.time.Instant
import java.time.ZoneId
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure domain logic for compound note search, calendar aggregation,
 * place grouping, and 150m PlaceAlias geodesic matching.
 */
object NoteSearchEngine {

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun matches(note: VoiceNote, filter: NoteSearchFilter): Boolean {
        if (filter.startDateMillis != null && note.createdAtMillis < filter.startDateMillis) {
            return false
        }
        if (filter.endDateMillis != null && note.createdAtMillis > filter.endDateMillis) {
            return false
        }
        if (!filter.placeLabel.isNullOrBlank() &&
            !note.placeLabel.equals(filter.placeLabel.trim(), ignoreCase = true)
        ) {
            return false
        }
        if (filter.timeOfDay != null && note.timeOfDay != filter.timeOfDay) {
            return false
        }
        val trimmedQuery = filter.query.trim()
        if (trimmedQuery.isNotEmpty()) {
            val tokens = trimmedQuery.split(Regex("\\s+")).filter { it.isNotBlank() }
            val haystack = buildString {
                append(note.title)
                append(' ')
                append(note.transcriptText)
                append(' ')
                append(note.placeLabel)
                append(' ')
                append(note.timeOfDay.label)
            }
            if (tokens.any { token -> !haystack.contains(token, ignoreCase = true) }) {
                return false
            }
        }
        return true
    }

    fun filterAndSort(notes: List<VoiceNote>, filter: NoteSearchFilter): List<VoiceNote> {
        com.malnote.app.bridge.BloodNativeBridge.filterNoteIds(notes, filter)?.let { ids ->
            val byId = notes.associateBy { it.id }
            return ids.mapNotNull { byId[it] }
        }
        return notes.asSequence()
            .filter { matches(it, filter) }
            .sortedByDescending { it.createdAtMillis }
            .toList()
    }

    fun computeDayCounts(
        notes: List<VoiceNote>,
        year: Int,
        month: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Map<Int, Int> {
        if (notes.isNotEmpty() && com.malnote.app.bridge.BloodNativeBridge.isNativeActive) {
            val offsetMin = zoneId.rules.getOffset(Instant.ofEpochMilli(notes.first().createdAtMillis)).totalSeconds / 60
            com.malnote.app.bridge.BloodNativeBridge.computeDayCounts(notes, year, month, offsetMin)?.let { return it }
        }
        val counts = mutableMapOf<Int, Int>()
        for (note in notes) {
            val date = Instant.ofEpochMilli(note.createdAtMillis).atZone(zoneId).toLocalDate()
            if (date.year == year && date.monthValue == month) {
                counts[date.dayOfMonth] = (counts[date.dayOfMonth] ?: 0) + 1
            }
        }
        return counts
    }

    fun summarizePlaces(notes: List<VoiceNote>): List<PlaceSummary> {
        com.malnote.app.bridge.BloodNativeBridge.summarizePlaces(notes)?.let { return it }
        return notes.groupBy { it.placeLabel.ifBlank { "장소 미지정" } }
            .map { (label, group) ->
                PlaceSummary(
                    placeLabel = label,
                    noteCount = group.size,
                    latestMillis = group.maxOf { it.createdAtMillis }
                )
            }
            .sortedWith(compareByDescending<PlaceSummary> { it.noteCount }.thenByDescending { it.latestMillis })
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        com.malnote.app.bridge.BloodNativeBridge.haversineMeters(lat1, lon1, lat2, lon2)?.let { return it }
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val h = sin(dLat / 2.0).pow(2) + cos(rLat1) * cos(rLat2) * sin(dLon / 2.0).pow(2)
        return 2.0 * EARTH_RADIUS_METERS * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    fun matchPlaceAlias(
        latitude: Double,
        longitude: Double,
        aliases: List<PlaceAlias>
    ): PlaceAlias? {
        com.malnote.app.bridge.BloodNativeBridge.matchPlaceAliasIndex(latitude, longitude, aliases)?.let { (_, idx) ->
            return idx?.let { aliases.getOrNull(it) }
        }
        return aliases
            .mapNotNull { alias ->
                val dist = haversineMeters(latitude, longitude, alias.latitude, alias.longitude)
                if (dist <= alias.radiusMeters) alias to dist else null
            }
            .minByOrNull { it.second }
            ?.first
    }
}
