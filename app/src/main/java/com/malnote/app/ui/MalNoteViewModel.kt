package com.malnote.app.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.malnote.app.BuildConfig
import com.malnote.app.audio.AndroidAudioSessionController
import com.malnote.app.audio.AudioImportHelper
import com.malnote.app.audio.TinyAsrEngine
import com.malnote.app.data.AndroidPlaceResolver
import com.malnote.app.data.AppUpdater
import com.malnote.app.data.NoteSummaryStore
import com.malnote.app.data.ReleaseInfo
import com.malnote.app.data.ResolvedPlace
import com.malnote.app.data.SqliteNoteSearchRepository
import com.malnote.app.domain.AudioSessionState
import com.malnote.app.domain.MeetingSummaryEngine
import com.malnote.app.domain.SpeakerAttributionEngine
import com.malnote.app.domain.SpeakerCountHint
import com.malnote.app.llm.LlmPackManager
import com.malnote.app.llm.LocalLlmBridge
import com.malnote.app.domain.DownloadProgressSnapshot
import com.malnote.app.domain.MalNoteTab
import com.malnote.app.domain.NoteExportFormatter
import com.malnote.app.domain.NoteSearchFilter
import com.malnote.app.domain.NoteSource
import com.malnote.app.domain.PlaceAlias
import com.malnote.app.domain.PlaceSummary
import com.malnote.app.domain.StorageStatsHelper
import com.malnote.app.domain.ThemePreference
import com.malnote.app.domain.TimeOfDayBucket
import com.malnote.app.domain.TimestampFormatter
import com.malnote.app.domain.TranscriptSegment
import com.malnote.app.domain.TranscriptSegmentBuilder
import com.malnote.app.domain.VoiceNote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface ModelPackUiState {
    data object NotInstalled : ModelPackUiState
    data class Downloading(val snapshot: DownloadProgressSnapshot) : ModelPackUiState
    data class Installed(val sizeBytes: Long) : ModelPackUiState
    data class Error(val message: String) : ModelPackUiState
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val release: ReleaseInfo) : UpdateUiState
    data class Downloading(val release: ReleaseInfo, val snapshot: DownloadProgressSnapshot) : UpdateUiState
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File) : UpdateUiState
    data class Error(val message: String, val retryRelease: ReleaseInfo? = null) : UpdateUiState
}

enum class DateRangePreset(val label: String) {
    ALL("전체"),
    TODAY("오늘"),
    LAST_7_DAYS("최근 7일"),
    THIS_MONTH("이번 달")
}

