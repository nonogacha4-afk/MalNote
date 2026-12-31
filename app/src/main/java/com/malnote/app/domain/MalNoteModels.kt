package com.malnote.app.domain

enum class MalNoteTab(val label: String) {
    NOTES("노트"),
    CALENDAR("달력"),
    PLACES("장소")
}

enum class TimeOfDayBucket(val label: String) {
    DAWN("새벽"),
    MORNING("오전"),
    AFTERNOON("오후"),
    EVENING("저녁");

    companion object {
        fun fromHour(hour: Int): TimeOfDayBucket {
            val normalized = ((hour % 24) + 24) % 24
            return when (normalized) {
                in 0..5 -> DAWN
                in 6..11 -> MORNING
                in 12..17 -> AFTERNOON
                else -> EVENING
            }
        }
    }
}

data class PlaceAlias(
    val id: Long = 0L,
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = 150.0
)

data class TranscriptSegment(
    val id: Long = 0L,
    val noteId: Long = 0L,
    val startMs: Long,
    val endMs: Long,
    val text: String
)

enum class NoteSource {
    RECORDED,
    IMPORTED
}

data class VoiceNote(
    val id: Long = 0L,
    val title: String,
    val createdAtMillis: Long,
    val durationMs: Long,
    val timeOfDay: TimeOfDayBucket,
    val placeLabel: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val audioPath: String,
    val transcriptText: String,
    val source: NoteSource = NoteSource.RECORDED
)

data class NoteSearchFilter(
    val query: String = "",
    val startDateMillis: Long? = null,
    val endDateMillis: Long? = null,
    val placeLabel: String? = null,
    val timeOfDay: TimeOfDayBucket? = null
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() ||
            startDateMillis != null ||
            endDateMillis != null ||
            !placeLabel.isNullOrBlank() ||
            timeOfDay != null
}

object TimestampFormatter {
    fun formatMs(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }
}
