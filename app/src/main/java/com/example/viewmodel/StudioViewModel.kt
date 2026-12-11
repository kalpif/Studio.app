package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SynthAudioEngine
import com.example.audio.VoiceEngine
import com.example.data.SeriesEntity
import com.example.data.StockMediaClient
import com.example.data.StudioRepository
import com.example.engine.MotionCanvasRenderer
import com.example.engine.StudioAssetCache
import com.example.export.Mp4ExportProgress
import com.example.export.Mp4VideoExporter
import com.example.export.ProjectExporter
import com.example.model.*
import com.example.parser.LooseJsonParser
import com.example.parser.PromptBuilder
import com.example.parser.SrtParser
import com.example.parser.TextSplitting
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx = application.applicationContext
    val repo = StudioRepository(ctx)
    val stockClient = StockMediaClient()
    val assets = StudioAssetCache(ctx)
    val renderer = MotionCanvasRenderer(assets)
    val synthAudio = SynthAudioEngine(ctx)
    val voiceEngine = VoiceEngine(ctx)
    val mp4Exporter = Mp4VideoExporter(ctx, assets)
    val projectExporter = ProjectExporter(ctx, assets)

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private var playJob: Job? = null
    private var recordTimerJob: Job? = null
    private var exportJob: Job? = null

    private val _project = MutableStateFlow(MotionProject())
    val project: StateFlow<MotionProject> = _project.asStateFlow()

    val studioDark: StateFlow<Boolean> = repo.prefs.isDarkUi
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val simpleMode: StateFlow<Boolean> = repo.prefs.isProMode.map { !it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val brandKit: StateFlow<BrandKitConfig> = repo.prefs.brandKit
        .stateIn(viewModelScope, SharingStarted.Eagerly, BrandKitConfig())

    val savedSlots = repo.savedSlots.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val customLooks = repo.customLooks.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val customTemplates = repo.customTemplates.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val seriesList = repo.seriesList.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _currentTimeSec = MutableStateFlow(0f)
    val currentTimeSec: StateFlow<Float> = _currentTimeSec.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _editMode = MutableStateFlow(false)
    val editMode: StateFlow<Boolean> = _editMode.asStateFlow()

    private val _selectedSceneIndex = MutableStateFlow(0)
    val selectedSceneIndex: StateFlow<Int> = _selectedSceneIndex.asStateFlow()

    private val _selectedUids = MutableStateFlow<Set<String>>(emptySet())
    val selectedUids: StateFlow<Set<String>> = _selectedUids.asStateFlow()

    private val _renderVersion = MutableStateFlow(0)
    val renderVersion: StateFlow<Int> = _renderVersion.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _promptConfig = MutableStateFlow(ScriptPromptConfig())
    val promptConfig: StateFlow<ScriptPromptConfig> = _promptConfig.asStateFlow()

    private val _generatedPrompt = MutableStateFlow("")
    val generatedPrompt: StateFlow<String> = _generatedPrompt.asStateFlow()

    private val _activeMusicStyle = MutableStateFlow("none")
    val activeMusicStyle: StateFlow<String> = _activeMusicStyle.asStateFlow()

    private val _voiceLockInfo = MutableStateFlow<String?>(null)
    val voiceLockInfo: StateFlow<String?> = _voiceLockInfo.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    private val _stockResults = MutableStateFlow<List<StockMediaCandidate>>(emptyList())
    val stockResults: StateFlow<List<StockMediaCandidate>> = _stockResults.asStateFlow()

    private val _stockLoading = MutableStateFlow(false)
    val stockLoading: StateFlow<Boolean> = _stockLoading.asStateFlow()

    private val _exportProgress = MutableStateFlow<Mp4ExportProgress?>(null)
    val exportProgress: StateFlow<Mp4ExportProgress?> = _exportProgress.asStateFlow()

    private val _lastExportedFile = MutableStateFlow<File?>(null)
    val lastExportedFile: StateFlow<File?> = _lastExportedFile.asStateFlow()

    private val _exportHistory = MutableStateFlow<List<File>>(emptyList())
    val exportHistory: StateFlow<List<File>> = _exportHistory.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            val loaded = repo.loadCurrentProject()
            if (loaded != null) {
                _project.value = loaded
            } else {
                // Seed a friendly starter sample from built-in templates
                val tpl = StudioPresets.BUILTIN_TEMPLATES.first()
                _project.value = MotionProject(
                    title = tpl.name,
                    theme = tpl.theme,
                    ratio = tpl.ratio,
                    cta = tpl.cta,
                    trans = tpl.trans,
                    scenes = tpl.scenes
                )
            }
            rebuildPrompt()
            refreshExportHistory()
        }
    }

    fun toast(msg: String) {
        _messages.tryEmit(msg)
    }

    fun notifyRenderDirty() {
        _renderVersion.value += 1
    }

    private fun pushUndo() {
        val snap = LooseJsonParser.toJsonString(_project.value, 0)
        if (undoStack.lastOrNull() != snap) {
            undoStack.addLast(snap)
            if (undoStack.size > 30) undoStack.removeFirst()
            redoStack.clear()
            _canUndo.value = undoStack.isNotEmpty()
            _canRedo.value = false
        }
    }

    private fun updateProject(recordUndo: Boolean = true, transform: (MotionProject) -> MotionProject) {
        if (recordUndo) pushUndo()
        val next = transform(_project.value)
        _project.value = next
        if (_selectedSceneIndex.value >= next.scenes.size) {
            _selectedSceneIndex.value = max(0, next.scenes.lastIndex)
        }
        notifyRenderDirty()
        viewModelScope.launch { repo.saveCurrentProject(next) }
    }

    fun undo() {
        val snap = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(LooseJsonParser.toJsonString(_project.value, 0))
        _project.value = LooseJsonParser.parseLooseProject(snap)
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        notifyRenderDirty()
        viewModelScope.launch { repo.saveCurrentProject(_project.value) }
        toast("পূর্বের অবস্থায় ফিরে গেছে ↩")
    }

    fun redo() {
        val snap = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(LooseJsonParser.toJsonString(_project.value, 0))
        _project.value = LooseJsonParser.parseLooseProject(snap)
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        notifyRenderDirty()
        viewModelScope.launch { repo.saveCurrentProject(_project.value) }
        toast("পুনরায় প্রয়োগ হয়েছে ↪")
    }

    // --- Studio Preferences ---
    fun toggleStudioDark() = viewModelScope.launch { repo.prefs.setDarkUi(!studioDark.value) }
    fun setSimpleMode(simple: Boolean) = viewModelScope.launch { repo.prefs.setProMode(!simple) }

    fun saveBrandKit(kit: BrandKitConfig) = viewModelScope.launch {
        repo.prefs.saveBrandKit(kit)
        toast("ব্র্যান্ড কিট সংরক্ষিত ✅")
    }

    fun applyBrandKitToProject(kit: BrandKitConfig = brandKit.value) {
        updateProject { p ->
            p.copy(
                brand = kit.name.ifBlank { p.brand },
                font = kit.font.ifBlank { p.font },
                logoUri = kit.logoUri ?: p.logoUri,
                colors = p.colors.copy(
                    bg = kit.bgColor,
                    bg2 = kit.bg2Color,
                    ink = kit.inkColor,
                    accent = kit.accentColor,
                    accent2 = kit.accent2Color
                )
            )
        }
        toast("ব্র্যান্ড কিট প্রজেক্টে যুক্ত হয়েছে 🎨")
    }

    // --- Script & Prompt Builder ---
    fun updatePromptConfig(transform: (ScriptPromptConfig) -> ScriptPromptConfig) {
        _promptConfig.value = transform(_promptConfig.value)
        rebuildPrompt()
    }

    fun rebuildPrompt() {
        val cfg = _promptConfig.value
        val cur = _project.value
        val effectiveCfg = if (cfg.sourceMode == "template" && cfg.sourceText.isBlank()) {
            val tplText = StudioPresets.BUILTIN_TEMPLATES.firstOrNull()?.scenes?.joinToString("\n") { it.text }.orEmpty()
            cfg.copy(sourceText = tplText)
        } else cfg
        _generatedPrompt.value = PromptBuilder.buildPrompt(effectiveCfg, cur)
    }

    fun createImprovePrompt(): String {
        return PromptBuilder.buildImprovePrompt(_project.value)
    }

    // --- Import / Backup ---
    fun importTextOrJsonOrSrt(raw: String, autoConvertPro: Boolean = false): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            toast("আগে কোড বা লেখা পেস্ট করুন")
            return false
        }
        return runCatching {
            val isSrt = trimmed.contains("-->") && Regex("""\d+:\d+:\d+[,.]\d+""").containsMatchIn(trimmed)
            var parsed = when {
                isSrt -> {
                    val scenes = SrtParser.parseSrtToScenes(trimmed)
                    _project.value.copy(scenes = scenes, sub = true)
                }
                trimmed.startsWith("{") || trimmed.startsWith("[") || trimmed.contains("\"scenes\"") || trimmed.contains("```") -> {
                    val p = LooseJsonParser.parseLooseProject(trimmed)
                    if (p.isPro) TextSplitting.enrichSpec4Project(p) else p
                }
                else -> {
                    val scenes = TextSplitting.splitTextIntoScenes(trimmed, _promptConfig.value.sceneCount.coerceIn(4, 30))
                    _project.value.copy(
                        spec = 0,
                        scenes = scenes
                    )
                }
            }
            if (autoConvertPro && !parsed.isPro) {
                parsed = TextSplitting.enrichSpec4Project(TextSplitting.convertToSpec4(parsed))
            }
            updateProject { parsed }
            _currentTimeSec.value = 0f
            _selectedSceneIndex.value = 0
            _selectedUids.value = emptySet()
            toast("✅ ${parsed.scenes.size}টি সিন সফলভাবে লোড হয়েছে!")
            true
        }.getOrElse { e ->
            toast("⚠️ ইমপোর্ট ব্যর্থ: ${e.message ?: "সঠিক JSON/SRT দিন"}")
            false
        }
    }

    fun appendJsonChunk(raw: String): Boolean {
        return runCatching {
            val incoming = LooseJsonParser.parseLooseProject(raw)
            updateProject { cur ->
                val merged = cur.scenes + incoming.scenes
                cur.copy(scenes = merged)
            }
            toast("➕ ${incoming.scenes.size}টি নতুন সিন যোগ হয়েছে!")
            true
        }.getOrElse {
            toast("⚠️ অ্যাপেন্ড করতে বৈধ JSON দিন")
            false
        }
    }

    suspend fun exportFullBackupJson(): String = repo.createFullBackupJson(_project.value)

    fun restoreFullBackupJson(raw: String) {
        viewModelScope.launch {
            runCatching {
                val restored = repo.restoreFullBackupJson(raw)
                if (restored != null) {
                    pushUndo()
                    _project.value = restored
                    _currentTimeSec.value = 0f
                    _selectedSceneIndex.value = 0
                    notifyRenderDirty()
                    toast("✅ সম্পূর্ণ ব্যাকআপ রিস্টোর হয়েছে!")
                } else {
                    toast("ব্যাকআপের প্রজেক্ট পাওয়া যায়নি")
                }
            }.onFailure {
                toast("⚠️ ব্যাকআপ ফাইল সঠিক নয়")
            }
        }
    }

    // --- Playback & Preview ---
    fun setEditMode(enabled: Boolean) {
        if (enabled && !_project.value.isPro) {
            updateProject { TextSplitting.convertToSpec4(it) }
        }
        _editMode.value = enabled
        if (enabled) {
            pause()
            jumpToScene(_selectedSceneIndex.value)
        } else {
            _selectedUids.value = emptySet()
        }
        notifyRenderDirty()
    }

    fun togglePlay() {
        if (_isPlaying.value) pause() else play()
    }

    fun play() {
        if (_editMode.value) _editMode.value = false
        if (_isPlaying.value) return
        val total = _project.value.totalDurationSec
        if (_currentTimeSec.value >= total - 0.05f) {
            _currentTimeSec.value = 0f
        }
        _isPlaying.value = true

        val proj = _project.value
        val musicPath = resolveActiveMusicPath(proj)
        synthAudio.startPlayback(proj.voiceAudioUri, musicPath, _currentTimeSec.value, proj.mix)

        playJob?.cancel()
        playJob = viewModelScope.launch {
            var lastNs = System.nanoTime()
            while (_isPlaying.value) {
                delay(33L) // ~30fps UI preview
                val now = System.nanoTime()
                val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.005f, 0.1f)
                lastNs = now
                val cur = _project.value
                val nextT = _currentTimeSec.value + dt
                val maxDur = cur.totalDurationSec
                if (nextT >= maxDur) {
                    _currentTimeSec.value = 0f
                    _isPlaying.value = false
                    synthAudio.stopPlayback()
                    _selectedSceneIndex.value = 0
                } else {
                    _currentTimeSec.value = nextT
                    val slice = renderer.sceneAt(cur, nextT)
                    if (_selectedSceneIndex.value != slice.index) {
                        _selectedSceneIndex.value = slice.index
                    }
                    synthAudio.updateMix(cur.mix, !cur.voiceAudioUri.isNullOrBlank(), nextT, maxDur)
                }
            }
        }
    }

    fun pause() {
        _isPlaying.value = false
        playJob?.cancel()
        synthAudio.pausePlayback()
    }

    fun stopPlayback() {
        _isPlaying.value = false
        playJob?.cancel()
        synthAudio.stopPlayback()
        _currentTimeSec.value = 0f
        _selectedSceneIndex.value = 0
    }

    fun seekTo(sec: Float) {
        val clamped = sec.coerceIn(0f, _project.value.totalDurationSec)
        _currentTimeSec.value = clamped
        val slice = renderer.sceneAt(_project.value, clamped)
        _selectedSceneIndex.value = slice.index
        synthAudio.seekTo(clamped)
        notifyRenderDirty()
    }

    fun jumpToScene(index: Int) {
        val idx = index.coerceIn(0, max(0, _project.value.scenes.lastIndex))
        _selectedSceneIndex.value = idx
        _selectedUids.value = emptySet()
        val start = renderer.sceneStartTime(_project.value, idx)
        // Position slightly inside scene so elements are visible when paused/editing
        val offset = if (_editMode.value) 0.5f else 0.35f
        val scDur = _project.value.scenes.getOrNull(idx)?.dur ?: 2f
        _currentTimeSec.value = start + min(offset, scDur * 0.5f)
        synthAudio.seekTo(_currentTimeSec.value)
        notifyRenderDirty()
    }

    // --- Interactive Spec-4 Element Manipulation ---
    fun tapStageCanvas(canvasX: Float, canvasY: Float, canvasW: Int, canvasH: Int, multiSelect: Boolean = false) {
        if (!_editMode.value) return
        val hit = renderer.hitTestElement(_project.value, _selectedSceneIndex.value, canvasX, canvasY, canvasW, canvasH)
        if (hit == null) {
            if (!multiSelect) _selectedUids.value = emptySet()
        } else {
            _selectedUids.value = if (multiSelect) {
                val cur = _selectedUids.value
                if (hit.uid in cur) cur - hit.uid else cur + hit.uid
            } else {
                setOf(hit.uid)
            }
        }
        notifyRenderDirty()
    }

    fun dragSelectedElements(dxCanvas: Float, dyCanvas: Float, canvasW: Int, canvasH: Int) {
        if (!_editMode.value || _selectedUids.value.isEmpty()) return
        val stageRatio = StageRatio.fromCode(_project.value.stage.ifBlank { _project.value.ratio })
        val k = min(canvasW.toFloat() / stageRatio.stageW, canvasH.toFloat() / stageRatio.stageH).coerceAtLeast(0.05f)
        val dxStage = dxCanvas / k
        val dyStage = dyCanvas / k
        val sIdx = _selectedSceneIndex.value
        val uids = _selectedUids.value
        updateProject(recordUndo = false) { p ->
            val scenes = p.scenes.mapIndexed { idx, sc ->
                if (idx != sIdx || sc.el == null) sc
                else sc.copy(el = sc.el.map { el ->
                    if (el.uid in uids && !el.locked) {
                        el.copy(x = (el.x + dxStage).roundToInt().toFloat(), y = (el.y + dyStage).roundToInt().toFloat())
                    } else el
                })
            }
            p.copy(scenes = scenes)
        }
    }

    fun snapshotForUndo() = pushUndo()

    fun getFirstSelectedElement(): Spec4Element? {
        val uid = _selectedUids.value.firstOrNull() ?: return null
        return _project.value.scenes.getOrNull(_selectedSceneIndex.value)?.el?.firstOrNull { it.uid == uid }
    }

    fun updateSelectedElementText(newText: String) {
        val uid = _selectedUids.value.firstOrNull() ?: return
        val sIdx = _selectedSceneIndex.value
        updateProject { p ->
            p.copy(scenes = p.scenes.mapIndexed { idx, sc ->
                if (idx != sIdx || sc.el == null) sc
                else sc.copy(el = sc.el.map { e ->
                    if (e.uid != uid) e
                    else when (e.type) {
                        "pill", "button", "seal", "timeline", "ring" -> e.copy(label = newText, text = newText)
                        "emoji" -> e.copy(charEmoji = newText)
                        else -> e.copy(text = newText)
                    }
                })
            })
        }
    }

    fun scaleSelectedElements(factor: Float) {
        val uids = _selectedUids.value
        if (uids.isEmpty()) return
        val sIdx = _selectedSceneIndex.value
        updateProject { p ->
            p.copy(scenes = p.scenes.mapIndexed { idx, sc ->
                if (idx != sIdx || sc.el == null) sc
                else sc.copy(el = sc.el.map { e ->
                    if (e.uid in uids && !e.locked) e.copy(scale = (e.scale * factor).coerceIn(0.3f, 3.2f)) else e
                })
            })
        }
    }

    fun duplicateSelectedElement() {
        val uid = _selectedUids.value.firstOrNull() ?: return
        val sIdx = _selectedSceneIndex.value
        var newUid = ""
        updateProject { p ->
            p.copy(scenes = p.scenes.mapIndexed { idx, sc ->
                if (idx != sIdx || sc.el == null) sc
                else {
                    val src = sc.el.firstOrNull { it.uid == uid } ?: return@mapIndexed sc
                    newUid = UUID.randomUUID().toString().take(8)
                    val copy = src.copy(uid = newUid, x = src.x + 36f, y = src.y + 36f, locked = false)
                    sc.copy(el = sc.el + copy)
                }
            })
        }
        if (newUid.isNotEmpty()) _selectedUids.value = setOf(newUid)
    }

    fun bringSelectedToFront() {
        val uids = _selectedUids.value
        if (uids.isEmpty()) return
        val sIdx = _selectedSceneIndex.value
        updateProject { p ->
            p.copy(scenes = p.scenes.mapIndexed { idx, sc ->
                if (idx != sIdx || sc.el == null) sc
                else {
                    val kept = sc.el.filterNot { it.uid in uids }
                    val top = sc.el.filter { it.uid in uids }
                    sc.copy(el = kept + top)
                }
            })
        }
    }

    fun toggleLockSelected() {
        val uids = _selectedUids.value
        if (uids.isEmpty()) return
        val sIdx = _selectedSceneIndex.value
        updateProject { p ->
            p.copy(scenes = p.scenes.mapIndexed { idx, sc ->
                if (idx != sIdx || sc.el == null) sc
                else sc.copy(el = sc.el.map { e -> if (e.uid in uids) e.copy(locked = !e.locked) else e })
            })
        }
    }

    fun selectAllInCurrentScene() {
        val els = _project.value.scenes.getOrNull(_selectedSceneIndex.value)?.el ?: emptyList()
        _selectedUids.value = els.map { it.uid }.toSet()
        notifyRenderDirty()
    }

    fun deleteSelectedElements() {
        val uids = _selectedUids.value
        if (uids.isEmpty()) return
        val sIdx = _selectedSceneIndex.value
        updateProject { p ->
            p.copy(scenes = p.scenes.mapIndexed { idx, sc ->
                if (idx != sIdx || sc.el == null) sc
                else sc.copy(el = sc.el.filterNot { it.uid in uids && !it.locked })
            })
        }
        _selectedUids.value = emptySet()
    }

    fun addQuickExplainerElement(kind: String) {
        var proj = _project.value
        if (!proj.isPro) {
            proj = TextSplitting.convertToSpec4(proj)
        }
        val stage = StageRatio.fromCode(proj.stage.ifBlank { proj.ratio })
        val sw = stage.stageW.toFloat()
        val sh = stage.stageH.toFloat()
        val uid = UUID.randomUUID().toString().take(8)
        val newEl = when (kind) {
            "globe" -> Spec4Element(uid = uid, type = "globe", x = sw / 2f, y = sh * 0.48f, r = min(sw, sh) * 0.22f, dur = 2f, route = true)
            "timeline" -> Spec4Element(
                uid = uid, type = "timeline", x = sw / 2f, y = sh * 0.54f, w = sw * 0.78f,
                label = "সময়রেখা", ticks = listOf(TimelineTick(0f, "২০২০"), TimelineTick(0.5f, "২০২৩"), TimelineTick(1f, "২০২৬")),
                dur = 2f
            )
            "bars" -> Spec4Element(
                uid = uid, type = "bars", x = sw / 2f, y = sh * 0.55f, w = sw * 0.72f, h = sh * 0.28f,
                barData = listOf(BarDataItem("ক", 45f), BarDataItem("খ", 72f), BarDataItem("গ", 94f)),
                suffix = "%", dur = 1.5f
            )
            "ring" -> Spec4Element(uid = uid, type = "ring", x = sw / 2f, y = sh * 0.48f, r = min(sw, sh) * 0.14f, value = 82f, maxVal = 100f, suffix = "%", label = "সাফল্য")
            "mark" -> Spec4Element(uid = uid, type = "mark", mode = "strike", x = sw / 2f, y = sh * 0.50f, w = sw * 0.55f, h = 90f, color = "#E11D48")
            "arrow" -> Spec4Element(uid = uid, type = "arrow", x = sw * 0.3f, y = sh * 0.65f, toPt = (sw * 0.7f) to (sh * 0.4f), lw = 10f, head = 28f)
            "person" -> Spec4Element(uid = uid, type = "person", role = "teacher", gender = "M", mood = "happy", act = "wave", x = sw * 0.78f, y = sh * 0.65f, size = min(sw, sh) * 0.42f, say = "দেখুন!")
            "seal" -> Spec4Element(uid = uid, type = "seal", x = sw * 0.78f, y = sh * 0.25f, r = min(sw, sh) * 0.11f, label = "১০০%\nসেরা")
            else -> Spec4Element(uid = uid, type = "text", x = sw / 2f, y = sh * 0.45f, w = sw * 0.8f, size = 72f, text = "নতুন লেখা")
        }
        val sIdx = _selectedSceneIndex.value
        updateProject {
            proj.copy(scenes = proj.scenes.mapIndexed { idx, sc ->
                if (idx != sIdx) sc else sc.copy(el = (sc.el ?: emptyList()) + newEl)
            })
        }
        _editMode.value = true
        _selectedUids.value = setOf(uid)
        toast("নতুন এলিমেন্ট যোগ হয়েছে ✨")
    }

    fun addImageElementToScene(uriStr: String, pipPreset: String = "center") {
        var proj = _project.value
        if (!proj.isPro) proj = TextSplitting.convertToSpec4(proj)
        val stage = StageRatio.fromCode(proj.stage.ifBlank { proj.ratio })
        val sw = stage.stageW.toFloat()
        val sh = stage.stageH.toFloat()
        val uid = UUID.randomUUID().toString().take(8)
        val (x, y, w, h, frame) = when (pipPreset) {
            "top" -> listOf(sw / 2f, sh * 0.30f, sw * 0.86f, sh * 0.36f, "card")
            "bottom" -> listOf(sw / 2f, sh * 0.68f, sw * 0.86f, sh * 0.36f, "card")
            "browser" -> listOf(sw / 2f, sh * 0.48f, sw * 0.88f, sh * 0.46f, "browser")
            "phone" -> listOf(sw / 2f, sh * 0.50f, sw * 0.56f, sh * 0.62f, "phone")
            "polaroid" -> listOf(sw / 2f, sh * 0.48f, sw * 0.74f, sh * 0.48f, "polaroid")
            else -> listOf(sw / 2f, sh * 0.46f, sw * 0.84f, sh * 0.42f, "card")
        }
        val mediaEl = Spec4Element(
            uid = uid,
            type = "image",
            mediaUri = uriStr,
            x = x as Float,
            y = y as Float,
            w = w as Float,
            h = h as Float,
            r = 28f,
            frame = frame as String,
            kb = 0.08f,
            animIn = ElementAnimIn("pop")
        )
        val sIdx = _selectedSceneIndex.value
        updateProject {
            proj.copy(scenes = proj.scenes.mapIndexed { idx, sc ->
                if (idx != sIdx) sc else sc.copy(el = (sc.el ?: emptyList()) + mediaEl)
            })
        }
        _editMode.value = true
        _selectedUids.value = setOf(uid)
        toast("ছবি/মিডিয়া স্টেজে যোগ হয়েছে 🖼️")
    }

    // --- Scene Editor Operations ---
    fun updateScene(index: Int, transform: (MotionScene) -> MotionScene) {
        updateProject { p ->
            p.copy(scenes = p.scenes.mapIndexed { i, sc -> if (i == index) transform(sc) else sc })
        }
    }

    fun addScene(afterIndex: Int? = null) {
        updateProject { p ->
            val list = p.scenes.toMutableList()
            val idx = if (afterIndex != null && afterIndex in list.indices) afterIndex + 1 else list.size
            val newScene = if (p.isPro) {
                val base = MotionScene(id = "s${list.size + 1}", text = "নতুন সিন ${list.size + 1}", dur = 3.5f)
                val conv = TextSplitting.convertToSpec4(p.copy(spec = 0, scenes = listOf(base))).scenes.first()
                conv
            } else {
                MotionScene(id = "s${list.size + 1}", text = "নতুন সিন ${list.size + 1}", dur = 3.5f, anim = "up")
            }
            list.add(idx, newScene)
            _selectedSceneIndex.value = idx
            p.copy(scenes = list)
        }
    }

    fun duplicateScene(index: Int) {
        updateProject { p ->
            val src = p.scenes.getOrNull(index) ?: return@updateProject p
            val list = p.scenes.toMutableList()
            list.add(index + 1, src.copy(id = "s_${System.currentTimeMillis()}"))
            p.copy(scenes = list)
        }
    }

    fun deleteScene(index: Int) {
        if (_project.value.scenes.size <= 1) {
            toast("অন্তত ১টি সিন থাকতে হবে")
            return
        }
        updateProject { p ->
            p.copy(scenes = p.scenes.filterIndexed { i, _ -> i != index })
        }
    }

    fun moveScene(index: Int, delta: Int) {
        val target = index + delta
        val size = _project.value.scenes.size
        if (index !in 0 until size || target !in 0 until size) return
        updateProject { p ->
            val list = p.scenes.toMutableList()
            val item = list.removeAt(index)
            list.add(target, item)
            _selectedSceneIndex.value = target
            p.copy(scenes = list)
        }
    }

    fun splitScene(index: Int) {
        val sc = _project.value.scenes.getOrNull(index) ?: return
        val words = sc.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size < 2) {
            toast("ভাগ করতে অন্তত ২টি শব্দ লাগবে")
            return
        }
        val mid = words.size / 2
        val part1 = words.subList(0, mid).joinToString(" ")
        val part2 = words.subList(mid, words.size).joinToString(" ")
        val halfDur = max(1.5f, (sc.dur * 5f).roundToInt() / 10f)
        updateProject { p ->
            val list = p.scenes.toMutableList()
            list[index] = sc.copy(text = part1, dur = halfDur, el = null)
            list.add(index + 1, sc.copy(id = "s_${System.currentTimeMillis()}", text = part2, dur = halfDur, el = null))
            p.copy(spec = if (p.isPro) 0 else p.spec, scenes = list)
        }
        toast("সিন ২ ভাগে ভাগ হয়েছে ✂️")
    }

    fun mergeWithNext(index: Int) {
        val list = _project.value.scenes
        if (index !in 0 until list.lastIndex) return
        val a = list[index]
        val b = list[index + 1]
        updateProject { p ->
            val mutable = p.scenes.toMutableList()
            mutable[index] = a.copy(
                text = "${a.text} ${b.text}".trim(),
                dur = a.dur + b.dur,
                el = null
            )
            mutable.removeAt(index + 1)
            p.copy(spec = if (p.isPro) 0 else p.spec, scenes = mutable)
        }
        toast("পাশের সিনের সাথে মার্জ হয়েছে 🔗")
    }

    fun autoDirectAll() {
        updateProject { p ->
            p.copy(scenes = TextSplitting.autoDirectScenes(p.scenes))
        }
        toast("🪄 অটো ডিরেকশন ও ইমোজি প্রয়োগ হয়েছে!")
    }

    fun setAllScenesSpeed(durSec: Float) {
        updateProject { p ->
            p.copy(scenes = p.scenes.map { it.copy(dur = durSec.coerceIn(1f, 15f)) })
        }
        toast("সব সিনের সময় ${durSec}s সেট হয়েছে ⏱️")
    }

    fun addLogoIntroOutro(logoText: String, includeIntro: Boolean, includeOutro: Boolean) {
        updateProject { p ->
            val list = p.scenes.toMutableList()
            if (includeIntro) {
                list.add(0, MotionScene(id = "intro_${System.currentTimeMillis()}", text = "**$logoText**", sub = "উপস্থাপনায়", emoji = "🎬", dur = 2.8f, anim = "zoom"))
            }
            if (includeOutro) {
                list.add(MotionScene(id = "outro_${System.currentTimeMillis()}", text = "**$logoText**", sub = p.cta.ifBlank { "ধন্যবাদ • ফলো করুন" }, emoji = "👉", dur = 3.2f, anim = "pop", type = "cta"))
            }
            p.copy(scenes = list)
        }
        toast("লোগো ইন্ট্রো/আউট্রো যুক্ত হয়েছে 🎬")
    }

    fun addContactBoxScene(phone: String, social: String, website: String) {
        val parts = listOf(phone, social, website).filter { it.isNotBlank() }.joinToString(" | ")
        if (parts.isBlank()) return
        updateProject { p ->
            val sc = MotionScene(id = "contact_${System.currentTimeMillis()}", text = parts, sub = "যোগাযোগ করুন", emoji = "📞", dur = 4f, type = "list", anim = "up")
            p.copy(scenes = p.scenes + sc)
        }
        toast("কন্টাক্ট বক্স সিন যুক্ত হয়েছে 📞")
    }

    fun upgradeToProVisuals() {
        updateProject { p ->
            val converted = TextSplitting.convertToSpec4(p)
            TextSplitting.enrichSpec4Project(converted)
        }
        toast("✨ Pro চরিত্র ও ভিজ্যুয়াল যুক্ত হয়েছে!")
    }

    // --- Style, Look, Templates, Themes ---
    fun updateProjectMeta(transform: (MotionProject) -> MotionProject) {
        updateProject(transform = transform)
    }

    fun changeRatio(newRatioCode: String) {
        updateProject { p -> TextSplitting.reflowProjectRatio(p, newRatioCode) }
        toast("সাইজ $newRatioCode সেট হয়েছে 📐")
    }

    fun applyTheme(themeId: String) {
        val th = StudioPresets.ALL_THEMES[themeId] ?: return
        updateProject { p ->
            p.copy(
                theme = themeId,
                colors = p.colors.copy(bg = th.bg, bg2 = th.bg, ink = th.fg, accent = th.ac, accent2 = th.ac)
            )
        }
    }

    fun applyFont(fontName: String) {
        updateProject { p -> p.copy(font = fontName) }
    }

    fun applyLookPreset(look: LookPreset) {
        updateProject { p ->
            p.copy(
                colors = look.colors,
                substyle = look.subStyle,
                sub = true
            )
        }
        toast("লুক '${look.name}' প্রয়োগ হয়েছে ✨")
    }

    fun saveCustomLook(name: String, subStyle: String, colors: Spec4Colors) = viewModelScope.launch {
        val look = LookPreset(
            id = "custom_${System.currentTimeMillis()}",
            name = name.ifBlank { "My Look" },
            cat = "নিজের",
            subStyle = subStyle,
            colors = colors,
            isCustom = true
        )
        repo.saveCustomLook(look)
        toast("কাস্টম লুক সংরক্ষিত ✅")
    }

    fun deleteCustomLook(id: String) = viewModelScope.launch {
        repo.deleteCustomLook(id)
        toast("লুক মুছে ফেলা হয়েছে")
    }

    fun importLookBmlookJson(raw: String) {
        runCatching {
            val o = JSONObject(raw)
            val cols = o.optJSONObject("colors") ?: o
            val look = LookPreset(
                id = "custom_${System.currentTimeMillis()}",
                name = o.optString("name", "Imported Look"),
                cat = "নিজের",
                subStyle = o.optString("subStyle", "dark"),
                colors = Spec4Colors(
                    bg = cols.optString("bg", "#0B1020"),
                    bg2 = cols.optString("bg2", "#1B2150"),
                    ink = cols.optString("ink", "#FFFFFF"),
                    accent = cols.optString("accent", "#FFD60A"),
                    accent2 = cols.optString("accent2", "#4ADE80")
                ),
                isCustom = true
            )
            viewModelScope.launch { repo.saveCustomLook(look) }
            applyLookPreset(look)
        }.onFailure {
            toast("⚠️ সঠিক .bmlook JSON দিন")
        }
    }

    fun applyMotionTemplate100(mt: MotionTemplate100) {
        updateProject { p ->
            val scenes = p.scenes.mapIndexed { idx, sc ->
                sc.copy(anim = mt.anims[idx % mt.anims.size])
            }
            p.copy(
                mt = mt.id,
                theme = mt.theme.id,
                deco = mt.deco,
                pat = mt.pat,
                trans = mt.trans,
                tfx = mt.tfx,
                font = mt.font,
                aspd = mt.speed,
                colors = Spec4Colors(mt.theme.bg, mt.theme.bg, mt.theme.fg, mt.theme.ac, mt.theme.ac),
                scenes = scenes
            )
        }
        toast("মোশন স্টাইল #${mt.id} (${mt.name}) প্রয়োগ হয়েছে!")
    }

    fun applyDesignPreset100(ds: DesignPreset100) {
        val th = StudioPresets.ALL_THEMES[ds.themeId] ?: StudioPresets.BASE_THEMES.getValue("warm")
        updateProject { p ->
            val scenes = p.scenes.mapIndexed { idx, sc ->
                sc.copy(anim = ds.anims[idx % ds.anims.size])
            }
            p.copy(
                theme = ds.themeId,
                tfx = ds.tfx,
                font = ds.font,
                trans = ds.trans,
                pat = ds.pat,
                colors = Spec4Colors(th.bg, th.bg, th.fg, th.ac, th.ac),
                scenes = scenes
            )
        }
        toast("ডিজাইন #${ds.id} (${ds.name}) প্রয়োগ হয়েছে 🎨")
    }

    fun applyBuiltInTemplate(tpl: BuiltInTemplate) {
        val th = StudioPresets.ALL_THEMES[tpl.theme] ?: StudioPresets.BASE_THEMES.getValue("warm")
        updateProject {
            MotionProject(
                title = tpl.name,
                theme = tpl.theme,
                ratio = tpl.ratio,
                stage = tpl.ratio,
                cta = tpl.cta,
                trans = tpl.trans,
                colors = Spec4Colors(th.bg, th.bg, th.fg, th.ac, th.ac),
                scenes = tpl.scenes
            )
        }
        _currentTimeSec.value = 0f
        _selectedSceneIndex.value = 0
        toast("টেমপ্লেট '${tpl.name}' লোড হয়েছে 📑")
    }

    fun saveCurrentAsTemplate(name: String, category: String = "নিজের", emoji: String = "🎬") = viewModelScope.launch {
        repo.saveCustomTemplate(name, category, emoji, _project.value)
        toast("কাস্টম টেমপ্লেট সংরক্ষিত 💾")
    }

    fun deleteCustomTemplate(customId: String) = viewModelScope.launch {
        repo.deleteCustomTemplate(customId)
        toast("টেমপ্লেট মুছে ফেলা হয়েছে")
    }

    fun autoMagicStyle() {
        val cur = _project.value
        val moodIdx = TextSplitting.topMood(cur.scenes)
        val themeId = if (moodIdx in StudioPresets.MOOD_RULES.indices) {
            StudioPresets.MOOD_RULES[moodIdx].themeId
        } else {
            val keys = StudioPresets.BASE_THEMES.keys.toList()
            keys[(cur.scenes.size + cur.title.length) % keys.size]
        }
        val th = StudioPresets.ALL_THEMES[themeId] ?: StudioPresets.BASE_THEMES.getValue("warm")
        val autoTransitions = TextSplitting.computeAutoTransitions(cur.scenes)
        updateProject { p ->
            p.copy(
                theme = themeId,
                colors = Spec4Colors(th.bg, th.bg, th.fg, th.ac, th.ac),
                scenes = TextSplitting.autoDirectScenes(p.scenes),
                vtr = p.vtr.copy(on = true, mode = "auto", perScene = autoTransitions),
                sub = true
            )
        }
        toast("🪄 অটো স্টাইল ও ট্রানজিশন প্রয়োগ সম্পন্ন!")
    }

    // --- Saved Project Slots & Series ---
    fun saveSlot(slotName: String) = viewModelScope.launch {
        repo.saveProjectSlot(slotName, _project.value)
        toast("প্রজেক্ট '$slotName' স্লটে সংরক্ষিত ✅")
    }

    fun loadSlot(jsonContent: String) {
        val parsed = LooseJsonParser.parseLooseProject(jsonContent)
        updateProject { parsed }
        _currentTimeSec.value = 0f
        _selectedSceneIndex.value = 0
        toast("সংরক্ষিত প্রজেক্ট লোড হয়েছে 📂")
    }

    fun deleteSlot(id: Long) = viewModelScope.launch {
        repo.deleteProjectSlot(id)
        toast("স্লট মুছে ফেলা হয়েছে")
    }

    fun saveSeries(series: SeriesEntity) = viewModelScope.launch {
        repo.saveSeries(series)
        toast("সিরিজ '${series.channelName}' সেভ হয়েছে 📺")
    }

    fun applySeriesBranding(series: SeriesEntity, episodeNum: Int) {
        val th = StudioPresets.ALL_THEMES[series.theme] ?: StudioPresets.BASE_THEMES.getValue("dark")
        updateProject { p ->
            p.copy(
                brand = series.handle.ifBlank { series.channelName },
                theme = series.theme,
                font = series.font,
                ratio = series.ratio,
                colors = Spec4Colors(th.bg, th.bg, th.fg, th.ac, th.ac),
                title = "${series.channelName} - পর্ব ${TextSplitting.toBanglaDigits(episodeNum.toString())}"
            )
        }
        toast("পর্ব $episodeNum ব্র্যান্ডিং যুক্ত হয়েছে 📺")
    }

    fun deleteSeries(id: Long) = viewModelScope.launch {
        repo.deleteSeries(id)
    }

    // --- Stock Media Search ---
    fun searchStockMedia(query: String, videoMode: Boolean = false) {
        val q = query.trim().ifBlank {
            TextSplitting.englishKeywordFor(_project.value.scenes.getOrNull(_selectedSceneIndex.value) ?: MotionScene())
        }
        viewModelScope.launch {
            _stockLoading.value = true
            val list = stockClient.searchImages(q, source = "all", ratioCode = _project.value.ratio)
            _stockResults.value = list
            _stockLoading.value = false
            if (list.isEmpty()) toast("কোনো মিডিয়া পাওয়া যায়নি, অন্য শব্দ চেষ্টা করুন")
        }
    }

    fun setSceneMediaUri(sceneIndex: Int, uri: String?) {
        updateScene(sceneIndex) { it.copy(mediaUri = uri) }
        toast(if (uri == null) "ছবি সরানো হয়েছে" else "ছবি সিনে যুক্ত হয়েছে 🖼️")
    }

    fun setGlobalBgUri(uri: String?) {
        updateProject { it.copy(globalBgUri = uri) }
        toast(if (uri == null) "গ্লোবাল ব্যাকগ্রাউন্ড সরানো হয়েছে" else "গ্লোবাল ব্যাকগ্রাউন্ড সেট হয়েছে 🖼️")
    }

    // --- Voice, TTS, Mic & Music ---
    fun speakSelectedScene() {
        val sc = _project.value.scenes.getOrNull(_selectedSceneIndex.value) ?: return
        voiceEngine.speakScene(sc)
    }

    fun stopSpeaking() = voiceEngine.stopSpeaking()

    fun generateAndAttachTtsVoice() {
        viewModelScope.launch {
            toast("🗣️ বাংলা TTS ভয়েস তৈরি হচ্ছে...")
            val res = voiceEngine.synthesizeProjectTtsToFile(_project.value)
            if (res == null) {
                toast("⚠️ আপনার ডিভাইসে বাংলা TTS ভয়েস প্যাক অনুপলব্ধ, লাইভ স্পিচ ব্যবহার করুন")
                speakSelectedScene()
            } else {
                val (file, updatedScenes) = res
                updateProject { p ->
                    p.copy(
                        scenes = updatedScenes,
                        voiceAudioUri = file.absolutePath,
                        sub = true
                    )
                }
                _voiceLockInfo.value = "TTS ভয়েস সিঙ্ক সম্পন্ন (${updatedScenes.size} সিন)"
                toast("✅ TTS ভয়েস ও সাবটাইটেল সিঙ্ক সম্পন্ন!")
            }
        }
    }

    fun startMicRecording() {
        val f = voiceEngine.startRecording()
        if (f == null) {
            toast("⚠️ মাইক্রোফোন শুরু করা যায়নি")
            return
        }
        _isRecording.value = true
        _recordingSeconds.value = 0
        recordTimerJob?.cancel()
        recordTimerJob = viewModelScope.launch {
            while (_isRecording.value) {
                delay(1000L)
                _recordingSeconds.value += 1
            }
        }
    }

    fun stopMicRecording() {
        _isRecording.value = false
        recordTimerJob?.cancel()
        val res = voiceEngine.stopRecording()
        if (res != null) {
            val (file, dur) = res
            viewModelScope.launch {
                val (synced, totalSec) = voiceEngine.syncVoiceToScenes(file.absolutePath, _project.value.scenes)
                updateProject { p ->
                    p.copy(
                        scenes = synced,
                        voiceAudioUri = file.absolutePath
                    )
                }
                _voiceLockInfo.value = "🎙️ রেকর্ড (${String.format("%.1f", dur)}s / ${String.format("%.1f", totalSec)}s) সিঙ্ক হয়েছে"
                toast("✅ ভয়েস রেকর্ড ও সিঙ্ক সম্পন্ন!")
            }
        }
    }

    fun attachExternalVoiceUri(uri: Uri) {
        viewModelScope.launch {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val uriStr = uri.toString()
            val (synced, totalSec) = voiceEngine.syncVoiceToScenes(uriStr, _project.value.scenes)
            updateProject { p ->
                p.copy(
                    scenes = synced,
                    voiceAudioUri = uriStr,
                    sub = true
                )
            }
            _voiceLockInfo.value = if (totalSec > 0f) "🔒 ভয়েস-লক সিঙ্ক (${String.format("%.1f", totalSec)}s)" else "🔒 ভয়েস যুক্ত"
            toast("✅ ভয়েস ফাইল সিঙ্ক হয়েছে!")
        }
    }

    fun syncVoiceAgain() {
        val uri = _project.value.voiceAudioUri ?: return
        viewModelScope.launch {
            val (synced, totalSec) = voiceEngine.syncVoiceToScenes(uri, _project.value.scenes)
            updateProject { it.copy(scenes = synced) }
            _voiceLockInfo.value = "🔒 ভয়েস-লক সিঙ্ক (${String.format("%.1f", totalSec)}s)"
            toast("🪄 ভয়েস সিঙ্ক সম্পন্ন!")
        }
    }

    fun clearVoiceAudio() {
        updateProject { it.copy(voiceAudioUri = null) }
        _voiceLockInfo.value = null
        synthAudio.stopPlayback()
        toast("ভয়েস সরানো হয়েছে")
    }

    fun selectSynthMusic(style: String) {
        _activeMusicStyle.value = style
        if (style == "none") {
            updateProject { it.copy(musicAudioUri = null) }
            synthAudio.stopPlayback()
            toast("মিউজিক বন্ধ করা হয়েছে")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val wav = synthAudio.ensureSynthMusicFile(style, _project.value)
            updateProject { it.copy(musicAudioUri = wav.absolutePath) }
            if (_isPlaying.value) {
                synthAudio.startPlayback(_project.value.voiceAudioUri, wav.absolutePath, _currentTimeSec.value, _project.value.mix)
            }
            toast("🎵 মিউজিক স্টাইল যুক্ত হয়েছে!")
        }
    }

    fun attachCustomMusicUri(uri: Uri) {
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        _activeMusicStyle.value = "custom"
        updateProject { it.copy(musicAudioUri = uri.toString()) }
        toast("🎶 কাস্টম মিউজিক যুক্ত হয়েছে!")
    }

    fun playSfx(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            synthAudio.playSfx(name)
        }
    }

    private fun resolveActiveMusicPath(proj: MotionProject): String? {
        if (!proj.musicAudioUri.isNullOrBlank()) return proj.musicAudioUri
        val st = _activeMusicStyle.value
        if (st == "none") return null
        return synthAudio.ensureSynthMusicFile(st, proj).absolutePath
    }

    // --- Export Actions ---
    fun exportMp4(highQuality1080p: Boolean = false) {
        if (exportJob?.isActive == true) return
        pause()
        exportJob = viewModelScope.launch {
            runCatching {
                val out = mp4Exporter.exportMp4(
                    project = _project.value,
                    highQuality1080p = highQuality1080p,
                    fps = 24,
                    includeSynthMusicStyle = _activeMusicStyle.value
                ) { prog ->
                    _exportProgress.value = prog
                }
                _lastExportedFile.value = out
                refreshExportHistory()
                toast("🎬 MP4 সেভ হয়েছে: ${out.name}")
            }.onFailure { e ->
                if (e !is CancellationException) {
                    toast("⚠️ MP4 রেন্ডার ব্যর্থ: ${e.message ?: "ত্রুটি"}")
                }
            }
            _exportProgress.value = null
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        _exportProgress.value = null
        toast("এক্সপোর্ট বাতিল হয়েছে")
    }

    fun exportAllRatiosMp4() {
        if (exportJob?.isActive == true) return
        pause()
        exportJob = viewModelScope.launch {
            val base = _project.value
            val ratios = listOf("9:16", "16:9", "1:1", "4:5")
            var last: File? = null
            runCatching {
                ratios.forEachIndexed { idx, r ->
                    val scaled = TextSplitting.reflowProjectRatio(base, r)
                    last = mp4Exporter.exportMp4(scaled, highQuality1080p = false, fps = 24) { p ->
                        _exportProgress.value = p.copy(
                            fraction = (idx + p.fraction) / ratios.size,
                            statusText = "সাইজ $r (${idx + 1}/4): ${p.statusText}"
                        )
                    }
                }
                _lastExportedFile.value = last
                refreshExportHistory()
                toast("✨ সব ৪টি সাইজে MP4 তৈরি সম্পন্ন!")
            }.onFailure {
                if (it !is CancellationException) toast("⚠️ ব্যাচ রেন্ডার ব্যর্থ")
            }
            _exportProgress.value = null
        }
    }

    fun exportThumbnailPng(shareAfter: Boolean = false) {
        viewModelScope.launch {
            val f = projectExporter.exportThumbnailPng(_project.value, _selectedSceneIndex.value)
            _lastExportedFile.value = f
            refreshExportHistory()
            toast("🖼️ থাম্বনেইল PNG সেভ হয়েছে: ${f.name}")
            if (shareAfter) projectExporter.shareFile(f, "image/png", "থাম্বনেইল শেয়ার করুন")
        }
    }

    fun exportSrt(shareAfter: Boolean = true) {
        viewModelScope.launch {
            val f = projectExporter.exportSrtFile(_project.value)
            refreshExportHistory()
            toast("📝 SRT ফাইল সেভ হয়েছে: ${f.name}")
            if (shareAfter) projectExporter.shareFile(f, "text/plain", "SRT শেয়ার করুন")
        }
    }

    fun exportJson(shareAfter: Boolean = true) {
        viewModelScope.launch {
            val f = projectExporter.exportJsonFile(_project.value, pretty = true)
            refreshExportHistory()
            toast("🧩 JSON সেভ হয়েছে: ${f.name}")
            if (shareAfter) projectExporter.shareFile(f, "application/json", "JSON শেয়ার করুন")
        }
    }

    fun shareFile(file: File) {
        val mime = when (file.extension.lowercase()) {
            "mp4" -> "video/mp4"
            "png" -> "image/png"
            "json" -> "application/json"
            else -> "text/plain"
        }
        projectExporter.shareFile(file, mime)
    }

    fun refreshExportHistory() {
        _exportHistory.value = projectExporter.listExportedFiles()
    }

    override fun onCleared() {
        super.onCleared()
        playJob?.cancel()
        recordTimerJob?.cancel()
        exportJob?.cancel()
        synthAudio.release()
        voiceEngine.release()
    }
}
