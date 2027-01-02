package com.malnote.app.bridge

import com.malnote.app.domain.NoteSearchFilter
import com.malnote.app.domain.NoteSource
import com.malnote.app.domain.PlaceAlias
import com.malnote.app.domain.PlaceSummary
import com.malnote.app.domain.TimeOfDayBucket
import com.malnote.app.domain.TranscriptSegment
import com.malnote.app.domain.VoiceNote
import org.json.JSONArray
import org.json.JSONObject

/**
 * Thin Kotlin bridge to Blood v0.0.30 native core (`libmalnote_core.so` + `libmalnote_jni.so`).
 * Active on arm64-v8a Android devices; falls back cleanly to exact-parity JVM code on
 * JVM unit tests or unsupported ABIs (e.g. x86_64 emulator).
 */
object BloodNativeBridge {

    val isNativeActive: Boolean
    val coreVersionCode: Int

    init {
        var loaded = false
        var version = 0
        try {
            System.loadLibrary("malnote_core")
            System.loadLibrary("malnote_jni")
            version = nativeCoreVersion()
            loaded = version > 0
        } catch (_: Throwable) {
            loaded = false
            version = 0
        }
        isNativeActive = loaded
        coreVersionCode = version
    }

    val engineDescription: String
        get() = if (isNativeActive) {
            val maj = coreVersionCode / 10000
            val min = (coreVersionCode % 10000) / 100
            val pat = coreVersionCode % 100
            "Blood 0.0.30 Native + SQLite (v$maj.$min.$pat)"
        } else {
            "JVM Fallback"
        }

    private external fun nativeCoreVersion(): Int
    private external fun nativeTimeOfDayFromHour(hour: Int): Int
    private external fun nativeHaversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double
    private external fun nativeValidateApk(actualBytes: Long, expectedBytes: Long): Boolean
    private external fun nativeComputeRate(downloadedBytes: Long, elapsedMs: Long): Long
    private external fun nativeDispatchJson(requestBytes: ByteArray): ByteArray?

    private fun dispatch(req: JSONObject): JSONObject? {
        if (!isNativeActive) return null
        return try {
            val bytes = req.toString().toByteArray(Charsets.UTF_8)
            val resp = nativeDispatchJson(bytes) ?: return null
            JSONObject(String(resp, Charsets.UTF_8))
        } catch (_: Throwable) {
            null
        }
    }

    fun timeOfDayFromHour(hour: Int): Int? =
        if (isNativeActive) nativeTimeOfDayFromHour(hour) else null

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double? =
        if (isNativeActive) nativeHaversineMeters(lat1, lon1, lat2, lon2) else null

    fun validateDownloadedApk(actualBytes: Long, expectedBytes: Long): Boolean? =
        if (isNativeActive) nativeValidateApk(actualBytes, expectedBytes) else null

    fun computeRate(downloadedBytes: Long, elapsedMs: Long): Long? =
        if (isNativeActive) nativeComputeRate(downloadedBytes, elapsedMs) else null

    fun formatMs(ms: Long): String? =
        if (!isNativeActive) null
        else dispatch(JSONObject().put("op", "format_ms").put("ms", ms))?.optString("text")

    fun formatStorageMb(bytes: Long): String? =
        if (!isNativeActive) null
        else dispatch(JSONObject().put("op", "format_storage_mb").put("bytes", bytes))?.optString("text")

    fun extractSemver(raw: String): String? =
        if (!isNativeActive) null
        else dispatch(JSONObject().put("op", "extract_semver").put("raw", raw))?.optString("version")

    fun compareSemver(a: String, b: String): Int? =
        if (!isNativeActive) null
        else dispatch(JSONObject().put("op", "compare_semver").put("a", a).put("b", b))
            ?.let { if (it.has("cmp")) it.optInt("cmp") else null }

    fun formatProgressLabel(downloaded: Long, total: Long, rate: Long): String? =
        if (!isNativeActive) null
        else dispatch(
            JSONObject()
                .put("op", "format_progress_label")
                .put("downloaded", downloaded)
                .put("total", total)
                .put("rate", rate)
        )?.optString("text")

    fun stripAudioExtension(fileName: String): String? =
        if (!isNativeActive) null
        else dispatch(JSONObject().put("op", "strip_audio_extension").put("fileName", fileName))
            ?.optString("name")

