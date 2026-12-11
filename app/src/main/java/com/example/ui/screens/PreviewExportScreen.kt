package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.model.MotionProject
import com.example.model.StageRatio
import com.example.model.StudioPresets
import com.example.ui.components.MotionPreviewSurface
import com.example.viewmodel.StudioViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PreviewExportScreen(
    vm: StudioViewModel,
    project: MotionProject,
    timeSec: Float,
    isPlaying: Boolean,
    editMode: Boolean,
    selectedSceneIndex: Int,
    selectedUids: Set<String>,
    renderVersion: Int,
    onOpenTeleprompter: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val ctx = LocalContext.current
    val canUndo by vm.canUndo.collectAsState()
    val canRedo by vm.canRedo.collectAsState()
    val activeMusic by vm.activeMusicStyle.collectAsState()
    val voiceLock by vm.voiceLockInfo.collectAsState()
    val isRecording by vm.isRecording.collectAsState()
    val recSec by vm.recordingSeconds.collectAsState()
    val exportProgress by vm.exportProgress.collectAsState()
    val lastFile by vm.lastExportedFile.collectAsState()

    var drawerTab by remember { mutableIntStateOf(0) } // 0:Fx/Sub, 1:Audio/Voice, 2:Export
    var highQuality1080p by remember { mutableStateOf(false) }
    var editingTextDialog by remember { mutableStateOf<String?>(null) }
    var pendingPipPreset by remember { mutableStateOf("center") }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.startMicRecording()
        else vm.toast("ভয়েস রেকর্ড করতে মাইক্রোফোন অনুমতি প্রয়োজন")
    }

    val voiceFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) vm.attachExternalVoiceUri(uri)
    }

    val musicFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) vm.attachCustomMusicUri(uri)
    }

    val pipImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) vm.addImageElementToScene(uri.toString(), pendingPipPreset)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Top Controls: Ratio, Edit Mode, Undo/Redo, Safe/Prog
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = editMode,
                        onClick = { vm.setEditMode(!editMode) },
                        label = { Text(if (editMode) "🖐 এডিট চালু" else "🖐 স্টেজ এডিট") },
                        modifier = Modifier.testTag("toggle_edit_mode_btn")
                    )
                    IconButton(onClick = { vm.undo() }, enabled = canUndo) { Icon(Icons.Filled.Undo, "আন্ডু") }
                    IconButton(onClick = { vm.redo() }, enabled = canRedo) { Icon(Icons.Filled.Redo, "রিডু") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = project.safe,
                        onClick = { vm.updateProjectMeta { it.copy(safe = !it.safe) } },
                        label = { Text("সেফ") }
                    )
                    FilterChip(
                        selected = project.prog,
                        onClick = { vm.updateProjectMeta { it.copy(prog = !it.prog) } },
                        label = { Text("বার") }
                    )
                }
            }

            // Live Motion Canvas Surface
            MotionPreviewSurface(
                renderer = vm.renderer,
                project = project,
                timeSec = timeSec,
                editMode = editMode,
                selectedUids = selectedUids,
                isPlaying = isPlaying,
                renderVersion = renderVersion,
                onImageLoaded = { vm.notifyRenderDirty() },
                onTapStage = { x, y, w, h -> vm.tapStageCanvas(x, y, w, h) },
                onDragStart = { vm.snapshotForUndo() },
                onDragDelta = { dx, dy, w, h -> vm.dragSelectedElements(dx, dy, w, h) }
            )

            // Ratio Switcher Row
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(StageRatio.entries) { r ->
                    FilterChip(
                        selected = project.ratio == r.code,
                        onClick = { vm.changeRatio(r.code) },
                        label = { Text(r.code) }
                    )
                }
            }

            // Transport & Seek Bar
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledIconButton(
                            onClick = { vm.togglePlay() },
                            modifier = Modifier.testTag("preview_play_pause_btn")
                        ) {
                            Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, "প্লে/বিরতি")
                        }
                        IconButton(onClick = { vm.stopPlayback() }, modifier = Modifier.testTag("preview_stop_btn")) {
                            Icon(Icons.Filled.Stop, "থামুন")
                        }
                        Slider(
                            value = timeSec.coerceIn(0f, project.totalDurationSec),
                            onValueChange = { vm.seekTo(it) },
                            valueRange = 0f..project.totalDurationSec.coerceAtLeast(0.5f),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${String.format(Locale.US, "%.1f", timeSec)}/${String.format(Locale.US, "%.1f", project.totalDurationSec)}s",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    // Scene Quick Jump Chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(project.scenes) { idx, sc ->
                            FilterChip(
                                selected = idx == selectedSceneIndex,
                                onClick = { vm.jumpToScene(idx) },
                                label = { Text("${idx + 1}. ${sc.emoji.ifBlank { "🎬" }}") }
                            )
                        }
                    }
                    if (voiceLock != null) {
                        Text(voiceLock ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Pro Interactive Element Toolbar (visible in Edit Mode)
            if (editMode) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("✏️ Pro স্টেজ এডিটর (ট্যাপ ও ড্র্যাগ করে সরান)", style = MaterialTheme.typography.titleMedium)

                        if (selectedUids.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    AssistChip(onClick = {
                                        val el = vm.getFirstSelectedElement()
                                        editingTextDialog = el?.label ?: el?.text ?: el?.charEmoji ?: ""
                                    }, label = { Text("📝 লেখা এডিট") })
                                }
                                item { AssistChip(onClick = { vm.scaleSelectedElements(1.15f) }, label = { Text("🔍+ বড়") }) }
                                item { AssistChip(onClick = { vm.scaleSelectedElements(0.87f) }, label = { Text("🔍- ছোট") }) }
                                item { AssistChip(onClick = { vm.duplicateSelectedElement() }, label = { Text("📋 কপি") }) }
                                item { AssistChip(onClick = { vm.bringSelectedToFront() }, label = { Text("⬆️ ওপরে") }) }
                                item { AssistChip(onClick = { vm.toggleLockSelected() }, label = { Text("🔒 লক/আনলক") }) }
                                item { AssistChip(onClick = { vm.deleteSelectedElements() }, label = { Text("🗑️ মুছুন") }) }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("এডিট করতে স্টেজের যেকোনো অংশে ট্যাপ করুন", style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = { vm.selectAllInCurrentScene() }) { Text("সব সিলেক্ট") }
                            }
                        }

                        Text("➕ দ্রুত এলিমেন্ট ও মিডিয়া যোগ:", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val quickItems = listOf(
                                "person" to "🧑‍🏫 চরিত্র",
                                "globe" to "🌍 গ্লোব",
                                "timeline" to "⏳ টাইমলাইন",
                                "bars" to "📊 চার্ট",
                                "ring" to "⭕ রিং %",
                                "seal" to "⭐ সিল",
                                "mark" to "❌ স্ট্রাইক",
                                "arrow" to "➡️ তীর"
                            )
                            items(quickItems) { (k, label) ->
                                AssistChip(onClick = { vm.addQuickExplainerElement(k) }, label = { Text(label) })
                            }
                        }

                        Text("🖼️ PiP ছবি/মিডিয়া ফ্রেম:", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val pips = listOf(
                                "center" to "মাঝে কার্ড",
                                "browser" to "ব্রাউজার ফ্রেম",
                                "phone" to "ফোন মকআপ",
                                "polaroid" to "পোলারয়েড",
                                "top" to "উপরের অংশ",
                                "bottom" to "নিচের অংশ"
                            )
                            items(pips) { (preset, label) ->
                                AssistChip(
                                    onClick = {
                                        pendingPipPreset = preset
                                        pipImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    label = { Text("+ $label") }
                                )
                            }
                        }
                    }
                }
            }

            // Tool Drawer Tabs (Effects / Audio & Voice / Export)
            TabRow(selectedTabIndex = drawerTab) {
                Tab(selected = drawerTab == 0, onClick = { drawerTab = 0 }, text = { Text("✨ এফেক্ট ও সাব") })
                Tab(selected = drawerTab == 1, onClick = { drawerTab = 1 }, text = { Text("🎙️ অডিও ও ভয়েস") })
                Tab(selected = drawerTab == 2, onClick = { drawerTab = 2 }, text = { Text("🎬 এক্সপোর্ট") }, modifier = Modifier.testTag("tab_export"))
            }

            when (drawerTab) {
                0 -> EffectsAndSubtitlesDrawer(vm = vm, project = project)
                1 -> AudioAndVoiceDrawer(
                    vm = vm,
                    project = project,
                    activeMusic = activeMusic,
                    isRecording = isRecording,
                    recSec = recSec,
                    onStartRecord = {
                        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (granted) vm.startMicRecording()
                        else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onPickVoice = { voiceFilePicker.launch(arrayOf("audio/*")) },
                    onPickMusic = { musicFilePicker.launch(arrayOf("audio/*")) },
                    onOpenTeleprompter = onOpenTeleprompter
                )
                2 -> ExportDrawer(
                    vm = vm,
                    highQuality1080p = highQuality1080p,
                    onToggleHq = { highQuality1080p = it },
                    exportProgress = exportProgress,
                    lastFile = lastFile,
                    onOpenHistory = onOpenHistory
                )
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    if (editingTextDialog != null) {
        var valText by remember { mutableStateOf(editingTextDialog ?: "") }
        AlertDialog(
            onDismissRequest = { editingTextDialog = null },
            title = { Text("এলিমেন্টের লেখা এডিট") },
            text = {
                OutlinedTextField(
                    value = valText,
                    onValueChange = { valText = it },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.updateSelectedElementText(valText)
                    editingTextDialog = null
                }) { Text("আপডেট") }
            },
            dismissButton = { TextButton(onClick = { editingTextDialog = null }) { Text("বাতিল") } }
        )
    }
}

