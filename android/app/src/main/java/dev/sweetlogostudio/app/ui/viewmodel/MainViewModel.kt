package dev.sweetlogostudio.app.ui.viewmodel

import dev.sweetlogostudio.app.data.audio.neighbourSound
import dev.sweetlogostudio.app.data.audio.previousRestarts
import dev.sweetlogostudio.app.core.anim.clampAnimDuration
import dev.sweetlogostudio.app.core.anim.defaultAnimSec

import android.app.Application
import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.sweetlogostudio.app.core.codec.BootAnimBuilder
import dev.sweetlogostudio.app.core.codec.LogoFormat
import dev.sweetlogostudio.app.core.root.RootEngine
import dev.sweetlogostudio.app.core.root.RootSnapshot
import dev.sweetlogostudio.app.data.audio.AudioPlayerController
import dev.sweetlogostudio.app.data.audio.PlaybackState
import dev.sweetlogostudio.app.data.audio.SoundItem
import dev.sweetlogostudio.app.data.audio.SoundRepository
import dev.sweetlogostudio.app.data.model.AnimEndMode
import dev.sweetlogostudio.app.data.model.ApplyProgress
import dev.sweetlogostudio.app.data.model.BootAnimEntry
import dev.sweetlogostudio.app.data.model.ConversionProgress
import dev.sweetlogostudio.app.data.model.FitMode
import dev.sweetlogostudio.app.data.model.ImportFolderFile
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.data.model.AppSettings
import dev.sweetlogostudio.app.data.model.ThemeMode
import dev.sweetlogostudio.app.data.model.PillKind
import dev.sweetlogostudio.app.data.model.PillMessage
import dev.sweetlogostudio.app.data.model.Slot13Default
import dev.sweetlogostudio.app.data.model.StepItem
import dev.sweetlogostudio.app.data.model.StepStatus
import dev.sweetlogostudio.app.data.model.StudioEditorState
import dev.sweetlogostudio.app.data.prefs.AppSettingsStore
import dev.sweetlogostudio.app.data.update.ReleaseCatalogItem
import dev.sweetlogostudio.app.data.update.UpdateCatalog
import dev.sweetlogostudio.app.data.update.UpdateManager
import dev.sweetlogostudio.app.data.update.UpdateState
import dev.sweetlogostudio.app.core.log.StudioLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val settingsStore = AppSettingsStore(appContext)
    private val debugPrefs = appContext.getSharedPreferences("debug", android.content.Context.MODE_PRIVATE)
        .also { StudioLog.verbose = it.getBoolean("verbose", true) }
    private val rootEngine = RootEngine(appContext)
    val updateManager = UpdateManager(appContext)
    val updateState: StateFlow<UpdateState> = updateManager.updateState
    val updateCatalog: StateFlow<UpdateCatalog> = updateManager.updateCatalog

    val soundRepository = SoundRepository(appContext, rootEngine)
    val audioPlayer = AudioPlayerController(appContext, viewModelScope)

    val sounds: StateFlow<List<SoundItem>> = soundRepository.sounds
    val activeSoundId: StateFlow<String?> = soundRepository.activeSoundId
    val playbackState: StateFlow<PlaybackState> = audioPlayer.playbackState

    fun checkForUpdates(silent: Boolean = false) = updateManager.checkForUpdates(silent)
    fun startUpdateDownload(item: ReleaseCatalogItem) = updateManager.startDownload(item)
    fun pauseUpdateDownload() = updateManager.pauseDownload()
    fun installUpdate(file: File) = updateManager.installUpdate(file)

    fun togglePlaySound(sound: SoundItem) = audioPlayer.togglePlayPause(sound)
    fun seekSound(progress: Float) = audioPlayer.seekTo(progress)
    fun jumpSound(seconds: Int) = audioPlayer.jump(seconds)
    fun toggleLoopSound() = audioPlayer.toggleLoop()
    fun stopSound() = audioPlayer.stop()

    /** Next (+1) or previous (-1) track of the library; "previous" first rewinds a track under way. */
    fun skipSound(step: Int) {
        val playback = playbackState.value
        val current = playback.currentSound ?: return
        if (step < 0 && previousRestarts(playback.currentPositionMs)) {
            audioPlayer.seekTo(0f)
            return
        }
        val target = neighbourSound(sounds.value, current.id, step)
        if (target != null) audioPlayer.play(target) else audioPlayer.seekTo(0f)
    }

    fun importSound(uri: Uri) {
        viewModelScope.launch {
            soundRepository.importAudio(uri).onSuccess { item ->
                showPill("Imported: ${item.title}", PillKind.Success)
                audioPlayer.play(item)
            }.onFailure { err ->
                showPill("Failed to import audio: ${err.message}", PillKind.Error)
            }
        }
    }

    fun turnOffBootSound() {
        viewModelScope.launch {
            soundRepository.clearActiveSound().onSuccess {
                showPill("Boot sound off", PillKind.Info)
            }.onFailure { err ->
                showPill("Failed to turn the boot sound off: ${err.message}", PillKind.Error)
            }
        }
    }

    fun applyBootSound(sound: SoundItem) {
        viewModelScope.launch {
            showPill("Preparing ${sound.title} for startup…", PillKind.Busy, 0L)
            soundRepository.setActiveSound(sound.id).onSuccess {
                showPill("Boot sound set: ${sound.title}. It plays from the next restart.", PillKind.Success)
            }.onFailure { err ->
                showPill("Failed to set boot sound: ${err.message}", PillKind.Error)
            }
        }
    }

    fun deleteSound(sound: SoundItem) {
        viewModelScope.launch {
            soundRepository.deleteSound(sound.id).onSuccess {
                if (audioPlayer.playbackState.value.currentSound?.id == sound.id) {
                    audioPlayer.stop()
                }
                showPill("Deleted: ${sound.title}", PillKind.Info)
            }.onFailure { err ->
                showPill("Failed to delete sound: ${err.message}", PillKind.Error)
            }
        }
    }

    private val _appSettings = MutableStateFlow(AppSettings())
    val appSettings: StateFlow<AppSettings> = _appSettings.asStateFlow()

    private val _settingsLoaded = MutableStateFlow(false)

    /** True once the first persisted settings are in [appSettings]; the splash is held until then. */
    val settingsLoaded: StateFlow<Boolean> = _settingsLoaded.asStateFlow()

    init {
        viewModelScope.launch {
            soundRepository.initialize()
        }
        viewModelScope.launch {
            // Publish the settings before flipping the flag so the first themed frame is already correct.
            settingsStore.flow.collect { s ->
                _appSettings.value = s
                _settingsLoaded.value = true
            }
        }
    }

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _pillMessage = MutableStateFlow<PillMessage?>(null)
    val pillMessage: StateFlow<PillMessage?> = _pillMessage.asStateFlow()

    private val _studioState = MutableStateFlow(StudioEditorState())
    val studioState: StateFlow<StudioEditorState> = _studioState.asStateFlow()

    // One-shot requests (after import) for the UI to push a LogoPreview route.
    private val _openDetailRequests = Channel<String>(Channel.BUFFERED)
    val openDetailRequests = _openDetailRequests.receiveAsFlow()

    private val _selectedSlotIndex = MutableStateFlow(0)
    val selectedSlotIndex: StateFlow<Int> = _selectedSlotIndex.asStateFlow()

    private val _compareMode = MutableStateFlow(false)
    val compareMode: StateFlow<Boolean> = _compareMode.asStateFlow()

    private val _animApply = MutableStateFlow<AnimApplyState?>(null)
    /** Inline progress for the last [applyBootAnim] started from the animation preview. */
    val animApply: StateFlow<AnimApplyState?> = _animApply.asStateFlow()

    private val _pendingBanner = MutableStateFlow<Pair<String, String>?>(null)
    val pendingBanner: StateFlow<Pair<String, String>?> = _pendingBanner.asStateFlow()

    private val pillCounter = AtomicLong(0L)
    private var pillTimerJob: Job? = null
    private var scrubJob: Job? = null
    private var conversionJob: Job? = null

    init {
        viewModelScope.launch {
            refreshInternal(fast = true)
            // Verify live partition/backup in background after fast initial hydration
            delay(600L)
            refreshInternal(fast = false, silentErrors = true)
        }
    }

    // ------------------------------------------------------------------ navigation & pills

    fun showPill(text: String, kind: PillKind = PillKind.Info, durationMs: Long = 3200L) {
        if (kind == PillKind.Error) StudioLog.e("ui", "shown to user: $text")
        val id = pillCounter.incrementAndGet()
        _pillMessage.value = PillMessage(id = id, text = text, kind = kind)
        pillTimerJob?.cancel()
        if (durationMs > 0L) {
            pillTimerJob = viewModelScope.launch {
                delay(durationMs)
                if (_pillMessage.value?.id == id) {
                    _pillMessage.value = null
                }
            }
        }
    }

    fun dismissPill() {
        pillTimerJob?.cancel()
        _pillMessage.value = null
    }

    fun dismissBanner() {
        viewModelScope.launch {
            runCatching { rootEngine.dismissBanner() }
            _pendingBanner.value = null
        }
    }

    // ------------------------------------------------------------------ gallery

    fun refresh(fast: Boolean = false) {
        viewModelScope.launch {
            refreshInternal(fast = fast)
        }
    }

    private suspend fun refreshInternal(fast: Boolean, silentErrors: Boolean = false) {
        runCatching {
            val snap = rootEngine.loadSnapshot(fast = fast)
            applySnapshot(snap)
        }.onFailure { err ->
            _uiState.update { it.copy(loading = false) }
            if (!silentErrors) {
                showPill(err.message ?: "Failed to load state", PillKind.Error, 5000L)
            }
        }
    }

    private fun applySnapshot(snap: RootSnapshot) {
        _uiState.update { state ->
            state.copy(
                loading = false,
                deviceInfo = snap.deviceInfo,
                entries = snap.entries,
                anims = snap.anims,
                activeAnimId = snap.activeAnimId,
                lastBootStatus = snap.lastBootStatus,
                animTarget = snap.animTarget,
                studioLog = snap.studioLog
            )
        }
        _pendingBanner.value = if (snap.pendingDetected.isNotBlank()) {
            snap.pendingDetected to snap.pendingReapply
        } else {
            null
        }
    }

    fun currentEntry(state: MainUiState = _uiState.value): LogoEntry? {
        return state.entries.firstOrNull { it.current }
            ?: state.entries.firstOrNull { it.id == state.deviceInfo.currentEntry }
    }

    fun linkedAnim(entryId: String, state: MainUiState = _uiState.value): BootAnimEntry? {
        return state.anims
            .filter { it.logoEntry == entryId }
            .maxByOrNull { it.created }
    }

    suspend fun loadPreviewBitmap(entry: LogoEntry): Bitmap? = rootEngine.loadEntryPreviewBitmap(entry)

    suspend fun loadAnimPreviewBitmap(anim: BootAnimEntry): Bitmap? = rootEngine.loadAnimPreviewBitmap(anim)

    suspend fun animFramesDir(anim: BootAnimEntry): java.io.File? = rootEngine.animFramesDir(anim)

    suspend fun loadSlotBitmap(slotHash: String): Bitmap? = rootEngine.loadSlotBitmap(slotHash)

    // ------------------------------------------------------------------ detail & actions

    /** Resets per-detail UI state; navigation itself lives in NavState. */
    fun resetDetailState() {
        _selectedSlotIndex.value = 0
        _compareMode.value = false
    }

    fun selectDetailSlot(index: Int) {
        _selectedSlotIndex.value = index.coerceIn(0, 3)
    }

    fun toggleCompare() {
        _compareMode.update { !it }
    }

    fun applyLogo(
        entryId: String,
        slot13: Slot13Default = _uiState.value.deviceInfo.slot13Default,
        alsoApplyBootAnim: Boolean = true
    ) {
        if (_uiState.value.busy) return
        val entry = _uiState.value.entries.firstOrNull { it.id == entryId } ?: run {
            showPill("Logo entry not found", PillKind.Error)
            return
        }
        val linked = if (alsoApplyBootAnim) linkedAnim(entry.id) else null

        viewModelScope.launch {
            val initialSteps = buildList {
                add(StepItem("build", "Build image"))
                add(StepItem("validate", "Validate layout"))
                add(StepItem("write", "Write partition"))
                add(StepItem("verify", "Read back & verify"))
                if (linked != null) add(StepItem("anim", "Boot animation"))
            }

            _uiState.update {
                it.copy(
                    busy = true,
                    applyProgress = ApplyProgress(
                        running = true,
                        progress = 0.04f,
                        steps = initialSteps
                    )
                )
            }

            try {
                val outcome = rootEngine.applyLogo(entry, slot13) { key, status, note, prog ->
                    val scaled = if (linked != null) prog * 0.85f else prog
                    updateApplyStep(key, status, note, scaled)
                }

                var animNote = ""
                var animSet = false
                if (linked != null && !outcome.dryRun) {
                    updateApplyStep("anim", StepStatus.Running, "Setting boot animation", 0.92f)
                    runCatching { rootEngine.applyBootAnim(linked) }
                        .onSuccess {
                            animSet = true
                            animNote = " Boot animation set."
                            updateApplyStep("anim", StepStatus.Done, "Next boot", 1.0f)
                        }
                        .onFailure { e ->
                            animNote = " Boot animation not set: ${e.message}"
                            updateApplyStep("anim", StepStatus.Error, e.message.orEmpty(), 1.0f)
                        }
                } else if (linked != null) {
                    updateApplyStep("anim", StepStatus.Done, "Skipped (dry run)", 1.0f)
                }

                refreshInternal(fast = false, silentErrors = true)
                val finalMessage = outcome.message + animNote
                _uiState.update { state ->
                    state.copy(
                        busy = false,
                        applyProgress = state.applyProgress?.copy(
                            running = false,
                            progress = 1.0f,
                            resultMessage = finalMessage,
                            resultSha = outcome.sha256,
                            isSuccess = true,
                            rebootRecommended = outcome.written || animSet
                        )
                    )
                }
                showPill(finalMessage, PillKind.Success, 4500L)
            } catch (t: Throwable) {
                val msg = t.message ?: "Apply failed"
                _uiState.update { state ->
                    state.copy(
                        busy = false,
                        applyProgress = state.applyProgress?.copy(
                            running = false,
                            resultMessage = msg,
                            isSuccess = false,
                            rebootRecommended = false
                        )
                    )
                }
                showPill(msg, PillKind.Error, 6000L)
            }
        }
    }

    private fun updateApplyStep(key: String, status: StepStatus, note: String, progress: Float) {
        _uiState.update { state ->
            val current = state.applyProgress ?: return@update state
            val updatedSteps = current.steps.map { step ->
                if (step.key == key) step.copy(status = status, note = note) else step
            }
            state.copy(
                applyProgress = current.copy(
                    progress = progress.coerceIn(0f, 1f),
                    steps = updatedSteps
                )
            )
        }
    }

    fun clearApplyProgress() {
        if (!_uiState.value.busy) {
            _uiState.update { it.copy(applyProgress = null) }
        }
    }

    fun deleteLogo(entryId: String) {
        val entry = _uiState.value.entries.firstOrNull { it.id == entryId } ?: return
        viewModelScope.launch {
            runCatching { rootEngine.deleteEntry(entry) }
                .onSuccess {
                    refreshInternal(fast = true, silentErrors = true)
                    showPill("Deleted ${entry.name}", PillKind.Success)
                }
                .onFailure { e -> showPill(e.message ?: "Delete failed", PillKind.Error) }
        }
    }

    // ------------------------------------------------------------------ boot animations

    fun applyBootAnim(animId: String) {
        val anim = _uiState.value.anims.firstOrNull { it.id == animId } ?: return
        if (_animApply.value?.running == true) return
        viewModelScope.launch {
            _animApply.value = AnimApplyState(animId = anim.id, running = true)
            showPill("Setting boot animation…", PillKind.Busy, 30_000L)
            runCatching { rootEngine.applyBootAnim(anim) }
                .onSuccess {
                    refreshInternal(fast = true, silentErrors = true)
                    _animApply.value = AnimApplyState(anim.id, running = false, success = true, message = "Plays on next reboot")
                    showPill("${anim.name} will play on next reboot", PillKind.Success, 4500L)
                }
                .onFailure { e ->
                    _animApply.value = AnimApplyState(anim.id, running = false, success = false, message = "Not set: ${e.message}")
                    showPill("Not set: ${e.message}", PillKind.Error, 6000L)
                }
        }
    }

    /** Clears the inline boot-animation apply state (no-op while it is running). */
    fun clearAnimApply() {
        if (_animApply.value?.running != true) _animApply.value = null
    }

    /** Extracted frame files of [anim] for looping previews (read-only; empty when unavailable). */
    suspend fun loadAnimFrames(anim: BootAnimEntry): List<File> =
        rootEngine.animFramesDir(anim)
            ?.listFiles { f -> f.isFile && f.name.startsWith("f_") }
            ?.sortedBy { it.name }
            .orEmpty()

    fun turnOffBootAnim() {
        viewModelScope.launch {
            runCatching { rootEngine.turnOffBootAnim() }
                .onSuccess {
                    refreshInternal(fast = true, silentErrors = true)
                    showPill("ROM animation restored for next boot", PillKind.Success)
                }
                .onFailure { e -> showPill(e.message ?: "Failed", PillKind.Error) }
        }
    }

    fun deleteBootAnim(animId: String) {
        val anim = _uiState.value.anims.firstOrNull { it.id == animId } ?: return
        viewModelScope.launch {
            runCatching { rootEngine.deleteBootAnim(anim) }
                .onSuccess {
                    refreshInternal(fast = true, silentErrors = true)
                    showPill("Deleted ${anim.name}", PillKind.Success)
                }
                .onFailure { e -> showPill(e.message ?: "Delete failed", PillKind.Error) }
        }
    }

    // ------------------------------------------------------------------ studio editor

    fun openStudioSource(uri: Uri, displayName: String? = null, makeBootAnim: Boolean = true) {
        val name = displayName ?: queryUriName(appContext.contentResolver, uri) ?: "media"
        viewModelScope.launch {
            showPill("Opening $name…", PillKind.Busy, 30_000L)
            runCatching { BootAnimBuilder.loadSourceInfo(appContext, uri, name) }
                .onSuccess { info ->
                    val defaultLen = if (info.isAnimated) defaultAnimSec(info.durationMs) else 6f
                    val stem = name.substringBeforeLast('.').take(40).ifBlank { "My logo" }
                    _studioState.value = StudioEditorState(
                        sourceUri = uri,
                        sourceName = name,
                        isAnimated = info.isAnimated,
                        width = info.width,
                        height = info.height,
                        durationMs = info.durationMs,
                        frameTimeMs = 0L,
                        logoName = stem,
                        makeBootAnim = makeBootAnim && info.isAnimated,
                        animDurationSec = defaultLen,
                        setAsBootAnim = info.isAnimated,
                        applyAsMiLogo = true,
                        previewFrame = info.previewFrame
                    )
                    val summary = if (info.isAnimated) {
                        "$name: ${info.width}×${info.height}, ${String.format(Locale.US, "%.1f", info.durationMs / 1000f)}s"
                    } else {
                        "Loaded ${info.width}×${info.height}"
                    }
                    showPill(summary, PillKind.Success, 2500L)
                }
                .onFailure { e ->
                    showPill("Cannot open $name: ${e.message}", PillKind.Error, 6000L)
                }
        }
    }

    fun openStudioFromImportFile(file: ImportFolderFile, makeBootAnim: Boolean = true) {
        val localFile = File(file.path)
        if (localFile.exists() && localFile.canRead()) {
            openStudioSource(Uri.fromFile(localFile), file.name, makeBootAnim)
            return
        }
        // Root-only sdcard fallback: stage into app cache first
        viewModelScope.launch {
            showPill("Reading ${file.name}…", PillKind.Busy, 30_000L)
            val staged = rootEngine.stageImportFile(file.path)
            if (staged != null && staged.length() > 0L) {
                openStudioSource(Uri.fromFile(staged), file.name, makeBootAnim)
            } else {
                showPill("Cannot read ${file.name}", PillKind.Error, 5000L)
            }
        }
    }

    fun resetStudioTransform() {
        _studioState.update {
            it.copy(
                fit = FitMode.Contain,
                scale = 100f,
                offsetX = 0f,
                offsetY = 0f,
                backgroundColor = 0xFF000000.toInt()
            )
        }
    }

    fun closeStudio() {
        if (!_uiState.value.busy) {
            scrubJob?.cancel()
            _studioState.value = StudioEditorState()
        }
    }

    fun seekStudioFrame(timeMs: Long) {
        val current = _studioState.value
        val uri = current.sourceUri ?: return
        val clamped = timeMs.coerceIn(0L, max(0L, current.durationMs))

        _studioState.update { it.copy(frameTimeMs = clamped) }

        scrubJob?.cancel()
        scrubJob = viewModelScope.launch {
            val frame = runCatching {
                BootAnimBuilder.extractFrameAt(
                    context = appContext,
                    uri = uri,
                    timeMs = clamped
                )
            }.getOrNull()
            if (frame != null) {
                _studioState.update { it.copy(previewFrame = frame) }
            }
        }
    }

    fun stepStudioFrame(deltaMs: Long) {
        seekStudioFrame(_studioState.value.frameTimeMs + deltaMs)
    }

    fun setStudioFit(fit: FitMode) {
        _studioState.update { it.copy(fit = fit) }
    }

    fun setStudioScale(scale: Float) {
        _studioState.update { it.copy(scale = scale.coerceIn(25f, 400f)) }
    }

    fun setStudioOffset(offsetX: Float, offsetY: Float) {
        _studioState.update {
            it.copy(
                offsetX = offsetX.coerceIn(-100f, 100f),
                offsetY = offsetY.coerceIn(-100f, 100f)
            )
        }
    }

    fun setStudioBackgroundColor(color: Int) {
        _studioState.update { it.copy(backgroundColor = color) }
    }

    fun setStudioShowGuides(show: Boolean) {
        _studioState.update { it.copy(showGuides = show) }
    }

    fun setStudioShowFooter(show: Boolean) {
        _studioState.update { it.copy(showFooter = show) }
    }

    fun setStudioLogoName(name: String) {
        _studioState.update { it.copy(logoName = name.take(40)) }
    }

    fun setStudioMakeBootAnim(make: Boolean) {
        _studioState.update { it.copy(makeBootAnim = make) }
    }

    fun setStudioAnimDuration(seconds: Float) {
        _studioState.update {
            it.copy(animDurationSec = clampAnimDuration(seconds, it.durationMs, it.animStartMs))
        }
    }

    fun setStudioAnimStart(ms: Long) {
        _studioState.update {
            val start = ms.coerceIn(0L, max(0L, it.durationMs))
            it.copy(
                animStartMs = start,
                animDurationSec = clampAnimDuration(it.animDurationSec, it.durationMs, start)
            )
        }
    }

    fun setStudioAnimFps(fps: Int) {
        _studioState.update { it.copy(animFps = if (fps == 24) 24 else 30) }
    }

    fun setStudioAnimEndMode(mode: AnimEndMode) {
        _studioState.update { it.copy(animEndMode = mode) }
    }

    fun setStudioSetAsBootAnim(set: Boolean) {
        _studioState.update { it.copy(setAsBootAnim = set) }
    }

    fun setStudioApplyAsMiLogo(apply: Boolean) {
        _studioState.update { it.copy(applyAsMiLogo = apply) }
    }

    fun renderStudioPreview(width: Int = 540, height: Int = 1200): Bitmap? {
        val s = _studioState.value
        val frame = s.previewFrame ?: return null
        return BootAnimBuilder.renderComposite(
            source = frame,
            width = width,
            height = height,
            fit = s.fit,
            scalePct = s.scale,
            offXPct = s.offsetX,
            offYPct = s.offsetY,
            bgColor = s.backgroundColor,
            showFooter = s.showFooter,
            showGuides = s.showGuides
        )
    }

    fun saveAndConvertStudio() {
        if (_uiState.value.busy) return
        val editor = _studioState.value
        val sourceUri = editor.sourceUri
        val baseFrame = editor.previewFrame
        if (sourceUri == null && baseFrame == null) {
            showPill("Choose an image or video first", PillKind.Error)
            return
        }

        val withAnim = editor.isAnimated && editor.makeBootAnim && sourceUri != null
        val applyLogo = editor.applyAsMiLogo
        val setAnim = withAnim && editor.setAsBootAnim
        val logoName = editor.logoName.trim().ifEmpty { "My logo" }

        conversionJob?.cancel()
        conversionJob = viewModelScope.launch {
            val steps = buildList {
                add(StepItem("logo", "Mi logo"))
                if (withAnim) {
                    add(StepItem("frames", "Animation frames"))
                    add(StepItem("pack", "Verify & pack"))
                }
                if (applyLogo) add(StepItem("applyLogo", "Write Mi logo"))
                if (setAnim) add(StepItem("applyAnim", "Set boot animation"))
            }

            _uiState.update {
                it.copy(
                    busy = true,
                    conversionProgress = ConversionProgress(
                        running = true,
                        progress = 0.02f,
                        statusText = "Rendering Mi logo…",
                        steps = steps
                    )
                )
            }

            var createdLogoId: String? = null
            var builtAnim: BootAnimEntry? = null
            var tempAnimZip: File? = null
            val notes = ArrayList<String>()
            var wroteLogo = false
            var activatedAnim = false

            try {
                // Step 1: Render and store Mi logo
                updateConversionStep("logo", StepStatus.Running, "Compositing 1080×2400", 0.04f, "Rendering Mi logo…")
                val frame = if (editor.isAnimated && sourceUri != null) {
                    BootAnimBuilder.extractFrameAt(
                        context = appContext,
                        uri = sourceUri,
                        timeMs = editor.frameTimeMs
                    )
                } else {
                    baseFrame ?: error("No frame available")
                }

                val fullComposite = withContext(Dispatchers.Default) {
                    BootAnimBuilder.renderComposite(
                        source = frame,
                        width = LogoFormat.BMP_WIDTH,
                        height = LogoFormat.BMP_HEIGHT,
                        fit = editor.fit,
                        scalePct = editor.scale,
                        offXPct = editor.offsetX,
                        offYPct = editor.offsetY,
                        bgColor = editor.backgroundColor,
                        showFooter = editor.showFooter,
                        showGuides = false
                    )
                }

                val createRes = try {
                    rootEngine.saveCustomLogo(
                        composited1080x2400 = fullComposite,
                        name = logoName,
                        source = if (editor.isAnimated) "video" else "image",
                        sourceFile = editor.sourceName,
                        frameTime = if (editor.isAnimated) {
                            String.format(Locale.US, "%.3f", editor.frameTimeMs / 1000f)
                        } else ""
                    )
                } finally {
                    if (!fullComposite.isRecycled) fullComposite.recycle()
                }
                createdLogoId = createRes.id
                val logoEndProgress = if (withAnim) 0.12f else 0.70f
                updateConversionStep(
                    "logo",
                    StepStatus.Done,
                    if (createRes.duplicate) "Already in library" else "Saved",
                    logoEndProgress,
                    "Mi logo saved"
                )

                // Step 2: Build bootanimation.zip if requested
                if (withAnim && sourceUri != null) {
                    updateConversionStep("frames", StepStatus.Running, "Extracting frames", logoEndProgress, "Building boot animation…")
                    val outZip = File(appContext.cacheDir, "anim_build_${System.nanoTime()}.zip")
                    tempAnimZip = outZip

                    val buildResult = BootAnimBuilder.buildBootAnimationZip(
                        context = appContext,
                        sourceUri = sourceUri,
                        startMs = editor.animStartMs,
                        durationSec = editor.animDurationSec,
                        fps = editor.animFps,
                        endMode = editor.animEndMode,
                        fit = editor.fit,
                        scalePct = editor.scale,
                        offXPct = editor.offsetX,
                        offYPct = editor.offsetY,
                        bgColor = editor.backgroundColor,
                        showFooter = editor.showFooter,
                        outZipFile = outZip
                    ) { fraction, previewBmp ->
                        val overall = logoEndProgress + fraction * (0.82f - logoEndProgress)
                        val doneFrames = (fraction * max(1, (editor.animDurationSec * editor.animFps).toInt())).toInt()
                        val totalFrames = max(1, (editor.animDurationSec * editor.animFps).toInt())
                        _uiState.update { state ->
                            val cur = state.conversionProgress ?: return@update state
                            val updatedSteps = cur.steps.map { step ->
                                if (step.key == "frames") {
                                    step.copy(status = StepStatus.Running, note = "$doneFrames / $totalFrames")
                                } else step
                            }
                            state.copy(
                                conversionProgress = cur.copy(
                                    progress = overall,
                                    statusText = "Frame $doneFrames of $totalFrames",
                                    previewBitmap = previewBmp ?: cur.previewBitmap,
                                    steps = updatedSteps
                                )
                            )
                        }
                    }

                    updateConversionStep(
                        "frames",
                        StepStatus.Done,
                        "${buildResult.frameCount} frames · ${buildResult.fps} fps",
                        0.84f,
                        "Packing animation…"
                    )
                    updateConversionStep("pack", StepStatus.Running, "Registering stored zip", 0.86f, "Packing bootanimation.zip…")
                    builtAnim = rootEngine.registerBuiltBootAnimation(
                        build = buildResult,
                        name = logoName,
                        sourceFile = editor.sourceName,
                        startSec = editor.animStartMs / 1000f,
                        logoEntryId = createdLogoId
                    )
                    updateConversionStep(
                        "pack",
                        StepStatus.Done,
                        formatSize(buildResult.sizeBytes),
                        0.90f,
                        "Animation packed"
                    )
                }

                // Refresh snapshot so created entry is available
                refreshInternal(fast = true, silentErrors = true)

                // Step 3: Apply Mi logo if requested
                if (applyLogo) {
                    updateConversionStep("applyLogo", StepStatus.Running, "Validate, write & verify", 0.92f, "Applying Mi logo…")
                    val createdEntry = _uiState.value.entries.firstOrNull { it.id == createdLogoId }
                    if (createdEntry != null) {
                        runCatching {
                            rootEngine.applyLogo(
                                entry = createdEntry,
                                slot13 = _uiState.value.deviceInfo.slot13Default
                            ) { _, _, _, _ -> }
                        }.onSuccess { outcome ->
                            wroteLogo = outcome.written
                            val note = when {
                                outcome.already -> "Already active"
                                outcome.demoMode -> "Demo mode"
                                outcome.dryRun -> "Dry run"
                                else -> "Verified"
                            }
                            updateConversionStep("applyLogo", StepStatus.Done, note, 0.96f, note)
                        }.onFailure { err ->
                            notes.add("Mi logo not written: ${err.message}")
                            updateConversionStep("applyLogo", StepStatus.Error, err.message.orEmpty(), 0.96f)
                        }
                    }
                }

                // Step 4: Set boot animation if requested
                if (setAnim && builtAnim != null) {
                    updateConversionStep("applyAnim", StepStatus.Running, "Activating boot animation", 0.98f, "Setting boot animation…")
                    runCatching { rootEngine.applyBootAnim(builtAnim) }
                        .onSuccess {
                            activatedAnim = true
                            updateConversionStep("applyAnim", StepStatus.Done, "Next boot", 1.0f, "Done")
                        }
                        .onFailure { err ->
                            notes.add("Boot animation not set: ${err.message}")
                            updateConversionStep("applyAnim", StepStatus.Error, err.message.orEmpty(), 1.0f)
                        }
                }

                refreshInternal(fast = false, silentErrors = true)

                val summary = buildString {
                    append("Saved the Mi logo")
                    if (wroteLogo) append(" (written & verified)")
                    if (builtAnim != null) {
                        append(" and a ${formatSize(builtAnim.size)} boot animation")
                        if (activatedAnim) append(" (set for next boot)")
                    }
                    append(".")
                    if (notes.isNotEmpty()) {
                        append(' ').append(notes.joinToString(" "))
                    }
                }

                _uiState.update { state ->
                    state.copy(
                        busy = false,
                        conversionProgress = state.conversionProgress?.copy(
                            running = false,
                            progress = 1.0f,
                            statusText = "Done",
                            resultMessage = summary,
                            isSuccess = notes.isEmpty(),
                            createdLogoId = createdLogoId,
                            rebootRecommended = wroteLogo || activatedAnim
                        )
                    )
                }
                showPill(summary, if (notes.isEmpty()) PillKind.Success else PillKind.Error, 5000L)
            } catch (_: CancellationException) {
                val msg = if (createdLogoId != null) {
                    "Cancelled. Mi logo was saved; animation was cancelled."
                } else {
                    "Cancelled."
                }
                // This coroutine is cancelled: without NonCancellable the saved logo would not show.
                withContext(NonCancellable) { refreshInternal(fast = true, silentErrors = true) }
                _uiState.update { state ->
                    state.copy(
                        busy = false,
                        conversionProgress = state.conversionProgress?.copy(
                            running = false,
                            statusText = "Cancelled",
                            resultMessage = msg,
                            isSuccess = false,
                            createdLogoId = createdLogoId
                        )
                    )
                }
                showPill(msg, PillKind.Info, 3500L)
            } catch (t: Throwable) {
                val msg = "Failed: ${t.message}"
                _uiState.update { state ->
                    state.copy(
                        busy = false,
                        conversionProgress = state.conversionProgress?.copy(
                            running = false,
                            statusText = "Failed",
                            resultMessage = msg,
                            isSuccess = false,
                            createdLogoId = createdLogoId
                        )
                    )
                }
                showPill(msg, PillKind.Error, 6000L)
            } finally {
                tempAnimZip?.delete()
            }
        }
    }

    private fun updateConversionStep(
        key: String,
        status: StepStatus,
        note: String,
        progress: Float,
        statusText: String = note
    ) {
        _uiState.update { state ->
            val current = state.conversionProgress ?: return@update state
            val steps = current.steps.map { step ->
                if (step.key == key) step.copy(status = status, note = note) else step
            }
            state.copy(
                conversionProgress = current.copy(
                    progress = progress.coerceIn(0f, 1f),
                    statusText = statusText,
                    steps = steps
                )
            )
        }
    }

    fun cancelConversion() {
        conversionJob?.cancel()
    }

    fun clearConversionProgress() {
        if (!_uiState.value.busy) {
            _uiState.update { it.copy(conversionProgress = null) }
        }
    }

    // ------------------------------------------------------------------ photo editor

    /**
     * Saves an edited picture as a new library logo through the same library-save call Studio uses,
     * and nothing else: no apply, no boot animation, no Studio state. The source entry is not
     * touched. [render] runs off the main thread and hands over a bitmap that is recycled here.
     * The result is true once the logo is in the library.
     */
    fun saveEditedLogo(name: String, sourceFile: String, render: () -> Bitmap): Deferred<Boolean> =
        viewModelScope.async {
            showPill("Saving a new logo…", PillKind.Busy, 60_000L)
            var picture: Bitmap? = null
            try {
                val rendered = withContext(Dispatchers.Default) { render() }
                picture = rendered
                val result = rootEngine.saveCustomLogo(
                    composited1080x2400 = rendered,
                    name = name,
                    source = "image",
                    sourceFile = sourceFile,
                    frameTime = ""
                )
                refreshInternal(fast = true, silentErrors = true)
                showPill(
                    if (result.duplicate) "Already in your library" else "Saved as a new logo. Not applied.",
                    PillKind.Success,
                    4000L
                )
                true
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                showPill("Not saved: ${t.message}", PillKind.Error, 6000L)
                false
            } finally {
                picture?.recycle()
            }
        }

    // ------------------------------------------------------------------ import

    fun scanImportFolder() {
        viewModelScope.launch {
            runCatching { rootEngine.scanImportFolder() }
                .onSuccess { files ->
                    _uiState.update { it.copy(importFiles = files) }
                }
                .onFailure { e ->
                    showPill(e.message ?: "Scan failed", PillKind.Error)
                }
        }
    }

    fun importUri(uri: Uri, displayName: String? = null) {
        val name = displayName ?: queryUriName(appContext.contentResolver, uri) ?: "file"
        val lower = name.lowercase(Locale.US)
        if (!lower.endsWith(".zip") && !lower.endsWith(".img") && !lower.endsWith(".bin")) {
            openStudioSource(uri, name)
            return
        }
        if (_uiState.value.busy) return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            showPill("Importing $name…", PillKind.Busy, 60_000L)
            runCatching { rootEngine.importSplashFromUri(uri, name) }
                .onSuccess { res ->
                    refreshInternal(fast = true, silentErrors = true)
                    showPill(
                        if (res.duplicate) "Valid. Already in your library." else "Valid. Added to your library.",
                        PillKind.Success,
                        4000L
                    )
                    _openDetailRequests.trySend(res.id)
                }
                .onFailure { e ->
                    showPill("Rejected: ${e.message}", PillKind.Error, 6000L)
                }
            _uiState.update { it.copy(busy = false) }
        }
    }

    // ------------------------------------------------------------------ device

    fun verifyPartitionAndBackup() {
        viewModelScope.launch {
            showPill("Verifying partition & backup hashes…", PillKind.Busy, 30_000L)
            refreshInternal(fast = false)
            val info = _uiState.value.deviceInfo
            when {
                info.demoMode -> showPill("Demo mode: no hardware partition to verify", PillKind.Info)
                info.backupOk -> showPill("Partition and backup verified", PillKind.Success)
                else -> showPill("Backup check failed or missing", PillKind.Error, 5000L)
            }
        }
    }

    fun setDeviceSelected(device: String) {
        viewModelScope.launch {
            runCatching { rootEngine.updateSetting("device_selected", device) }
                .onSuccess { refreshInternal(fast = true, silentErrors = true) }
                .onFailure { e -> showPill(e.message ?: "Failed to update setting", PillKind.Error) }
        }
    }

    fun setSlot13Default(slot13: Slot13Default) {
        viewModelScope.launch {
            runCatching { rootEngine.updateSetting("slot13_default", slot13.value) }
                .onSuccess { refreshInternal(fast = true, silentErrors = true) }
                .onFailure { e -> showPill(e.message ?: "Failed to update setting", PillKind.Error) }
        }
    }

    fun setDryRun(enabled: Boolean) {
        viewModelScope.launch {
            runCatching { rootEngine.updateSetting("dry_run", if (enabled) "1" else "0") }
                .onSuccess { refreshInternal(fast = true, silentErrors = true) }
                .onFailure { e -> showPill(e.message ?: "Failed to update setting", PillKind.Error) }
        }
    }

    fun setPurgeOnUninstall(enabled: Boolean) {
        viewModelScope.launch {
            runCatching { rootEngine.updateSetting("purge_on_uninstall", if (enabled) "1" else "0") }
                .onSuccess { refreshInternal(fast = true, silentErrors = true) }
                .onFailure { e -> showPill(e.message ?: "Failed to update setting", PillKind.Error) }
        }
    }

    fun restoreOriginalLogo() {
        if (_uiState.value.busy) return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            showPill("Restoring original logo…", PillKind.Busy, 60_000L)
            runCatching { rootEngine.restoreOriginalLogo() }
                .onSuccess { res ->
                    refreshInternal(fast = false, silentErrors = true)
                    showPill(res.message, PillKind.Success, 6000L)
                }
                .onFailure { e ->
                    showPill("Restore failed: ${e.message}", PillKind.Error, 7000L)
                }
            _uiState.update { it.copy(busy = false) }
        }
    }

    fun loadStudioLog() {
        viewModelScope.launch {
            runCatching { rootEngine.readStudioLog() }
                .onSuccess { log ->
                    _uiState.update { it.copy(studioLog = log) }
                }
                .onFailure { e -> showPill(e.message ?: "Failed to read log", PillKind.Error) }
        }
    }

    // ------------------------------------------------------------------ debug & logs

    /** Live tail of the studio log (app, root commands and boot script lines). */
    val logLines: StateFlow<List<String>> = StudioLog.lines

    private val _diagnostics = MutableStateFlow("")
    val diagnostics: StateFlow<String> = _diagnostics.asStateFlow()

    /** What the Debug screen is doing right now, or null. */
    private val _debugBusy = MutableStateFlow<String?>(null)
    val debugBusy: StateFlow<String?> = _debugBusy.asStateFlow()

    private val _verboseLogging = MutableStateFlow(StudioLog.verbose)
    val verboseLogging: StateFlow<Boolean> = _verboseLogging.asStateFlow()

    fun runDiagnostics() {
        if (_debugBusy.value != null) return
        viewModelScope.launch {
            _debugBusy.value = "Running diagnostics…"
            runCatching { rootEngine.runDiagnostics() }
                .onSuccess { report ->
                    _diagnostics.value = report
                    val problems = report.lines().count { it.startsWith("!! ") }
                    showPill(if (problems == 0) "Diagnostics: no problems found" else "Diagnostics: $problems problem(s) found", if (problems == 0) PillKind.Success else PillKind.Info)
                }
                .onFailure { e -> showPill("Diagnostics failed: ${e.message}", PillKind.Error) }
            _debugBusy.value = null
        }
    }

    fun exportDebugBundle() {
        if (_debugBusy.value != null) return
        viewModelScope.launch {
            _debugBusy.value = "Packing debug bundle…"
            runCatching { rootEngine.exportDebugBundle() }
                .onSuccess { path ->
                    showPill("Saved: $path", PillKind.Success, 7000L)
                }
                .onFailure { e -> showPill("Export failed: ${e.message}", PillKind.Error) }
            _debugBusy.value = null
        }
    }

    fun clearStudioLog() {
        viewModelScope.launch {
            runCatching { rootEngine.clearStudioLog() }
                .onSuccess { showPill("Log cleared (old one kept as studio.log.1)", PillKind.Info) }
                .onFailure { e -> showPill("Could not clear the log: ${e.message}", PillKind.Error) }
        }
    }

    fun setVerboseLogging(on: Boolean) {
        StudioLog.verbose = on
        _verboseLogging.value = on
        debugPrefs.edit().putBoolean("verbose", on).apply()
        StudioLog.i("debug", "root command logging ${if (on) "on" else "off"}")
    }

    fun rebootDevice() {
        viewModelScope.launch {
            val ok = rootEngine.rebootDevice()
            if (!ok) {
                showPill("Root access required to reboot device", PillKind.Error)
            }
        }
    }

    // ------------------------------------------------------------------ theme settings

    fun setThemeMode(mode: ThemeMode) {
        _appSettings.update { it.copy(themeMode = mode) }
        viewModelScope.launch { settingsStore.update { it.copy(themeMode = mode) } }
    }

    fun setBlurEffects(on: Boolean) {
        _appSettings.update { it.copy(blurEffects = on) }
        viewModelScope.launch { settingsStore.update { it.copy(blurEffects = on) } }
    }

    // ------------------------------------------------------------------ helpers

    private fun queryUriName(resolver: ContentResolver, uri: Uri): String? {
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun formatSize(bytes: Long): String = when {
        bytes > 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
        bytes > 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayer.release()
    }
}

/** State of a boot-animation apply started from the preview page. */
data class AnimApplyState(
    val animId: String,
    val running: Boolean,
    val success: Boolean = false,
    val message: String = ""
)
