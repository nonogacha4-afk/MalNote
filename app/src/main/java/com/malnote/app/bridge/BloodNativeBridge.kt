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
            "Blood 0.0.30 Native (v$maj.$min.$pat)"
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
}