@Composable
private fun EffectsAndSubtitlesDrawer(vm: StudioViewModel, project: MotionProject) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // 17 Transitions
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("🎞️ ভিডিও ট্রানজিশন (১৭ স্টাইল)", style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = project.vtr.on,
                    onCheckedChange = { on -> vm.updateProjectMeta { it.copy(vtr = it.vtr.copy(on = on)) } }
                )
            }
            if (project.vtr.on) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = project.vtr.mode == "auto",
                        onClick = { vm.updateProjectMeta { it.copy(vtr = it.vtr.copy(mode = "auto")) } },
                        label = { Text("🪄 অটো (গল্প বুঝে)") }
                    )
                    FilterChip(
                        selected = project.vtr.mode == "fixed",
                        onClick = { vm.updateProjectMeta { it.copy(vtr = it.vtr.copy(mode = "fixed")) } },
                        label = { Text("নির্দিষ্ট স্টাইল") }
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(StudioPresets.TRANSITION_LIB) { tr ->
                        FilterChip(
                            selected = project.vtr.mode == "fixed" && project.vtr.kind == tr.id,
                            onClick = {
                                vm.updateProjectMeta { it.copy(vtr = it.vtr.copy(mode = "fixed", kind = tr.id)) }
                            },
                            label = { Text("${tr.emoji} ${tr.bnName}") }
                        )
                    }
                }
            }

            HorizontalDivider()

            // Subtitles (6 styles)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("💬 অটো সাবটাইটেল (৬ স্টাইল)", style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = project.sub,
                    onCheckedChange = { sub -> vm.updateProjectMeta { it.copy(sub = sub) } }
                )
            }
            if (project.sub) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(StudioPresets.SUBTITLE_STYLES) { (id, lbl) ->
                        FilterChip(
                            selected = project.substyle == id,
                            onClick = { vm.updateProjectMeta { it.copy(substyle = id) } },
                            label = { Text(lbl) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("সাইজ ${project.subSize}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = project.subSize.toFloat(),
                        onValueChange = { v -> vm.updateProjectMeta { it.copy(subSize = v.roundToInt()) } },
                        valueRange = 70f..140f,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = project.subPos == "mid",
                        onClick = { vm.updateProjectMeta { it.copy(subPos = if (it.subPos == "mid") "bot" else "mid") } },
                        label = { Text(if (project.subPos == "mid") "মাঝে" else "নিচে") }
                    )
                }
            }

            HorizontalDivider()

            // Particles (8 types)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("✨ পার্টিকেল এফেক্ট (৮ ধরন)", style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = project.ptc.on,
                    onCheckedChange = { on -> vm.updateProjectMeta { it.copy(ptc = it.ptc.copy(on = on)) } }
                )
            }
            if (project.ptc.on) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(StudioPresets.PARTICLE_TYPES) { (id, lbl) ->
                        FilterChip(
                            selected = project.ptc.type == id,
                            onClick = { vm.updateProjectMeta { it.copy(ptc = it.ptc.copy(type = id)) } },
                            label = { Text(lbl) }
                        )
                    }
                }
            }

            HorizontalDivider()

            // 14 Deco overlays
            Text("🎀 ডেকো ফ্রেম ও ওভারলে", style = MaterialTheme.typography.titleMedium)
            val decos = listOf("none" to "বন্ধ", "frame" to "ফ্রেম", "grain" to "ফিল্ম গ্রেইন", "vign" to "ভিনিয়েট", "scan" to "স্ক্যানলাইন", "spark" to "গ্লো", "boke" to "বোকেহ", "cinema" to "সিনেমা বার", "grid" to "গ্রিড", "stars" to "তারা")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(decos) { (id, lbl) ->
                    FilterChip(
                        selected = project.deco == id,
                        onClick = { vm.updateProjectMeta { it.copy(deco = id) } },
                        label = { Text(lbl) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioAndVoiceDrawer(
    vm: StudioViewModel,
    project: MotionProject,
    activeMusic: String,
    isRecording: Boolean,
    recSec: Int,
    onStartRecord: () -> Unit,
    onPickVoice: () -> Unit,
    onPickMusic: () -> Unit,
    onOpenTeleprompter: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("🗣️ বাংলা ভয়েস ওভার ও TTS", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { vm.speakSelectedScene() }, modifier = Modifier.weight(1f)) {
                    Text("🔊 সিন শুনুন")
                }
                FilledTonalButton(onClick = { vm.generateAndAttachTtsVoice() }, modifier = Modifier.weight(1f)) {
                    Text("🎙️ TTS তৈরি ও সিঙ্ক")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { if (isRecording) vm.stopMicRecording() else onStartRecord() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.weight(1f).testTag("mic_record_btn")
                ) {
                    Icon(if (isRecording) Icons.Filled.Stop else Icons.Filled.Mic, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isRecording) "থামুন (${recSec}s)" else "মাইকে রেকর্ড")
                }
                OutlinedButton(onClick = onOpenTeleprompter, modifier = Modifier.weight(1f)) {
                    Text("📜 টেলিপ্রম্পটার")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onPickVoice, modifier = Modifier.weight(1f)) {
                    Text("📁 ভয়েস ফাইল")
                }
                if (project.voiceAudioUri != null) {
                    OutlinedButton(onClick = { vm.syncVoiceAgain() }, modifier = Modifier.weight(1f)) {
                        Text("🪄 রি-সিঙ্ক")
                    }
                    TextButton(onClick = { vm.clearVoiceAudio() }) { Text("সরান") }
                }
            }

            HorizontalDivider()

            Text("🎵 ব্যাকগ্রাউন্ড সিন্থ মিউজিক (৬ স্টাইল)", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = activeMusic == "none",
                        onClick = { vm.selectSynthMusic("none") },
                        label = { Text("বন্ধ") }
                    )
                }
                items(StudioPresets.MUSIC_STYLES) { (id, lbl) ->
                    FilterChip(
                        selected = activeMusic == id,
                        onClick = { vm.selectSynthMusic(id) },
                        label = { Text(lbl) }
                    )
                }
                item {
                    AssistChip(onClick = onPickMusic, label = { Text("📁 নিজের গান") })
                }
            }

            // 9 SFX Soundboard
            Text("🔔 সাউন্ড এফেক্ট (SFX প্যাড)", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(StudioPresets.SFX_NAMES.entries.toList()) { (id, lbl) ->
                    FilledTonalButton(onClick = { vm.playSfx(id) }) {
                        Text(lbl)
                    }
                }
            }

            HorizontalDivider()

            // Mixer & Ducking
            Text("🎚️ অডিও মিক্সার ও ডাকিং", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ভয়েস: ${project.mix.voiceVol}%", modifier = Modifier.width(96.dp))
                Slider(
                    value = project.mix.voiceVol.toFloat(),
                    onValueChange = { v -> vm.updateProjectMeta { it.copy(mix = it.mix.copy(voiceVol = v.roundToInt())) } },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("মিউজিক: ${project.mix.musicVol}%", modifier = Modifier.width(96.dp))
                Slider(
                    value = project.mix.musicVol.toFloat(),
                    onValueChange = { v -> vm.updateProjectMeta { it.copy(mix = it.mix.copy(musicVol = v.roundToInt())) } },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = project.mix.duck,
                        onCheckedChange = { c -> vm.updateProjectMeta { it.copy(mix = it.mix.copy(duck = c)) } }
                    )
                    Text("কথার সময় মিউজিক কমবে")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = project.mix.fade,
                        onCheckedChange = { c -> vm.updateProjectMeta { it.copy(mix = it.mix.copy(fade = c)) } }
                    )
                    Text("ফেড ইন/আউট")
                }
            }
        }
    }
}

