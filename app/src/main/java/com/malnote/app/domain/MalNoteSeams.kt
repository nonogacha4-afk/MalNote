package com.malnote.app.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Seam 1: On-device speech-to-text engine.
 * Production implementation (T4) wraps bundled Korean TinyASR (36MB, Apache-2.0).
 */
interface AsrEngine {
    val isReady: StateFlow<Boolean>
    suspend fun transcribeFile(audioPath: String): List<TranscriptSegment>
    fun streamLiveCaptions(pcmFrames: Flow<ShortArray>): Flow<List<TranscriptSegment>>
    fun release()
}

/**
 * Seam 2: Offline geographic context resolver.
 * Checks user PlaceAlias (default 150m radius) first, then Android Geocoder (구/동).
 */
interface PlaceResolver {
    suspend fun resolve(latitude: Double, longitude: Double): String
}

data class PlaceSummary(
    val placeLabel: String,
    val noteCount: Int,
    val latestMillis: Long
)

/**
 * Seam 3: Room + SQLite FTS5 storage and compound search repository.
 */
interface NoteSearchRepository {
    fun observeNotes(filter: NoteSearchFilter): Flow<List<VoiceNote>>
    fun observeDayCounts(year: Int, month: Int): Flow<Map<Int, Int>>
    fun observePlaces(): Flow<List<PlaceSummary>>
    fun observeSegments(noteId: Long): Flow<List<TranscriptSegment>>
    suspend fun saveNote(note: VoiceNote, segments: List<TranscriptSegment>): Long
    suspend fun updateSegmentText(segmentId: Long, newText: String)
    suspend fun upsertPlaceAlias(alias: PlaceAlias): Long
    suspend fun deleteNote(noteId: Long)
}

enum class AudioSessionPhase {
    IDLE,
    RECORDING,
    PAUSED,
    PLAYING,
    ERROR
}

data class AudioSessionState(
    val phase: AudioSessionPhase = AudioSessionPhase.IDLE,
    val elapsedMs: Long = 0L,
    val activeAudioPath: String? = null,
    val activeNoteId: Long? = null,
    val playbackPositionMs: Long = 0L,
    val errorMessage: String? = null
)

/**
 * Seam 4: Foreground M4A recorder and 0.1s-precision playback controller.
 */
interface AudioSessionController {
    val state: StateFlow<AudioSessionState>
    suspend fun startRecording(): Result<String>
    suspend fun stopRecording(): Result<Pair<String, Long>>
    suspend fun play(noteId: Long, audioPath: String, startMs: Long = 0L)
    suspend fun seekTo(positionMs: Long)
    suspend fun stopPlayback()
}