@OptIn(ExperimentalCoroutinesApi::class)
class MalNoteViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    val repository = SqliteNoteSearchRepository(appContext)
    val audioController = AndroidAudioSessionController(appContext)
    private val placeResolver = AndroidPlaceResolver(appContext) { repository.getPlaceAliasesSnapshot() }
    private val asrEngine = TinyAsrEngine(appContext)
    private val llmPackManager = LlmPackManager(appContext)
    private val summaryStore = NoteSummaryStore(appContext)

    private val _transcribingNoteIds = MutableStateFlow<Set<Long>>(emptySet())
    val transcribingNoteIds: StateFlow<Set<Long>> = _transcribingNoteIds.asStateFlow()

    private val _diarizingNoteIds = MutableStateFlow<Set<Long>>(emptySet())
    val diarizingNoteIds: StateFlow<Set<Long>> = _diarizingNoteIds.asStateFlow()

    private val _summarizingNoteIds = MutableStateFlow<Set<Long>>(emptySet())
    val summarizingNoteIds: StateFlow<Set<Long>> = _summarizingNoteIds.asStateFlow()

    private val _summaryProgressLabel = MutableStateFlow<String?>(null)
    val summaryProgressLabel: StateFlow<String?> = _summaryProgressLabel.asStateFlow()

    private val _activeNoteSummary = MutableStateFlow<String?>(null)
    val activeNoteSummary: StateFlow<String?> = _activeNoteSummary.asStateFlow()

    private val _liveCaptionText = MutableStateFlow("")
    val liveCaptionText: StateFlow<String> = _liveCaptionText.asStateFlow()

    private val _liveCommittedCount = MutableStateFlow(0)
    val liveCommittedCount: StateFlow<Int> = _liveCommittedCount.asStateFlow()

    private var liveCollectorJob: Job? = null
    private val liveCommittedSegments = mutableListOf<TranscriptSegment>()
    private var livePendingSamples = ArrayList<Float>(16_000 * 24)
    private var liveCommittedSamples: Long = 0L
    private var livePreviewSamplesCount: Int = 0
    private var livePreviewBusy: Boolean = false
    private val liveBufferLock = Any()

    private val _selectedTab = MutableStateFlow(MalNoteTab.NOTES)
    val selectedTab: StateFlow<MalNoteTab> = _selectedTab.asStateFlow()

    private val _filter = MutableStateFlow(NoteSearchFilter())
    val filter: StateFlow<NoteSearchFilter> = _filter.asStateFlow()

    private val _datePreset = MutableStateFlow(DateRangePreset.ALL)
    val datePreset: StateFlow<DateRangePreset> = _datePreset.asStateFlow()

    val notes: StateFlow<List<VoiceNote>> = _filter
        .flatMapLatest { f -> repository.observeNotes(f) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allNotes: StateFlow<List<VoiceNote>> = repository
        .observeNotes(NoteSearchFilter())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val placeSummaries: StateFlow<List<PlaceSummary>> = repository
        .observePlaces()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val placeAliases: StateFlow<List<PlaceAlias>> = repository
        .observePlaceAliases()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _calendarMonth = MutableStateFlow(YearMonth.now())
    val calendarMonth: StateFlow<YearMonth> = _calendarMonth.asStateFlow()

    private val _selectedCalendarDay = MutableStateFlow(LocalDate.now().dayOfMonth)
    val selectedCalendarDay: StateFlow<Int> = _selectedCalendarDay.asStateFlow()

    val calendarDayCounts: StateFlow<Map<Int, Int>> = _calendarMonth
        .flatMapLatest { ym -> repository.observeDayCounts(ym.year, ym.monthValue) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _activeDetailNoteId = MutableStateFlow<Long?>(null)
    val activeDetailNoteId: StateFlow<Long?> = _activeDetailNoteId.asStateFlow()

    val activeNoteSegments: StateFlow<List<TranscriptSegment>> = _activeDetailNoteId
        .flatMapLatest { id ->
            if (id != null) repository.observeSegments(id)
            else kotlinx.coroutines.flow.flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val audioState: StateFlow<AudioSessionState> = audioController.state
    val waveformHistory: StateFlow<List<Float>> = audioController.waveformHistory
    val amplitude: StateFlow<Float> = audioController.amplitude
    val playbackDurationMs: StateFlow<Long> = audioController.playbackDurationMs
    val isPlaybackPaused: StateFlow<Boolean> = audioController.isPlaybackPaused

    private val _recordingPlace = MutableStateFlow(ResolvedPlace("위치 확인 중…", null, null))
    val recordingPlace: StateFlow<ResolvedPlace> = _recordingPlace.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val prefs = appContext.getSharedPreferences("malnote_prefs", Context.MODE_PRIVATE)
    private val _themePreference = MutableStateFlow(
        runCatching {
            ThemePreference.valueOf(prefs.getString("theme_preference", ThemePreference.SYSTEM.name) ?: ThemePreference.SYSTEM.name)
        }.getOrDefault(ThemePreference.SYSTEM)
    )
    val themePreference: StateFlow<ThemePreference> = _themePreference.asStateFlow()

    private fun initialLlmPackState(): ModelPackUiState =
        if (llmPackManager.isInstalled()) {
            ModelPackUiState.Installed(llmPackManager.installedBytes())
        } else {
            ModelPackUiState.NotInstalled
        }

    private val _llmPackState = MutableStateFlow(initialLlmPackState())
    val llmPackState: StateFlow<ModelPackUiState> = _llmPackState.asStateFlow()

    private var llmDownloadJob: Job? = null

    private val _diarizationEnabled = MutableStateFlow(prefs.getBoolean("diarization_enabled", true))
    val diarizationEnabled: StateFlow<Boolean> = _diarizationEnabled.asStateFlow()

    private val _speakerCountHint = MutableStateFlow(
        runCatching {
            SpeakerCountHint.valueOf(
                prefs.getString("speaker_count_hint", SpeakerCountHint.AUTO.name) ?: SpeakerCountHint.AUTO.name
            )
        }.getOrDefault(SpeakerCountHint.AUTO)
    )
    val speakerCountHint: StateFlow<SpeakerCountHint> = _speakerCountHint.asStateFlow()

    private val _audioStorageBytes = MutableStateFlow(0L)
    val audioStorageBytes: StateFlow<Long> = _audioStorageBytes.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()
    private var downloadJob: Job? = null

    init {
        asrEngine.setDiarizationEnabled(_diarizationEnabled.value)
        asrEngine.setSpeakerCountHint(_speakerCountHint.value)
        refreshAudioStorageBytes()
        checkForUpdate(manual = false)
    }

    fun setDiarizationEnabled(enabled: Boolean) {
        _diarizationEnabled.value = enabled
        asrEngine.setDiarizationEnabled(enabled)
        prefs.edit().putBoolean("diarization_enabled", enabled).apply()
    }

    fun setSpeakerCountHint(hint: SpeakerCountHint) {
        _speakerCountHint.value = hint
        asrEngine.setSpeakerCountHint(hint)
        prefs.edit().putString("speaker_count_hint", hint.name).apply()
    }

    fun startLlmPackDownload() {
        if (_llmPackState.value is ModelPackUiState.Downloading) return
        _llmPackState.value = ModelPackUiState.Downloading(
            DownloadProgressSnapshot(totalBytes = LlmPackManager.TOTAL_EXPECTED_BYTES)
        )
        val job = viewModelScope.launch {
            try {
                val res = llmPackManager.downloadPack { snapshot ->
                    _llmPackState.value = ModelPackUiState.Downloading(snapshot)
                }
                res.onSuccess {
                    _llmPackState.value = ModelPackUiState.Installed(llmPackManager.installedBytes())
                    _toastMessage.value = "Kanana-nano 2.1B 회의록 정리 모델을 설치했어요."
                }.onFailure { err ->
                    _llmPackState.value = ModelPackUiState.Error(
                        err.message ?: "AI 정리 모델 다운로드에 실패했어요."
                    )
                }
            } catch (ce: CancellationException) {
                _llmPackState.value = initialLlmPackState()
                throw ce
            } finally {
                llmDownloadJob = null
            }
        }
        llmDownloadJob = job
    }

    fun cancelLlmPackDownload() {
        llmDownloadJob?.cancel()
    }

    fun deleteLlmPack() {
        llmDownloadJob?.cancel()
        llmDownloadJob = null
        LocalLlmBridge.release()
        llmPackManager.deletePack()
        _llmPackState.value = ModelPackUiState.NotInstalled
        _toastMessage.value = "AI 회의록 정리 모델을 삭제했어요."
    }

    fun setThemePreference(pref: ThemePreference) {
        _themePreference.value = pref
        prefs.edit().putString("theme_preference", pref.name).apply()
    }

    fun refreshAudioStorageBytes() {
        viewModelScope.launch {
            val dir = File(appContext.filesDir, "recordings")
            val total = if (dir.exists()) {
                dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            } else {
                0L
            }
            _audioStorageBytes.value = total
        }
    }

    fun cleanupAudioOlderThanDays(days: Int = 30) {
        viewModelScope.launch {
            val cutoff = System.currentTimeMillis() - days.toLong() * 24L * 60L * 60L * 1000L
            val candidates = StorageStatsHelper.findAudioFilesOlderThan(allNotes.value, cutoff)
            var deletedCount = 0
            for (note in candidates) {
                val f = File(note.audioPath)
                if (f.exists() && f.delete()) {
                    deletedCount += 1
                }
            }
            refreshAudioStorageBytes()
            _toastMessage.value = if (deletedCount > 0) {
                "${days}일 지난 원본 오디오 ${deletedCount}개를 정리했어요 (텍스트 유지)"
            } else {
                "${days}일 지난 정리 대상 오디오 파일이 없어요"
            }
        }
    }

    fun selectTab(tab: MalNoteTab) {
        _selectedTab.value = tab
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun setSearchQuery(query: String) {
        _filter.value = _filter.value.copy(query = query)
    }

    fun selectDatePreset(preset: DateRangePreset) {
        _datePreset.value = preset
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val (start, end) = when (preset) {
            DateRangePreset.ALL -> null to null
            DateRangePreset.TODAY -> {
                today.atStartOfDay(zone).toInstant().toEpochMilli() to
                    today.atTime(LocalTime.MAX).atZone(zone).toInstant().toEpochMilli()
            }
            DateRangePreset.LAST_7_DAYS -> {
                today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli() to
                    today.atTime(LocalTime.MAX).atZone(zone).toInstant().toEpochMilli()
            }
            DateRangePreset.THIS_MONTH -> {
                val ym = YearMonth.from(today)
                ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() to
                    ym.atEndOfMonth().atTime(LocalTime.MAX).atZone(zone).toInstant().toEpochMilli()
            }
        }
        _filter.value = _filter.value.copy(startDateMillis = start, endDateMillis = end)
    }

    fun selectPlaceFilter(placeLabel: String?) {
        _filter.value = _filter.value.copy(
            placeLabel = if (_filter.value.placeLabel == placeLabel) null else placeLabel
        )
    }

    fun jumpToPlaceInNotes(placeLabel: String) {
        _filter.value = NoteSearchFilter(placeLabel = placeLabel)
        _datePreset.value = DateRangePreset.ALL
        _selectedTab.value = MalNoteTab.NOTES
    }

    fun selectTimeOfDayFilter(bucket: TimeOfDayBucket?) {
        _filter.value = _filter.value.copy(
            timeOfDay = if (_filter.value.timeOfDay == bucket) null else bucket
        )
    }

    fun resetFilters() {
        _datePreset.value = DateRangePreset.ALL
        _filter.value = NoteSearchFilter()
    }

    fun stepCalendarMonth(delta: Long) {
        val next = _calendarMonth.value.plusMonths(delta)
        _calendarMonth.value = next
        _selectedCalendarDay.value = _selectedCalendarDay.value.coerceIn(1, next.lengthOfMonth())
    }

    fun selectCalendarDay(day: Int) {
        _selectedCalendarDay.value = day.coerceIn(1, _calendarMonth.value.lengthOfMonth())
    }

    fun openNoteDetail(noteId: Long) {
        _activeDetailNoteId.value = noteId
        _activeNoteSummary.value = summaryStore.getSummary(noteId)
    }

    fun closeNoteDetail() {
        _activeDetailNoteId.value = null
        _activeNoteSummary.value = null
    }

    fun startRecordingSession() {
        viewModelScope.launch {
            resetLiveTranscriptionState()
            _recordingPlace.value = ResolvedPlace("위치 확인 중…", null, null)
            launch {
                _recordingPlace.value = placeResolver.resolveCurrentLocation()
            }
            val result = audioController.startRecording()
            result.onSuccess {
                startLiveCaptionCollector()
            }.onFailure { err ->
                _toastMessage.value = err.message ?: "마이크 권한을 확인해 주세요."
            }
        }
    }

    private fun resetLiveTranscriptionState() {
        liveCollectorJob?.cancel()
        liveCollectorJob = null
        synchronized(liveBufferLock) {
            livePendingSamples.clear()
            liveCommittedSegments.clear()
            liveCommittedSamples = 0L
            livePreviewSamplesCount = 0
            livePreviewBusy = false
        }
        _liveCaptionText.value = ""
        _liveCommittedCount.value = 0
    }

    private fun startLiveCaptionCollector() {
        liveCollectorJob?.cancel()
        liveCollectorJob = viewModelScope.launch {
            val sr = 16_000
            val commitThreshold = sr * 20       // Commit finalized SenseVoice chunk every ~20s
            val previewInterval = (sr * 3.5).toInt() // Refresh live caption every ~3.5s
            audioController.pcmChunks.collect { chunk ->
                var sliceToCommit: FloatArray? = null
                var commitOffsetMs = 0L
                var sliceToPreview: FloatArray? = null

                synchronized(liveBufferLock) {
                    for (s in chunk) livePendingSamples.add(s)
                    livePreviewSamplesCount += chunk.size

                    if (livePendingSamples.size >= commitThreshold) {
                        sliceToCommit = livePendingSamples.toFloatArray()
                        commitOffsetMs = (liveCommittedSamples * 1000L) / sr
                        liveCommittedSamples += livePendingSamples.size
                        livePendingSamples.clear()
                        livePreviewSamplesCount = 0
                    } else if (!livePreviewBusy && livePreviewSamplesCount >= previewInterval && livePendingSamples.size >= sr) {
                        val take = minOf(livePendingSamples.size, sr * 8)
                        val startIdx = livePendingSamples.size - take
                        sliceToPreview = FloatArray(take) { i -> livePendingSamples[startIdx + i] }
                        livePreviewSamplesCount = 0
                        livePreviewBusy = true
                    }
                }

                sliceToCommit?.let { pcm ->
                    val segs = runCatching { asrEngine.transcribePcmSlice(pcm, commitOffsetMs) }
                        .getOrDefault(emptyList())
                    if (segs.isNotEmpty()) {
                        synchronized(liveBufferLock) {
                            liveCommittedSegments.addAll(segs)
                            _liveCommittedCount.value = liveCommittedSegments.size
                        }
                        _liveCaptionText.value = segs.last().text
                    }
                }

                sliceToPreview?.let { pcm ->
                    launch {
                        try {
                            val segs = runCatching { asrEngine.transcribePcmSlice(pcm, 0L) }
                                .getOrDefault(emptyList())
                            val preview = segs.joinToString(" ") { it.text }.trim()
                            if (preview.isNotEmpty()) {
                                _liveCaptionText.value = preview
                            }
                        } finally {
                            synchronized(liveBufferLock) { livePreviewBusy = false }
                        }
                    }
                }
            }
        }
    }

    fun pauseRecording() = audioController.pauseRecording()
    fun resumeRecording() = audioController.resumeRecording()

    fun discardRecording() {
        resetLiveTranscriptionState()
        audioController.discardRecording()
        _toastMessage.value = "녹음을 취소했어요."
    }

    fun stopAndSaveRecording() {
        viewModelScope.launch {
            val result = audioController.stopRecording()
            liveCollectorJob?.cancel()
            liveCollectorJob = null

            val committedSnapshot: List<TranscriptSegment>
            val tailPcm: FloatArray
            val tailOffsetMs: Long
            synchronized(liveBufferLock) {
                committedSnapshot = liveCommittedSegments.toList()
                tailPcm = livePendingSamples.toFloatArray()
                tailOffsetMs = (liveCommittedSamples * 1000L) / 16_000L
                livePendingSamples.clear()
                liveCommittedSegments.clear()
                liveCommittedSamples = 0L
                livePreviewSamplesCount = 0
            }
            _liveCaptionText.value = ""
            _liveCommittedCount.value = 0

            result.onSuccess { (audioPath, durationMs) ->
                if (durationMs < 400L) {
                    runCatching { File(audioPath).delete() }
                    _toastMessage.value = "녹음이 너무 짧아 저장하지 않았어요."
                    return@onSuccess
                }
                val nowMs = System.currentTimeMillis()
                val localDateTime = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
                val bucket = TimeOfDayBucket.fromHour(localDateTime.hour)
                val place = _recordingPlace.value.let {
                    if (it.label == "위치 확인 중…") ResolvedPlace("장소 미지정", null, null) else it
                }
                val titleFormatter = DateTimeFormatter.ofPattern("M월 d일 HH:mm 메모", Locale.KOREA)
                val title = localDateTime.format(titleFormatter)
                val placeholderText = if (committedSnapshot.isNotEmpty()) {
                    "마지막 구간 정리 중… (${TimestampFormatter.formatMs(durationMs)})"
                } else {
                    "오프라인 AI가 받아쓰는 중… (${TimestampFormatter.formatMs(durationMs)})"
                }
                val savedId = repository.saveNote(
                    note = VoiceNote(
                        title = title,
                        createdAtMillis = nowMs,
                        durationMs = durationMs,
                        timeOfDay = bucket,
                        placeLabel = place.label,
                        latitude = place.latitude,
                        longitude = place.longitude,
                        audioPath = audioPath,
                        transcriptText = placeholderText,
                        source = NoteSource.RECORDED
                    ),
                    segments = if (committedSnapshot.isNotEmpty()) committedSnapshot else listOf(
                        TranscriptSegment(startMs = 0L, endMs = durationMs, text = placeholderText)
                    )
                )
                _activeDetailNoteId.value = savedId
                _activeNoteSummary.value = null
                refreshAudioStorageBytes()

                if (committedSnapshot.isNotEmpty()) {
                    // Fast path: flush ONLY the final 0..20s tail (1-3s even for a 60-minute meeting!)
                    _transcribingNoteIds.value = _transcribingNoteIds.value + savedId
                    launch {
                        try {
                            val tailSegs = if (tailPcm.size >= 4000) {
                                runCatching { asrEngine.transcribePcmSlice(tailPcm, tailOffsetMs) }
                                    .getOrDefault(emptyList())
                            } else emptyList()
                            val combined = committedSnapshot + tailSegs
                            val fullText = combined.joinToString(" ") { it.text }.trim()
                            val autoTitle = TranscriptSegmentBuilder.deriveAutoTitle(fullText, title)
                            repository.replaceSegments(savedId, combined, newTitle = autoTitle)
                            _toastMessage.value = "회의 텍스트 완성 (${combined.size}개 구간)"
                        } finally {
                            _transcribingNoteIds.value = _transcribingNoteIds.value - savedId
                        }
                    }
                } else {
                    _toastMessage.value = "저장 완료 · 오프라인 AI 받아쓰기 시작"
                    transcribeNoteInternal(savedId, audioPath, title, durationMs)
                }
            }.onFailure { err ->
                _toastMessage.value = err.message ?: "녹음 저장에 실패했어요."
            }
        }
    }

    fun diarizeNote(note: VoiceNote) {
        if (_diarizingNoteIds.value.contains(note.id) || _transcribingNoteIds.value.contains(note.id)) return
        _diarizingNoteIds.value = _diarizingNoteIds.value + note.id
        _toastMessage.value = "CAM++ 화자 분리를 시작했어요 (5분 구간 스트리밍)…"
        viewModelScope.launch {
            try {
                val existingSegs = activeNoteSegments.value.filter { it.noteId == note.id || it.noteId == 0L }
                if (existingSegs.isEmpty()) {
                    _toastMessage.value = "먼저 받아쓰기를 완료해 주세요."
                    return@launch
                }
                val turns = asrEngine.diarizeFileWindowed(note.audioPath, _speakerCountHint.value)
                if (turns.isEmpty()) {
                    _toastMessage.value = "화자 구간을 찾지 못했어요."
                    return@launch
                }
                val attributed = SpeakerAttributionEngine.assignSpeakers(existingSegs, turns)
                repository.replaceSegments(note.id, attributed)
                val speakerCount = attributed.mapNotNull {
                    SpeakerAttributionEngine.parseSpeakerPrefix(it.text).first
                }.distinct().size
                _toastMessage.value = "화자 분리 완료 (${speakerCount}명 구분됨)"
            } catch (t: Throwable) {
                _toastMessage.value = "화자 분리 실패: ${t.message ?: "다시 시도해 주세요"}"
            } finally {
                _diarizingNoteIds.value = _diarizingNoteIds.value - note.id
            }
        }
    }

    fun summarizeNote(note: VoiceNote) {
        if (_summarizingNoteIds.value.contains(note.id)) return
        if (!llmPackManager.isInstalled()) {
            _toastMessage.value = "먼저 [설정 → AI 회의록 정리 모델]에서 Kanana-nano 2.1B를 받아주세요."
            return
        }
        if (!LocalLlmBridge.isAvailable) {
            _toastMessage.value = "이 기기 ABI에서는 로컬 LLM을 지원하지 않아요 (ARM64 전용)."
            return
        }
        val transcript = note.transcriptText.trim()
        if (transcript.length < 10 || transcript.startsWith("오프라인 AI가")) {
            _toastMessage.value = "정리할 녹취 내용이 부족해요."
            return
        }
        _summarizingNoteIds.value = _summarizingNoteIds.value + note.id
        _summaryProgressLabel.value = "AI 모델 불러오는 중…"
        viewModelScope.launch {
            try {
                val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    // Release SenseVoice ASR before loading 1.3 GB LLM to keep RAM comfortable
                    asrEngine.releaseAsrOnly()
                    LocalLlmBridge.ensureLoaded(llmPackManager.modelFile(), numThreads = 4, nCtx = 4096)
                }
                if (!ok) {
                    _toastMessage.value = "AI 모델 초기화에 실패했어요."
                    return@launch
                }
                val summary = MeetingSummaryEngine.summarize(
                    transcript = transcript,
                    onProgress = { _, _, label -> _summaryProgressLabel.value = label },
                    generate = { prompt, maxTokens ->
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            LocalLlmBridge.generate(prompt, maxTokens)
                        }
                    }
                )
                if (summary.isNotBlank()) {
                    summaryStore.saveSummary(note.id, summary)
                    if (_activeDetailNoteId.value == note.id) {
                        _activeNoteSummary.value = summary
                    }
                    _toastMessage.value = "AI 회의록 정리를 완료했어요."
                } else {
                    _toastMessage.value = "요약 결과가 비어 있어요. 다시 시도해 주세요."
                }
            } catch (t: Throwable) {
                _toastMessage.value = "회의록 정리 실패: ${t.message ?: "다시 시도해 주세요"}"
            } finally {
                // Free LLM RAM right after summarization
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    LocalLlmBridge.release()
                }
                _summaryProgressLabel.value = null
                _summarizingNoteIds.value = _summarizingNoteIds.value - note.id
            }
        }
    }

    fun applySuggestedTitle(noteId: Long, title: String) {
        val current = allNotes.value.firstOrNull { it.id == noteId } ?: return
        updateNoteMeta(noteId, title.trim(), current.placeLabel)
    }

    fun copySummaryText(context: Context, summary: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("말노트 회의록 요약", summary))
        _toastMessage.value = "요약 내용을 복사했어요."
    }

    fun retranscribeNote(note: VoiceNote) {
        if (_transcribingNoteIds.value.contains(note.id)) return
        _toastMessage.value = "오프라인 AI로 다시 받아쓰는 중…"
        transcribeNoteInternal(note.id, note.audioPath, note.title, note.durationMs)
    }

    fun importAudioUri(uri: Uri, placeLabel: String) {
        viewModelScope.launch {
            _toastMessage.value = "음성 파일 불러오는 중…"
            val res = AudioImportHelper.importFromUri(appContext, uri)
            res.onSuccess { imported ->
                val dt = Instant.ofEpochMilli(imported.createdAtMillis).atZone(ZoneId.systemDefault())
                val bucket = TimeOfDayBucket.fromHour(dt.hour)
                val cleanPlace = placeLabel.trim().ifBlank { "장소 미지정" }
                val placeholderText = "오프라인 AI가 불러온 파일을 받아쓰는 중…"
                val savedId = repository.saveNote(
                    note = VoiceNote(
                        title = imported.displayTitle,
                        createdAtMillis = imported.createdAtMillis,
                        durationMs = imported.durationMs,
                        timeOfDay = bucket,
                        placeLabel = cleanPlace,
                        audioPath = imported.localPath,
                        transcriptText = placeholderText,
                        source = NoteSource.IMPORTED
                    ),
                    segments = listOf(
                        TranscriptSegment(
                            startMs = 0L,
                            endMs = imported.durationMs.coerceAtLeast(1000L),
                            text = placeholderText
                        )
                    )
                )
                _selectedTab.value = MalNoteTab.NOTES
                _activeDetailNoteId.value = savedId
                _toastMessage.value = "불러오기 완료 · 오프라인 AI 받아쓰기 시작"
                refreshAudioStorageBytes()
                transcribeNoteInternal(savedId, imported.localPath, imported.displayTitle, imported.durationMs)
            }.onFailure { err ->
                _toastMessage.value = "파일 불러오기 실패: ${err.message ?: "지원하지 않는 형식"}"
            }
        }
    }

    private fun transcribeNoteInternal(
        noteId: Long,
        audioPath: String,
        fallbackTitle: String,
        durationMs: Long
    ) {
        _transcribingNoteIds.value = _transcribingNoteIds.value + noteId
        viewModelScope.launch {
            try {
                val segments = asrEngine.transcribeFile(audioPath)
                if (segments.isEmpty()) {
                    val emptyMsg = "음성이 감지되지 않았어요. 직접 텍스트를 입력하거나 다시 받아쓰기를 눌러주세요."
                    repository.replaceSegments(
                        noteId = noteId,
                        segments = listOf(TranscriptSegment(startMs = 0L, endMs = durationMs.coerceAtLeast(1000L), text = emptyMsg))
                    )
                    _toastMessage.value = "음성이 감지되지 않았어요."
                } else {
                    val fullText = segments.joinToString(" ") { it.text }.trim()
                    val autoTitle = if (fallbackTitle.endsWith(" 메모")) {
                        TranscriptSegmentBuilder.deriveAutoTitle(fullText, fallbackTitle)
                    } else {
                        null
                    }
                    repository.replaceSegments(noteId, segments, newTitle = autoTitle)
                    _toastMessage.value = "오프라인 받아쓰기 완료 (${segments.size}개 구간)"
                }
            } catch (t: Throwable) {
                val errMsg = "받아쓰기 오류: ${t.message ?: "모델 초기화 실패"} (다시 받아쓰기를 눌러보세요)"
                repository.replaceSegments(
                    noteId = noteId,
                    segments = listOf(TranscriptSegment(startMs = 0L, endMs = durationMs.coerceAtLeast(1000L), text = errMsg))
                )
                _toastMessage.value = "받아쓰기 실패: ${t.message ?: "다시 시도해 주세요"}"
            } finally {
                _transcribingNoteIds.value = _transcribingNoteIds.value - noteId
            }
        }
    }

    fun togglePlayNote(note: VoiceNote) {
        viewModelScope.launch {
            val cur = audioController.state.value
            if (cur.activeNoteId == note.id) {
                audioController.togglePausePlayback()
            } else {
                audioController.play(note.id, note.audioPath, 0L)
            }
        }
    }

    fun playNoteAt(note: VoiceNote, startMs: Long) {
        viewModelScope.launch {
            audioController.play(note.id, note.audioPath, startMs)
        }
    }

    fun seekPlayback(positionMs: Long) {
        viewModelScope.launch {
            audioController.seekTo(positionMs)
        }
    }

    fun skipPlaybackBy(deltaMs: Long) {
        viewModelScope.launch {
            val next = (audioController.state.value.playbackPositionMs + deltaMs).coerceAtLeast(0L)
            audioController.seekTo(next)
        }
    }

    fun updateNoteMeta(noteId: Long, title: String, placeLabel: String) {
        viewModelScope.launch {
            repository.updateNoteMeta(noteId, title, placeLabel)
            _toastMessage.value = "노트 정보를 저장했어요."
        }
    }

    fun updateSegmentText(segmentId: Long, newText: String) {
        viewModelScope.launch {
            repository.updateSegmentText(segmentId, newText)
            _toastMessage.value = "내용을 수정했어요."
        }
    }

    fun addMemoSegment(noteId: Long, startMs: Long, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.addSegment(noteId, startMs, startMs + 3000L, text)
            _toastMessage.value = "${TimestampFormatter.formatMs(startMs)} 구간 메모 추가됨"
        }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch {
            if (audioController.state.value.activeNoteId == noteId) {
                audioController.stopPlayback()
            }
            repository.deleteNote(noteId)
            summaryStore.deleteSummary(noteId)
            if (_activeDetailNoteId.value == noteId) {
                _activeDetailNoteId.value = null
                _activeNoteSummary.value = null
            }
            refreshAudioStorageBytes()
            _toastMessage.value = "노트를 삭제했어요."
        }
    }

    fun registerCurrentPlaceAlias(label: String) {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) {
            _toastMessage.value = "장소 이름을 입력해 주세요."
            return
        }
        viewModelScope.launch {
            val loc = placeResolver.readLastKnownLocation()
            if (loc == null) {
                _toastMessage.value = "현재 GPS 위치를 찾을 수 없어요. 위치 권한과 GPS를 확인해 주세요."
                return@launch
            }
            repository.upsertPlaceAlias(
                PlaceAlias(
                    label = trimmed,
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    radiusMeters = 150.0
                )
            )
            _toastMessage.value = "'$trimmed' (반경 150m) 장소 별명을 등록했어요."
        }
    }

    fun deletePlaceAlias(aliasId: Long) {
        viewModelScope.launch {
            repository.deletePlaceAlias(aliasId)
            _toastMessage.value = "장소 별명을 삭제했어요."
        }
    }

    fun copyNoteText(context: Context, note: VoiceNote, segments: List<TranscriptSegment>) {
        val formatted = NoteExportFormatter.formatPlainText(note, segments)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(note.title, formatted))
        _toastMessage.value = "클립보드에 복사했어요."
    }

    fun shareNoteText(
        context: Context,
        note: VoiceNote,
        segments: List<TranscriptSegment>,
        asMarkdown: Boolean
    ) {
        val body = if (asMarkdown) {
            NoteExportFormatter.formatMarkdown(note, segments)
        } else {
            NoteExportFormatter.formatPlainText(note, segments)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (asMarkdown) "text/markdown" else "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, if (asMarkdown) "${note.title}.md" else note.title)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooserTitle = if (asMarkdown) "마크다운(.md)으로 공유" else "일반 텍스트로 공유"
        context.startActivity(Intent.createChooser(intent, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun checkForUpdate(manual: Boolean) {
        val cur = _updateState.value
        if (cur is UpdateUiState.Checking || cur is UpdateUiState.Downloading) return
        if (manual) _updateState.value = UpdateUiState.Checking
        viewModelScope.launch {
            val result = AppUpdater.checkLatestRelease(BuildConfig.VERSION_NAME)
            result.onSuccess { release ->
                _updateState.value = when {
                    release != null -> UpdateUiState.Available(release)
                    manual -> UpdateUiState.UpToDate
                    else -> UpdateUiState.Idle
                }
            }.onFailure { err ->
                _updateState.value = if (manual) {
                    UpdateUiState.Error(err.message ?: "업데이트 확인에 실패했어요.")
                } else {
                    UpdateUiState.Idle
                }
            }
        }
    }

    fun startUpdateDownload(release: ReleaseInfo) {
        if (_updateState.value is UpdateUiState.Downloading) return
        _updateState.value = UpdateUiState.Downloading(
            release,
            DownloadProgressSnapshot(totalBytes = release.sizeBytes)
        )
        val job = viewModelScope.launch {
            try {
                val res = AppUpdater.downloadApk(appContext, release.apkDownloadUrl) { snapshot ->
                    _updateState.value = UpdateUiState.Downloading(release, snapshot)
                }
                res.onSuccess { apkFile ->
                    _updateState.value = UpdateUiState.ReadyToInstall(release, apkFile)
                    AppUpdater.launchApkInstaller(appContext, apkFile)
                }.onFailure { err ->
                    _updateState.value = UpdateUiState.Error(
                        message = err.message ?: "다운로드에 실패했어요.",
                        retryRelease = release
                    )
                }
            } catch (ce: CancellationException) {
                _updateState.value = UpdateUiState.Available(release)
                throw ce
            } finally {
                downloadJob = null
            }
        }
        downloadJob = job
    }

    fun cancelUpdateDownload() {
        downloadJob?.cancel()
    }

    fun installApk(apkFile: File) {
        AppUpdater.launchApkInstaller(appContext, apkFile)
    }

    override fun onCleared() {
        super.onCleared()
        liveCollectorJob?.cancel()
        audioController.release()
        asrEngine.release()
        LocalLlmBridge.release()
    }
}