@Composable
private fun ExportDrawer(
    vm: StudioViewModel,
    highQuality1080p: Boolean,
    onToggleHq: (Boolean) -> Unit,
    exportProgress: com.example.export.Mp4ExportProgress?,
    lastFile: java.io.File?,
    onOpenHistory: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("🎬 ভিডিও ও ফাইল এক্সপোর্ট", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onOpenHistory) { Text("হিস্ট্রি দেখুন") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !highQuality1080p, onClick = { onToggleHq(false) }, label = { Text("⚡ 720p দ্রুত") })
                FilterChip(selected = highQuality1080p, onClick = { onToggleHq(true) }, label = { Text("✨ 1080p ফুল HD") })
            }

            if (exportProgress != null) {
                LinearProgressIndicator(progress = { exportProgress.fraction }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(exportProgress.statusText, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { vm.cancelExport() }) { Text("বাতিল") }
                }
            } else {
                Button(
                    onClick = { vm.exportMp4(highQuality1080p) },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("export_mp4_btn")
                ) {
                    Icon(Icons.Filled.Movie, null)
                    Spacer(Modifier.width(8.dp))
                    Text("🎬 MP4 ভিডিও তৈরি করুন")
                }
                OutlinedButton(
                    onClick = { vm.exportAllRatiosMp4() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("📐 সব ৪টি সাইজে একসাথে MP4 তৈরি (9:16, 16:9, 1:1, 4:5)")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { vm.exportThumbnailPng(shareAfter = false) }, modifier = Modifier.weight(1f)) {
                    Text("🖼️ PNG ছবি")
                }
                OutlinedButton(onClick = { vm.exportSrt(shareAfter = true) }, modifier = Modifier.weight(1f)) {
                    Text("📝 SRT সাব")
                }
                OutlinedButton(onClick = { vm.exportJson(shareAfter = true) }, modifier = Modifier.weight(1f)) {
                    Text("🧩 JSON")
                }
            }

            if (lastFile != null && lastFile.exists()) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("সর্বশেষ এক্সপোর্ট:", style = MaterialTheme.typography.labelSmall)
                            Text(lastFile.name, style = MaterialTheme.typography.labelLarge)
                        }
                        Button(onClick = { vm.shareFile(lastFile) }, modifier = Modifier.testTag("share_last_export_btn")) {
                            Icon(Icons.Filled.Share, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("শেয়ার")
                        }
                    }
                }
            }
        }
    }
}
