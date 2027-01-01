package com.malnote.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.malnote.app.domain.NoteSearchEngine
import com.malnote.app.domain.NoteSearchFilter
import com.malnote.app.domain.NoteSearchRepository
import com.malnote.app.domain.NoteSource
import com.malnote.app.domain.PlaceAlias
import com.malnote.app.domain.PlaceSummary
import com.malnote.app.domain.TimeOfDayBucket
import com.malnote.app.domain.TranscriptSegment
import com.malnote.app.domain.VoiceNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class SqliteNoteSearchRepository(context: Context) : NoteSearchRepository {

    private val appContext = context.applicationContext
    private val dbPath: String = appContext.getDatabasePath(MalNoteDatabaseHelper.DB_NAME).apply {
        parentFile?.mkdirs()
    }.absolutePath
    private val dbHelper = MalNoteDatabaseHelper(appContext)
    private val notesFlow = MutableStateFlow<List<VoiceNote>>(emptyList())
    private val aliasesFlow = MutableStateFlow<List<PlaceAlias>>(emptyList())
    private val segmentsVersion = MutableStateFlow(0L)

    init {
        com.malnote.app.bridge.BloodNativeBridge.dbInit(dbPath)
        refreshCaches()
    }

    override fun observeNotes(filter: NoteSearchFilter): Flow<List<VoiceNote>> =
        notesFlow.map { notes -> NoteSearchEngine.filterAndSort(notes, filter) }

    override fun observeDayCounts(year: Int, month: Int): Flow<Map<Int, Int>> =
        notesFlow.map { notes -> NoteSearchEngine.computeDayCounts(notes, year, month) }

    override fun observePlaces(): Flow<List<PlaceSummary>> =
        notesFlow.map { notes -> NoteSearchEngine.summarizePlaces(notes) }

    override fun observeSegments(noteId: Long): Flow<List<TranscriptSegment>> =
        segmentsVersion.map { loadSegmentsSync(noteId) }

    fun observePlaceAliases(): Flow<List<PlaceAlias>> = aliasesFlow

    fun getPlaceAliasesSnapshot(): List<PlaceAlias> = aliasesFlow.value

    override suspend fun saveNote(note: VoiceNote, segments: List<TranscriptSegment>): Long =
        withContext(Dispatchers.IO) {
            com.malnote.app.bridge.BloodNativeBridge.dbSaveNote(dbPath, note, segments)?.let { id ->
                refreshCaches()
                segmentsVersion.value += 1L
                return@withContext id
            }
            val db = dbHelper.writableDatabase
            val fullText = if (note.transcriptText.isNotBlank()) {
                note.transcriptText
            } else {
                segments.joinToString(" ") { it.text }.trim()
            }
            var insertedId = -1L
            db.beginTransaction()
            try {
                val values = ContentValues().apply {
                    put("title", note.title.ifBlank { "새 말노트" })
                    put("created_at_ms", note.createdAtMillis)
                    put("duration_ms", note.durationMs.coerceAtLeast(0L))
                    put("time_of_day", note.timeOfDay.name)
                    put("place_label", note.placeLabel.ifBlank { "장소 미지정" })
                    if (note.latitude != null) put("latitude", note.latitude) else putNull("latitude")
                    if (note.longitude != null) put("longitude", note.longitude) else putNull("longitude")
                    put("audio_path", note.audioPath)
                    put("transcript_text", fullText)
                    put("source", note.source.name)
                }
                insertedId = db.insertOrThrow(MalNoteDatabaseHelper.TABLE_NOTES, null, values)
                val segList = if (segments.isNotEmpty()) {
                    segments
                } else {
                    listOf(
                        TranscriptSegment(
                            noteId = insertedId,
                            startMs = 0L,
                            endMs = note.durationMs.coerceAtLeast(0L),
                            text = fullText
                        )
                    )
                }
                for (seg in segList) {
                    val sv = ContentValues().apply {
                        put("note_id", insertedId)
                        put("start_ms", seg.startMs.coerceAtLeast(0L))
                        put("end_ms", seg.endMs.coerceAtLeast(seg.startMs))
                        put("text", seg.text)
                    }
                    db.insertOrThrow(MalNoteDatabaseHelper.TABLE_SEGMENTS, null, sv)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            refreshCaches()
            segmentsVersion.value += 1L
            insertedId
        }

    suspend fun updateNoteMeta(noteId: Long, title: String, placeLabel: String) =
        withContext(Dispatchers.IO) {
            if (com.malnote.app.bridge.BloodNativeBridge.dbUpdateNoteMeta(dbPath, noteId, title, placeLabel) == true) {
                refreshCaches()
                return@withContext
            }
            val db = dbHelper.writableDatabase
            val cv = ContentValues().apply {
                put("title", title.trim().ifBlank { "새 말노트" })
                put("place_label", placeLabel.trim().ifBlank { "장소 미지정" })
            }
            db.update(MalNoteDatabaseHelper.TABLE_NOTES, cv, "id = ?", arrayOf(noteId.toString()))
            refreshCaches()
        }

    override suspend fun updateSegmentText(segmentId: Long, newText: String) =
        withContext(Dispatchers.IO) {
            if (com.malnote.app.bridge.BloodNativeBridge.dbUpdateSegmentText(dbPath, segmentId, newText) == true) {
                refreshCaches()
                segmentsVersion.value += 1L
                return@withContext
            }
            val db = dbHelper.writableDatabase
            var ownerNoteId = -1L
            db.beginTransaction()
            try {
                db.rawQuery(
                    "SELECT note_id FROM ${MalNoteDatabaseHelper.TABLE_SEGMENTS} WHERE id = ?",
                    arrayOf(segmentId.toString())
                ).use { c ->
                    if (c.moveToFirst()) ownerNoteId = c.getLong(0)
                }
                if (ownerNoteId <= 0L) return@withContext
                val cv = ContentValues().apply { put("text", newText.trim()) }
                db.update(MalNoteDatabaseHelper.TABLE_SEGMENTS, cv, "id = ?", arrayOf(segmentId.toString()))
                val rebuilt = loadSegmentsSync(ownerNoteId, db)
                    .map { it.text.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                val noteCv = ContentValues().apply { put("transcript_text", rebuilt) }
                db.update(MalNoteDatabaseHelper.TABLE_NOTES, noteCv, "id = ?", arrayOf(ownerNoteId.toString()))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            refreshCaches()
            segmentsVersion.value += 1L
        }

    suspend fun replaceSegments(
        noteId: Long,
        segments: List<TranscriptSegment>,
        newTitle: String? = null
    ) = withContext(Dispatchers.IO) {
        if (com.malnote.app.bridge.BloodNativeBridge.dbReplaceSegments(dbPath, noteId, segments, newTitle) == true) {
            refreshCaches()
            segmentsVersion.value += 1L
            return@withContext
        }
        val db = dbHelper.writableDatabase
        val fullText = segments.map { it.text.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
        db.beginTransaction()
        try {
            db.delete(MalNoteDatabaseHelper.TABLE_SEGMENTS, "note_id = ?", arrayOf(noteId.toString()))
            for (seg in segments) {
                val sv = ContentValues().apply {
                    put("note_id", noteId)
                    put("start_ms", seg.startMs.coerceAtLeast(0L))
                    put("end_ms", seg.endMs.coerceAtLeast(seg.startMs))
                    put("text", seg.text.trim())
                }
                db.insertOrThrow(MalNoteDatabaseHelper.TABLE_SEGMENTS, null, sv)
            }
            val noteCv = ContentValues().apply {
                put("transcript_text", fullText)
                if (!newTitle.isNullOrBlank()) {
                    put("title", newTitle.trim())
                }
            }
            db.update(MalNoteDatabaseHelper.TABLE_NOTES, noteCv, "id = ?", arrayOf(noteId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        refreshCaches()
        segmentsVersion.value += 1L
    }

    suspend fun addSegment(noteId: Long, startMs: Long, endMs: Long, text: String) =
        withContext(Dispatchers.IO) {
            if (com.malnote.app.bridge.BloodNativeBridge.dbAddSegment(dbPath, noteId, startMs, endMs, text) == true) {
                refreshCaches()
                segmentsVersion.value += 1L
                return@withContext
            }
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val sv = ContentValues().apply {
                    put("note_id", noteId)
                    put("start_ms", startMs.coerceAtLeast(0L))
                    put("end_ms", endMs.coerceAtLeast(startMs))
                    put("text", text.trim())
                }
                db.insertOrThrow(MalNoteDatabaseHelper.TABLE_SEGMENTS, null, sv)
                val rebuilt = loadSegmentsSync(noteId, db)
                    .map { it.text.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                val noteCv = ContentValues().apply { put("transcript_text", rebuilt) }
                db.update(MalNoteDatabaseHelper.TABLE_NOTES, noteCv, "id = ?", arrayOf(noteId.toString()))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            refreshCaches()
            segmentsVersion.value += 1L
        }

    override suspend fun upsertPlaceAlias(alias: PlaceAlias): Long =
        withContext(Dispatchers.IO) {
            com.malnote.app.bridge.BloodNativeBridge.dbUpsertPlaceAlias(dbPath, alias)?.let { id ->
                refreshCaches()
                return@withContext id
            }
            val db = dbHelper.writableDatabase
            val cv = ContentValues().apply {
                put("label", alias.label.trim())
                put("latitude", alias.latitude)
                put("longitude", alias.longitude)
                put("radius_meters", alias.radiusMeters)
            }
            val id = db.insertWithOnConflict(
                MalNoteDatabaseHelper.TABLE_PLACE_ALIASES,
                null,
                cv,
                SQLiteDatabase.CONFLICT_REPLACE
            )
            refreshCaches()
            id
        }

    suspend fun deletePlaceAlias(aliasId: Long) = withContext(Dispatchers.IO) {
        if (com.malnote.app.bridge.BloodNativeBridge.dbDeletePlaceAlias(dbPath, aliasId) == true) {
            refreshCaches()
            return@withContext
        }
        val db = dbHelper.writableDatabase
        db.delete(MalNoteDatabaseHelper.TABLE_PLACE_ALIASES, "id = ?", arrayOf(aliasId.toString()))
        refreshCaches()
    }

    override suspend fun deleteNote(noteId: Long) = withContext(Dispatchers.IO) {
        com.malnote.app.bridge.BloodNativeBridge.dbDeleteNote(dbPath, noteId)?.let { del ->
            if (del.deleted) {
                if (!del.audioPath.isNullOrBlank()) {
                    runCatching { File(del.audioPath).delete() }
                }
                refreshCaches()
                segmentsVersion.value += 1L
                return@withContext
            }
        }
        val db = dbHelper.writableDatabase
        var audioPath: String? = null
        db.rawQuery(
            "SELECT audio_path FROM ${MalNoteDatabaseHelper.TABLE_NOTES} WHERE id = ?",
            arrayOf(noteId.toString())
        ).use { c ->
            if (c.moveToFirst()) audioPath = c.getString(0)
        }
        db.delete(MalNoteDatabaseHelper.TABLE_NOTES, "id = ?", arrayOf(noteId.toString()))
        if (!audioPath.isNullOrBlank()) {
            runCatching { File(audioPath!!).delete() }
        }
        refreshCaches()
        segmentsVersion.value += 1L
    }

    private fun refreshCaches() {
        com.malnote.app.bridge.BloodNativeBridge.dbListAll(dbPath)?.let { snap ->
            notesFlow.value = snap.notes
            aliasesFlow.value = snap.aliases
            return
        }
        val db = dbHelper.readableDatabase
        val notes = mutableListOf<VoiceNote>()
        db.rawQuery(
            "SELECT id, title, created_at_ms, duration_ms, time_of_day, place_label, latitude, longitude, audio_path, transcript_text, source FROM ${MalNoteDatabaseHelper.TABLE_NOTES} ORDER BY created_at_ms DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val tod = runCatching { TimeOfDayBucket.valueOf(c.getString(4)) }.getOrDefault(TimeOfDayBucket.MORNING)
                val src = runCatching { NoteSource.valueOf(c.getString(10)) }.getOrDefault(NoteSource.RECORDED)
                notes.add(
                    VoiceNote(
                        id = c.getLong(0),
                        title = c.getString(1),
                        createdAtMillis = c.getLong(2),
                        durationMs = c.getLong(3),
                        timeOfDay = tod,
                        placeLabel = c.getString(5),
                        latitude = if (c.isNull(6)) null else c.getDouble(6),
                        longitude = if (c.isNull(7)) null else c.getDouble(7),
                        audioPath = c.getString(8),
                        transcriptText = c.getString(9),
                        source = src
                    )
                )
            }
        }
        notesFlow.value = notes

        val aliases = mutableListOf<PlaceAlias>()
        db.rawQuery(
            "SELECT id, label, latitude, longitude, radius_meters FROM ${MalNoteDatabaseHelper.TABLE_PLACE_ALIASES} ORDER BY label ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                aliases.add(
                    PlaceAlias(
                        id = c.getLong(0),
                        label = c.getString(1),
                        latitude = c.getDouble(2),
                        longitude = c.getDouble(3),
                        radiusMeters = c.getDouble(4)
                    )
                )
            }
        }
        aliasesFlow.value = aliases
    }

    private fun loadSegmentsSync(
        noteId: Long,
        db: SQLiteDatabase = dbHelper.readableDatabase
    ): List<TranscriptSegment> {
        com.malnote.app.bridge.BloodNativeBridge.dbListSegments(dbPath, noteId)?.let { return it }
        val result = mutableListOf<TranscriptSegment>()
        db.rawQuery(
            "SELECT id, note_id, start_ms, end_ms, text FROM ${MalNoteDatabaseHelper.TABLE_SEGMENTS} WHERE note_id = ? ORDER BY start_ms ASC, id ASC",
            arrayOf(noteId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                result.add(
                    TranscriptSegment(
                        id = c.getLong(0),
                        noteId = c.getLong(1),
                        startMs = c.getLong(2),
                        endMs = c.getLong(3),
                        text = c.getString(4)
                    )
                )
            }
        }
        return result
    }
}
