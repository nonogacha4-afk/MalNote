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
            com.malnote.app.bridge.BloodNativeBridge.timeOfDayFromHour(hour)?.let { code ->
                if (code in entries.indices) return entries[code]
            }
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
        com.malnote.app.bridge.BloodNativeBridge.formatMs(ms)?.let { return it }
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

enum class ThemePreference(val label: String) {
    SYSTEM("시스템"),
    LIGHT("라이트"),
    DARK("다크")
}

enum class AsrModelMode(val label: String) {
    FAST_SENSEVOICE("SenseVoice"),
    COHERE_NANO("Cohere 2.0"),
    QWEN3_ASR("Qwen3-ASR")
}

enum class SpeakerCountHint(val label: String, val numClusters: Int) {
    AUTO("자동", -1),
    TWO("2명", 2),
    THREE("3명", 3),
    FOUR("4명", 4)
}

object StorageStatsHelper {
    private const val ONE_KB = 1024.0
    private const val ONE_MB = 1024.0 * 1024.0

    fun formatStorageMb(bytes: Long): String {
        com.malnote.app.bridge.BloodNativeBridge.formatStorageMb(bytes)?.let { return it }
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe == 0L -> "0 MB"
            safe < 1024L * 1024L -> "${(safe / ONE_KB).toLong().coerceAtLeast(1L)} KB"
            else -> String.format(java.util.Locale.US, "%.1f MB", safe / ONE_MB)
        }
    }

    fun findAudioFilesOlderThan(notes: List<VoiceNote>, cutoffMillis: Long): List<VoiceNote> =
        notes.filter { it.createdAtMillis < cutoffMillis && it.audioPath.isNotBlank() }
}