    fun parseDateMillisFromFileName(fileName: String, tzOffsetMin: Int): Pair<Boolean, Long?>? {
        if (!isNativeActive) return null
        val resp = dispatch(
            JSONObject()
                .put("op", "parse_filename_date")
                .put("fileName", fileName)
                .put("tzOffsetMin", tzOffsetMin)
        ) ?: return null
        return true to (if (resp.isNull("millis")) null else resp.optLong("millis"))
    }

    fun deriveAutoTitle(transcript: String, fallback: String): String? =
        if (!isNativeActive) null
        else dispatch(
            JSONObject()
                .put("op", "derive_auto_title")
                .put("transcript", transcript)
                .put("fallback", fallback)
        )?.optString("title")

    fun buildSegments(
        tokens: List<String>,
        timestampsSec: FloatArray,
        chunkOffsetMs: Long,
        fallbackText: String,
        chunkDurationMs: Long
    ): List<TranscriptSegment>? {
        if (!isNativeActive) return null
        val tokArr = JSONArray().apply { tokens.forEach { put(it) } }
        val tsArr = JSONArray().apply { timestampsSec.forEach { put(it.toDouble()) } }
        val resp = dispatch(
            JSONObject()
                .put("op", "build_segments")
                .put("tokens", tokArr)
                .put("timestamps", tsArr)
                .put("chunkOffsetMs", chunkOffsetMs)
                .put("fallbackText", fallbackText)
                .put("chunkDurationMs", chunkDurationMs)
        ) ?: return null
        val arr = resp.optJSONArray("segments") ?: return null
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    TranscriptSegment(
                        startMs = o.optLong("startMs"),
                        endMs = o.optLong("endMs"),
                        text = o.optString("text")
                    )
                )
            }
        }
    }

    fun formatPlainText(note: VoiceNote, segments: List<TranscriptSegment>, tzOffsetMin: Int): String? {
        if (!isNativeActive) return null
        return dispatch(
            JSONObject()
                .put("op", "format_plain_text")
                .put("note", noteToJson(note))
                .put("segments", segmentsToJson(segments))
                .put("tzOffsetMin", tzOffsetMin)
        )?.optString("text")
    }

    fun formatMarkdown(note: VoiceNote, segments: List<TranscriptSegment>, tzOffsetMin: Int): String? {
        if (!isNativeActive) return null
        return dispatch(
            JSONObject()
                .put("op", "format_markdown")
                .put("note", noteToJson(note))
                .put("segments", segmentsToJson(segments))
                .put("tzOffsetMin", tzOffsetMin)
        )?.optString("text")
    }

    fun matchPlaceAliasIndex(lat: Double, lon: Double, aliases: List<PlaceAlias>): Pair<Boolean, Int?>? {
        if (!isNativeActive) return null
        val arr = JSONArray().apply {
            aliases.forEach { a ->
                put(
                    JSONObject()
                        .put("id", a.id)
                        .put("label", a.label)
                        .put("latitude", a.latitude)
                        .put("longitude", a.longitude)
                        .put("radiusMeters", a.radiusMeters)
                )
            }
        }
        val resp = dispatch(
            JSONObject()
                .put("op", "match_place_alias")
                .put("lat", lat)
                .put("lon", lon)
                .put("aliases", arr)
        ) ?: return null
        return true to (if (resp.isNull("index")) null else resp.optInt("index"))
    }

    fun filterNoteIds(notes: List<VoiceNote>, filter: NoteSearchFilter): List<Long>? {
        if (!isNativeActive) return null
        val filterObj = JSONObject().put("query", filter.query)
        filter.startDateMillis?.let { filterObj.put("startDateMillis", it) }
        filter.endDateMillis?.let { filterObj.put("endDateMillis", it) }
        filter.placeLabel?.let { filterObj.put("placeLabel", it) }
        filter.timeOfDay?.let { filterObj.put("timeOfDay", it.ordinal) }
        val resp = dispatch(
            JSONObject()
                .put("op", "filter_notes")
                .put("notes", notesToJson(notes))
                .put("filter", filterObj)
        ) ?: return null
        val arr = resp.optJSONArray("ids") ?: return null
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) add(arr.getLong(i))
        }
    }

    fun computeDayCounts(notes: List<VoiceNote>, year: Int, month: Int, tzOffsetMin: Int): Map<Int, Int>? {
        if (!isNativeActive) return null
        val resp = dispatch(
            JSONObject()
                .put("op", "compute_day_counts")
                .put("notes", notesToJson(notes))
                .put("year", year)
                .put("month", month)
                .put("tzOffsetMin", tzOffsetMin)
        ) ?: return null
        val countsObj = resp.optJSONObject("counts") ?: return null
        val map = mutableMapOf<Int, Int>()
        val keys = countsObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            k.toIntOrNull()?.let { day -> map[day] = countsObj.optInt(k) }
        }
        return map
    }

    fun summarizePlaces(notes: List<VoiceNote>): List<PlaceSummary>? {
        if (!isNativeActive) return null
        val resp = dispatch(
            JSONObject()
                .put("op", "summarize_places")
                .put("notes", notesToJson(notes))
        ) ?: return null
        val arr = resp.optJSONArray("places") ?: return null
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    PlaceSummary(
                        placeLabel = o.optString("placeLabel"),
                        noteCount = o.optInt("noteCount"),
                        latestMillis = o.optLong("latestMillis")
                    )
                )
            }
        }
    }

    private fun noteToJson(note: VoiceNote): JSONObject = JSONObject()
        .put("id", note.id)
        .put("title", note.title)
        .put("createdAtMillis", note.createdAtMillis)
        .put("durationMs", note.durationMs)
        .put("timeOfDay", note.timeOfDay.ordinal)
        .put("placeLabel", note.placeLabel)
        .put("transcriptText", note.transcriptText)
        .put("isImported", note.source == NoteSource.IMPORTED)

    private fun notesToJson(notes: List<VoiceNote>): JSONArray =
        JSONArray().apply { notes.forEach { put(noteToJson(it)) } }

    private fun segmentsToJson(segments: List<TranscriptSegment>): JSONArray =
        JSONArray().apply {
            segments.forEach { s ->
                put(
                    JSONObject()
                        .put("startMs", s.startMs)
                        .put("endMs", s.endMs)
                        .put("text", s.text)
                )
            }
        }

    fun findSplitPoints(
        frameRms: FloatArray,
        frameMs: Int,
        minChunkMs: Int,
        maxChunkMs: Int
    ): List<Int>? {
        if (!isNativeActive) return null
        val arr = JSONArray().apply { frameRms.forEach { put(it.toDouble()) } }
        val resp = dispatch(
            JSONObject()
                .put("op", "find_split_points")
                .put("frameRms", arr)
                .put("frameMs", frameMs)
                .put("minChunkMs", minChunkMs)
                .put("maxChunkMs", maxChunkMs)
        ) ?: return null
        val splits = resp.optJSONArray("splits") ?: return null
        return buildList(splits.length()) {
            for (i in 0 until splits.length()) add(splits.getInt(i))
        }
    }

    // ---- Blood bsqlite SQLite 3 Persistence Layer (Phase 2, v2.1.0) ----

    data class DbSnapshotData(
        val notes: List<VoiceNote>,
        val aliases: List<PlaceAlias>
    )

    data class DbDeleteNoteData(
        val deleted: Boolean,
        val audioPath: String?
    )

    fun dbInit(dbPath: String): Boolean? =
        if (!isNativeActive) null
        else dispatch(JSONObject().put("op", "db_init").put("dbPath", dbPath))?.optBoolean("ok")

    fun dbListAll(dbPath: String): DbSnapshotData? {
        if (!isNativeActive) return null
        val resp = dispatch(JSONObject().put("op", "db_list_all").put("dbPath", dbPath)) ?: return null
        val notesArr = resp.optJSONArray("notes") ?: return null
        val aliasesArr = resp.optJSONArray("aliases") ?: return null
        val notes = buildList(notesArr.length()) {
            for (i in 0 until notesArr.length()) {
                val o = notesArr.getJSONObject(i)
                val tod = runCatching { TimeOfDayBucket.valueOf(o.optString("timeOfDay")) }
                    .getOrDefault(TimeOfDayBucket.MORNING)
                val src = runCatching { NoteSource.valueOf(o.optString("source")) }
                    .getOrDefault(NoteSource.RECORDED)
                add(
                    VoiceNote(
                        id = o.optLong("id"),
                        title = o.optString("title"),
                        createdAtMillis = o.optLong("createdAtMillis"),
                        durationMs = o.optLong("durationMs"),
                        timeOfDay = tod,
                        placeLabel = o.optString("placeLabel"),
                        latitude = if (o.isNull("latitude")) null else o.optDouble("latitude"),
                        longitude = if (o.isNull("longitude")) null else o.optDouble("longitude"),
                        audioPath = o.optString("audioPath"),
                        transcriptText = o.optString("transcriptText"),
                        source = src
                    )
                )
            }
        }
        val aliases = buildList(aliasesArr.length()) {
            for (i in 0 until aliasesArr.length()) {
                val o = aliasesArr.getJSONObject(i)
                add(
                    PlaceAlias(
                        id = o.optLong("id"),
                        label = o.optString("label"),
                        latitude = o.optDouble("latitude"),
                        longitude = o.optDouble("longitude"),
                        radiusMeters = o.optDouble("radiusMeters", 150.0)
                    )
                )
            }
        }
        return DbSnapshotData(notes = notes, aliases = aliases)
    }

    fun dbListSegments(dbPath: String, noteId: Long): List<TranscriptSegment>? {
        if (!isNativeActive) return null
        val resp = dispatch(
            JSONObject()
                .put("op", "db_list_segments")
                .put("dbPath", dbPath)
                .put("noteId", noteId)
        ) ?: return null
        val arr = resp.optJSONArray("segments") ?: return null
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    TranscriptSegment(
                        id = o.optLong("id"),
                        noteId = o.optLong("noteId"),
                        startMs = o.optLong("startMs"),
                        endMs = o.optLong("endMs"),
                        text = o.optString("text")
                    )
                )
            }
        }
    }

    fun dbSaveNote(dbPath: String, note: VoiceNote, segments: List<TranscriptSegment>): Long? {
        if (!isNativeActive) return null
        val noteObj = JSONObject()
            .put("title", note.title)
            .put("createdAtMillis", note.createdAtMillis)
            .put("durationMs", note.durationMs)
            .put("timeOfDay", note.timeOfDay.name)
            .put("placeLabel", note.placeLabel)
            .put("audioPath", note.audioPath)
            .put("transcriptText", note.transcriptText)
            .put("source", note.source.name)
        if (note.latitude != null) noteObj.put("latitude", note.latitude) else noteObj.put("latitude", JSONObject.NULL)
        if (note.longitude != null) noteObj.put("longitude", note.longitude) else noteObj.put("longitude", JSONObject.NULL)
        val resp = dispatch(
            JSONObject()
                .put("op", "db_save_note")
                .put("dbPath", dbPath)
                .put("note", noteObj)
                .put("segments", segmentsToJson(segments))
        ) ?: return null
        return if (resp.has("id")) resp.optLong("id") else null
    }

    fun dbUpdateNoteMeta(dbPath: String, noteId: Long, title: String, placeLabel: String): Boolean? =
        if (!isNativeActive) null
        else dispatch(
            JSONObject()
                .put("op", "db_update_note_meta")
                .put("dbPath", dbPath)
                .put("noteId", noteId)
                .put("title", title)
                .put("placeLabel", placeLabel)
        )?.optBoolean("ok")

    fun dbUpdateSegmentText(dbPath: String, segmentId: Long, newText: String): Boolean? =
        if (!isNativeActive) null
        else dispatch(
            JSONObject()
                .put("op", "db_update_segment_text")
                .put("dbPath", dbPath)
                .put("segmentId", segmentId)
                .put("text", newText)
        )?.optBoolean("ok")

    fun dbReplaceSegments(
        dbPath: String,
        noteId: Long,
        segments: List<TranscriptSegment>,
        newTitle: String?
    ): Boolean? {
        if (!isNativeActive) return null
        val req = JSONObject()
            .put("op", "db_replace_segments")
            .put("dbPath", dbPath)
            .put("noteId", noteId)
            .put("segments", segmentsToJson(segments))
        if (!newTitle.isNullOrBlank()) req.put("newTitle", newTitle)
        return dispatch(req)?.optBoolean("ok")
    }

    fun dbAddSegment(dbPath: String, noteId: Long, startMs: Long, endMs: Long, text: String): Boolean? =
        if (!isNativeActive) null
        else dispatch(
            JSONObject()
                .put("op", "db_add_segment")
                .put("dbPath", dbPath)
                .put("noteId", noteId)
                .put("startMs", startMs)
                .put("endMs", endMs)
                .put("text", text)
        )?.optBoolean("ok")

    fun dbDeleteNote(dbPath: String, noteId: Long): DbDeleteNoteData? {
        if (!isNativeActive) return null
        val resp = dispatch(
            JSONObject()
                .put("op", "db_delete_note")
                .put("dbPath", dbPath)
                .put("noteId", noteId)
        ) ?: return null
        return DbDeleteNoteData(
            deleted = resp.optBoolean("ok"),
            audioPath = if (resp.isNull("audioPath")) null else resp.optString("audioPath")
        )
    }

    fun dbUpsertPlaceAlias(dbPath: String, alias: PlaceAlias): Long? {
        if (!isNativeActive) return null
        val resp = dispatch(
            JSONObject()
                .put("op", "db_upsert_place_alias")
                .put("dbPath", dbPath)
                .put("label", alias.label)
                .put("latitude", alias.latitude)
                .put("longitude", alias.longitude)
                .put("radiusMeters", alias.radiusMeters)
        ) ?: return null
        return if (resp.has("id")) resp.optLong("id") else null
    }

    fun dbDeletePlaceAlias(dbPath: String, aliasId: Long): Boolean? =
        if (!isNativeActive) null
        else dispatch(
            JSONObject()
                .put("op", "db_delete_place_alias")
                .put("dbPath", dbPath)
                .put("aliasId", aliasId)
        )?.optBoolean("ok")

    fun assignSpeakers(
        segments: List<TranscriptSegment>,
        turns: List<com.malnote.app.domain.SpeakerTurn>
    ): List<TranscriptSegment>? {
        if (!isNativeActive) return null
        val turnArr = JSONArray().apply {
            turns.forEach { t ->
                put(
                    JSONObject()
                        .put("startMs", t.startMs)
                        .put("endMs", t.endMs)
                        .put("speaker", t.speaker)
                )
            }
        }
        val resp = dispatch(
            JSONObject()
                .put("op", "assign_speakers")
                .put("segments", segmentsToJson(segments))
                .put("turns", turnArr)
        ) ?: return null
        val arr = resp.optJSONArray("segments") ?: return null
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    TranscriptSegment(
                        id = segments.getOrNull(i)?.id ?: 0L,
                        noteId = segments.getOrNull(i)?.noteId ?: 0L,
                        startMs = o.optLong("startMs"),
                        endMs = o.optLong("endMs"),
                        text = o.optString("text")
                    )
                )
            }
        }
    }

    fun mergeSpeakerTurns(
        turns: List<com.malnote.app.domain.SpeakerTurn>,
        maxGapMs: Long = 600L,
        maxTurnMs: Long = 25_000L,
        minTurnMs: Long = 250L
    ): List<com.malnote.app.domain.SpeakerTurn>? {
        if (!isNativeActive) return null
        val turnArr = JSONArray().apply {
            turns.forEach { t ->
                put(
                    JSONObject()
                        .put("startMs", t.startMs)
                        .put("endMs", t.endMs)
                        .put("speaker", t.speaker)
                )
            }
        }
        val resp = dispatch(
            JSONObject()
                .put("op", "merge_speaker_turns")
                .put("turns", turnArr)
                .put("maxGapMs", maxGapMs)
                .put("maxTurnMs", maxTurnMs)
                .put("minTurnMs", minTurnMs)
        ) ?: return null
        val arr = resp.optJSONArray("turns") ?: return null
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    com.malnote.app.domain.SpeakerTurn(
                        startMs = o.optLong("startMs"),
                        endMs = o.optLong("endMs"),
                        speaker = o.optInt("speaker")
                    )
                )
            }
        }
    }

    fun summarySplit(transcript: String, maxChars: Int): List<String>? {
        if (!isNativeActive) return null
        val resp = dispatch(
            JSONObject()
                .put("op", "summary_split")
                .put("transcript", transcript)
                .put("maxChars", maxChars)
        ) ?: return null
        val arr = resp.optJSONArray("chunks") ?: return null
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) add(arr.optString(i))
        }
    }

    fun summaryBuildPrompt(mode: Int, text: String, index: Int = 1, total: Int = 1): String? {
        if (!isNativeActive) return null
        val resp = dispatch(
            JSONObject()
                .put("op", "summary_build_prompt")
                .put("mode", mode)
                .put("text", text)
                .put("index", index)
                .put("total", total)
        ) ?: return null
        return resp.optString("prompt").takeIf { it.isNotEmpty() }
    }

    fun summaryExtractTitle(summary: String): String? {
        if (!isNativeActive) return null
        val resp = dispatch(
            JSONObject()
                .put("op", "summary_extract_title")
                .put("summary", summary)
        ) ?: return null
        return resp.optString("title")
    }

    fun summaryVerifyGrounding(transcript: String, summary: String): String? {
        if (!isNativeActive) return null
        val resp = dispatch(
            JSONObject()
                .put("op", "summary_verify_grounding")
                .put("transcript", transcript)
                .put("summary", summary)
        ) ?: return null
        return resp.optString("text")
    }
}
