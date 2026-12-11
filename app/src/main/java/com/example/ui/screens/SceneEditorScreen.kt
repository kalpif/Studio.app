package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.MotionProject
import com.example.model.MotionScene
import com.example.model.StageRatio
import com.example.model.StudioPresets
import com.example.parser.TextSplitting
import com.example.ui.components.LogoAndContactDialog
import com.example.ui.components.SceneThumbnailCardCanvas
import com.example.viewmodel.StudioViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SceneEditorScreen(
    vm: StudioViewModel,
    project: MotionProject,
    selectedSceneIndex: Int,
    renderVersion: Int,
    onGoPreview: () -> Unit
) {
    val canUndo by vm.canUndo.collectAsState()
    val canRedo by vm.canRedo.collectAsState()
    val stockResults by vm.stockResults.collectAsState()
    val stockLoading by vm.stockLoading.collectAsState()

    var showLogoContactDialog by remember { mutableStateOf(false) }
    var showSmartSplitter by remember { mutableStateOf(false) }
    var stockTargetSceneIdx by remember { mutableStateOf<Int?>(null) }
    var photoTargetSceneIdx by remember { mutableStateOf<Int?>(null) } // -1 means Global BG

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val target = photoTargetSceneIdx
            if (target == -1) vm.setGlobalBgUri(uri.toString())
            else if (target != null && target in project.scenes.indices) vm.setSceneMediaUri(target, uri.toString())
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Project Header & Global Tools
        item {
            ElevatedCard(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("📝 সিন এডিটর (${project.scenes.size}টি)", style = MaterialTheme.typography.titleLarge)
                        Row {
                            IconButton(onClick = { vm.undo() }, enabled = canUndo) { Icon(Icons.Filled.Undo, "আন্ডু") }
                            IconButton(onClick = { vm.redo() }, enabled = canRedo) { Icon(Icons.Filled.Redo, "রিডু") }
                            FilledTonalButton(onClick = onGoPreview, modifier = Modifier.testTag("editor_preview_btn")) {
                                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("প্রিভিউ")
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = project.title,
                            onValueChange = { v -> vm.updateProjectMeta { it.copy(title = v) } },
                            label = { Text("প্রজেক্ট শিরোনাম") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = project.brand,
                            onValueChange = { v -> vm.updateProjectMeta { it.copy(brand = v) } },
                            label = { Text("ব্র্যান্ড/ওয়াটারমার্ক") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Ratio Switcher
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(StageRatio.entries) { r ->
                            FilterChip(
                                selected = project.ratio == r.code,
                                onClick = { vm.changeRatio(r.code) },
                                label = { Text(r.label) }
                            )
                        }
                    }

                    // Batch tools row
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilledTonalButton(onClick = { vm.addScene() }, modifier = Modifier.testTag("add_scene_btn")) {
                                Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("নতুন সিন")
                            }
                        }
                        item {
                            OutlinedButton(onClick = { showSmartSplitter = true }) {
                                Text("✂️ লেখা থেকে সিন")
                            }
                        }
                        item {
                            OutlinedButton(onClick = { vm.autoDirectAll() }, modifier = Modifier.testTag("auto_direct_btn")) {
                                Text("🪄 অটো ডিরেক্ট")
                            }
                        }
                        item {
                            OutlinedButton(onClick = { vm.upgradeToProVisuals() }) {
                                Text("✨ Pro চরিত্র যোগ")
                            }
                        }
                        item {
                            OutlinedButton(onClick = { showLogoContactDialog = true }) {
                                Text("🎬 লোগো/কন্টাক্ট")
                            }
                        }
                        item {
                            OutlinedButton(onClick = {
                                photoTargetSceneIdx = -1
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) {
                                Text(if (project.globalBgUri != null) "🖼️ গ্লোবাল ছবি ✓" else "🖼️ গ্লোবাল ছবি")
                            }
                        }
                        if (project.globalBgUri != null) {
                            item {
                                TextButton(onClick = { vm.setGlobalBgUri(null) }) { Text("ছবি সরান") }
                            }
                        }
                    }

                    // Speed presets + Safe zone + Progress bar
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("সব সিন:", style = MaterialTheme.typography.labelLarge)
                        listOf(2.5f to "দ্রুত", 4.0f to "মাঝারি", 6.0f to "ধীর").forEach { (sec, lbl) ->
                            AssistChip(onClick = { vm.setAllScenesSpeed(sec) }, label = { Text("$lbl (${sec}s)") })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = project.prog, onCheckedChange = { c -> vm.updateProjectMeta { it.copy(prog = c) } })
                            Text("প্রগ্রেস বার", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = project.safe, onCheckedChange = { c -> vm.updateProjectMeta { it.copy(safe = c) } })
                            Text("সেফ জোন গাইড", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // Storyboard Thumbnails Strip
        item {
            LazyRow(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(project.scenes) { idx, _ ->
                    val active = idx == selectedSceneIndex
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { vm.jumpToScene(idx) }
                            .padding(4.dp)
                    ) {
                        SceneThumbnailCardCanvas(
                            renderer = vm.renderer,
                            project = project,
                            sceneIndex = idx,
                            renderVersion = renderVersion,
                            modifier = Modifier.size(width = 76.dp, height = 100.dp)
                        )
                        Text("সিন ${idx + 1}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Scene Editor Cards
        itemsIndexed(project.scenes, key = { idx, sc -> "${sc.id}_$idx" }) { idx, sc ->
            SceneCardEditor(
                index = idx,
                total = project.scenes.size,
                scene = sc,
                isPro = project.isPro,
                onUpdate = { transform -> vm.updateScene(idx, transform) },
                onDuplicate = { vm.duplicateScene(idx) },
                onSplit = { vm.splitScene(idx) },
                onMerge = { vm.mergeWithNext(idx) },
                onMoveUp = { vm.moveScene(idx, -1) },
                onMoveDown = { vm.moveScene(idx, 1) },
                onDelete = { vm.deleteScene(idx) },
                onPickPhoto = {
                    photoTargetSceneIdx = idx
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onOpenStockSearch = {
                    stockTargetSceneIdx = idx
                    vm.searchStockMedia(TextSplitting.englishKeywordFor(sc))
                },
                onClearMedia = { vm.setSceneMediaUri(idx, null) },
                onFocusPreview = {
                    vm.jumpToScene(idx)
                    onGoPreview()
                }
            )
        }
    }

    if (showLogoContactDialog) {
        LogoAndContactDialog(
            brandName = project.brand,
            onDismiss = { showLogoContactDialog = false },
            onAddLogoIntroOutro = { brand, intro, outro -> vm.addLogoIntroOutro(brand, intro, outro) },
            onAddContactBox = { ph, soc, web -> vm.addContactBoxScene(ph, soc, web) }
        )
    }

    if (showSmartSplitter) {
        var fullScript by remember { mutableStateOf("") }
        var targetCount by remember { mutableIntStateOf(6) }
        AlertDialog(
            onDismissRequest = { showSmartSplitter = false },
            title = { Text("✂️ লেখা থেকে স্বয়ংক্রিয় সিন তৈরি") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = fullScript,
                        onValueChange = { fullScript = it },
                        label = { Text("পুরো গল্প বা স্ক্রিপ্ট লিখুন") },
                        minLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("আনুমানিক সিন সংখ্যা: $targetCount")
                    Slider(value = targetCount.toFloat(), onValueChange = { targetCount = it.roundToInt() }, valueRange = 3f..25f)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val split = TextSplitting.splitTextIntoScenes(fullScript, targetCount)
                    if (split.isNotEmpty()) {
                        vm.updateProjectMeta { it.copy(spec = 0, scenes = split) }
                        vm.toast("✂️ ${split.size}টি সিন তৈরি হয়েছে!")
                        showSmartSplitter = false
                    }
                }) { Text("সিন তৈরি করুন") }
            },
            dismissButton = { TextButton(onClick = { showSmartSplitter = false }) { Text("বাতিল") } }
        )
    }

    if (stockTargetSceneIdx != null) {
        val sIdx = stockTargetSceneIdx!!
        var query by remember(sIdx) {
            mutableStateOf(TextSplitting.englishKeywordFor(project.scenes.getOrNull(sIdx) ?: MotionScene()))
        }
        AlertDialog(
            onDismissRequest = { stockTargetSceneIdx = null },
            title = { Text("🌐 স্টক মিডিয়া খুঁজুন (সিন ${sIdx + 1})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(max = 420.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("খুঁজুন (বাংলা বা English)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { vm.searchStockMedia(query) }) { Text("খুঁজুন") }
                    }
                    if (stockLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(stockResults) { item ->
                            OutlinedCard(
                                onClick = {
                                    vm.setSceneMediaUri(sIdx, item.url)
                                    stockTargetSceneIdx = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = item.thumbUrl,
                                        contentDescription = item.credit,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.credit, style = MaterialTheme.typography.labelLarge)
                                        Text(item.url, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { stockTargetSceneIdx = null }) { Text("বন্ধ") } }
        )
    }
}

@Composable
private fun SceneCardEditor(
    index: Int,
    total: Int,
    scene: MotionScene,
    isPro: Boolean,
    onUpdate: ((MotionScene) -> MotionScene) -> Unit,
    onDuplicate: () -> Unit,
    onSplit: () -> Unit,
    onMerge: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
    onPickPhoto: () -> Unit,
    onOpenStockSearch: () -> Unit,
    onClearMedia: () -> Unit,
    onFocusPreview: () -> Unit
) {
    var expanded by remember { mutableStateOf(index == 0) }
    val durText = String.format(Locale.US, "%.1fs", scene.dur)

    ElevatedCard(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }
            ) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        "সিন ${index + 1}",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    TextSplitting.clean(scene.text).ifBlank { "(খালি সিন)" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(durText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                IconButton(onClick = onFocusPreview) { Icon(Icons.Filled.Visibility, contentDescription = "প্রিভিউ") }
                Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
            }

            if (expanded) {
                OutlinedTextField(
                    value = scene.text,
                    onValueChange = { v -> onUpdate { it.copy(text = v) } },
                    label = { Text("মূল লেখা (**শব্দ** দিলে হাইলাইট হবে)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = scene.sub,
                        onValueChange = { v -> onUpdate { it.copy(sub = v) } },
                        label = { Text("সাব-হেডিং (ঐচ্ছিক)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = scene.emoji,
                        onValueChange = { v -> onUpdate { it.copy(emoji = v) } },
                        label = { Text("ইমোজি") },
                        singleLine = true,
                        modifier = Modifier.width(88.dp)
                    )
                }
                OutlinedTextField(
                    value = scene.vt,
                    onValueChange = { v -> onUpdate { it.copy(vt = v) } },
                    label = { Text("ভয়েস ও সাবটাইটেল টেক্সট (vt)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Highlight helper + Speaker + Duration
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = {
                            val words = scene.text.trim().split(Regex("\\s+")).toMutableList()
                            if (words.isNotEmpty() && !words.last().startsWith("**")) {
                                words[words.lastIndex] = "**${words.last()}**"
                                onUpdate { it.copy(text = words.joinToString(" ")) }
                            }
                        },
                        label = { Text("**হাইলাইট**") }
                    )
                    FilterChip(
                        selected = scene.who == "M",
                        onClick = { onUpdate { it.copy(who = if (it.who == "M") "" else "M") } },
                        label = { Text("👦 M") }
                    )
                    FilterChip(
                        selected = scene.who == "F",
                        onClick = { onUpdate { it.copy(who = if (it.who == "F") "" else "F") } },
                        label = { Text("👧 F") }
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("সময়: $durText", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = scene.dur.coerceIn(1f, 15f),
                        onValueChange = { v -> onUpdate { it.copy(dur = (v * 10f).roundToInt() / 10f) } },
                        valueRange = 1f..15f,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Animation + Layout
                Text("এনিমেশন ও লেআউট:", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(StudioPresets.ANIMS) { a ->
                        FilterChip(
                            selected = scene.anim == a,
                            onClick = { onUpdate { it.copy(anim = a) } },
                            label = { Text(a) }
                        )
                    }
                }
                if (!isPro) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = scene.type.isBlank(),
                                onClick = { onUpdate { it.copy(type = "") } },
                                label = { Text("অটো") }
                            )
                        }
                        items(StudioPresets.SCENE_TYPES) { tp ->
                            FilterChip(
                                selected = scene.type == tp,
                                onClick = { onUpdate { it.copy(type = tp) } },
                                label = { Text(StudioPresets.SCENE_TYPE_LABELS[tp] ?: tp) }
                            )
                        }
                    }
                }

                // Media buttons + Scene actions
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onPickPhoto, modifier = Modifier.weight(1f)) {
                        Text("📷 গ্যালারি ছবি")
                    }
                    OutlinedButton(onClick = onOpenStockSearch, modifier = Modifier.weight(1f)) {
                        Text("🌐 স্টক ছবি")
                    }
                    if (scene.mediaUri != null) {
                        TextButton(onClick = onClearMedia) { Text("সরান") }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    item { IconButton(onClick = onMoveUp, enabled = index > 0) { Icon(Icons.Filled.ArrowUpward, "ওপরে") } }
                    item { IconButton(onClick = onMoveDown, enabled = index < total - 1) { Icon(Icons.Filled.ArrowDownward, "নিচে") } }
                    item { TextButton(onClick = onSplit) { Text("✂️ ভাগ") } }
                    if (index < total - 1) {
                        item { TextButton(onClick = onMerge) { Text("🔗 মার্জ") } }
                    }
                    item { TextButton(onClick = onDuplicate) { Text("📋 ডুপ্লিকেট") } }
                    item { IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "মুছুন") } }
                }
            }
        }
    }
}
