package com.example.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import com.example.model.StageRatio
import com.example.model.StudioPresets
import com.example.parser.PromptBuilder
import com.example.viewmodel.StudioViewModel
import kotlin.math.roundToInt

@Composable
fun PromptAndImportScreen(
    vm: StudioViewModel,
    initialTab: Int = 0,
    onImportedSuccess: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("✍️ স্ক্রিপ্ট ও প্রম্পট") },
                modifier = Modifier.testTag("tab_prompt_gen")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("🧩 JSON / SRT ইমপোর্ট") },
                modifier = Modifier.testTag("tab_json_import")
            )
        }

        if (selectedTab == 0) {
            PromptGeneratorTab(vm = vm, onGoToImport = { selectedTab = 1 })
        } else {
            JsonImportTab(vm = vm, onImportedSuccess = onImportedSuccess)
        }
    }
}

@Composable
private fun PromptGeneratorTab(vm: StudioViewModel, onGoToImport: () -> Unit) {
    val cfg by vm.promptConfig.collectAsState()
    val promptText by vm.generatedPrompt.collectAsState()
    val ctx = LocalContext.current
    var selectedGroupIndex by remember { mutableIntStateOf(0) }
    var improvePromptText by remember { mutableStateOf<String?>(null) }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                vm.updatePromptConfig { it.copy(topic = if (it.topic.isBlank()) spoken else "${it.topic} $spoken") }
                vm.toast("🎙️ ভয়েস টেক্সট যুক্ত হয়েছে!")
            }
        }
    }

    fun copyToClipboard(label: String, txt: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, txt))
        vm.toast("📋 $label কপি হয়েছে!")
    }

    fun openExternalAi(url: String, txt: String) {
        copyToClipboard("AI প্রম্পট", txt)
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { vm.toast("ব্রাউজার খোলা যায়নি") }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("১. কী থেকে ভিডিও বানাবেন?", style = MaterialTheme.typography.titleMedium)
            val sources = listOf(
                "topic" to "💡 বিষয়",
                "text" to "✍️ নিজের লেখা",
                "article" to "📰 আর্টিকেল",
                "project" to "🎬 বর্তমান প্রজেক্ট",
                "template" to "📑 টেমপ্লেট"
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sources) { (id, label) ->
                    FilterChip(
                        selected = cfg.sourceMode == id,
                        onClick = { vm.updatePromptConfig { it.copy(sourceMode = id) } },
                        label = { Text(label) }
                    )
                }
            }

            // Topic + Voice Dictation
            val catHint = StudioPresets.CATEGORY_HINT_MAP[cfg.category]
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = cfg.topic,
                    onValueChange = { v -> vm.updatePromptConfig { it.copy(topic = v) } },
                    label = { Text("ভিডিওর মূল বিষয়") },
                    placeholder = { Text(catHint?.placeholder ?: "যেমন: প্রতিদিন সকালে হাঁটার উপকারিতা") },
                    modifier = Modifier.weight(1f).testTag("prompt_topic_input")
                )
                FilledTonalIconButton(
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "বাংলায় বলুন...")
                        }
                        runCatching { speechLauncher.launch(intent) }
                            .onFailure { vm.toast("এই ডিভাইসে ভয়েস টাইপিং অনুপলব্ধ") }
                    },
                    modifier = Modifier.testTag("voice_dictation_btn")
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = "মুখে বলে লিখুন")
                }
            }

            if (cfg.sourceMode == "text" || cfg.sourceMode == "article") {
                OutlinedTextField(
                    value = cfg.sourceText,
                    onValueChange = { v -> vm.updatePromptConfig { it.copy(sourceText = v) } },
                    label = { Text(if (cfg.sourceMode == "article") "আর্টিকেল/ব্লগ পেস্ট করুন" else "আপনার স্ক্রিপ্ট লিখুন") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Category Groups (60+ categories)
            Text("২. ক্যাটাগরি বেছে নিন (৬০+ ক্যাটাগরি)", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StudioPresets.CATEGORY_GROUPS.indices.toList()) { gIdx ->
                    val g = StudioPresets.CATEGORY_GROUPS[gIdx]
                    FilterChip(
                        selected = selectedGroupIndex == gIdx,
                        onClick = { selectedGroupIndex = gIdx },
                        label = { Text(g.title) }
                    )
                }
            }
            val groupItems = StudioPresets.CATEGORY_GROUPS.getOrNull(selectedGroupIndex)?.items ?: emptyList()
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(groupItems) { item ->
                    FilterChip(
                        selected = cfg.category == item.name,
                        onClick = { vm.updatePromptConfig { it.copy(category = item.name) } },
                        label = { Text(item.name) }
                    )
                }
            }
            if (catHint != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "💡 পরামর্শ: ${catHint.hint}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Ratio + Scene Count + Mode
            Text("৩. ভিডিও সাইজ, সিন সংখ্যা ও AI মোড", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StageRatio.entries) { r ->
                    FilterChip(
                        selected = cfg.ratio == r.code,
                        onClick = { vm.updatePromptConfig { it.copy(ratio = r.code) } },
                        label = { Text(r.label) }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("সিন সংখ্যা: ${cfg.sceneCount} টি", style = MaterialTheme.typography.labelLarge)
                if (cfg.sceneCount > 25) {
                    AssistChip(onClick = {}, label = { Text("স্বয়ংক্রিয় মাল্টি-পার্ট চাংক") })
                }
            }
            Slider(
                value = cfg.sceneCount.toFloat(),
                onValueChange = { v -> vm.updatePromptConfig { it.copy(sceneCount = v.roundToInt().coerceIn(5, 150)) } },
                valueRange = 5f..150f
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = cfg.aiMode == "pro",
                    onClick = { vm.updatePromptConfig { it.copy(aiMode = "pro") } },
                    label = { Text("✨ Spec-4 Pro (ক্যারেক্টার ও ভিজ্যুয়াল)") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = cfg.aiMode == "classic",
                    onClick = { vm.updatePromptConfig { it.copy(aiMode = "classic") } },
                    label = { Text("📝 Classic (কাইনেটিক টেক্সট)") },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = cfg.tone,
                    onValueChange = { v -> vm.updatePromptConfig { it.copy(tone = v) } },
                    label = { Text("টোন / ধরন") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = cfg.ctaText,
                    onValueChange = { v -> vm.updatePromptConfig { it.copy(ctaText = v) } },
                    label = { Text("শেষ CTA") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            if (cfg.sceneCount > 25) {
                val partCount = (cfg.sceneCount + 24) / 25
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                    Text(
                        "📦 ${cfg.sceneCount} সিনের জন্য ${partCount}টি অংশে AI-কে প্রশ্ন করুন, তারপর 'ইমপোর্ট' ট্যাবে প্রতিটি অংশ 'অ্যাপেন্ড' করুন।",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // Output Prompt Box
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("তৈরি হওয়া প্রম্পট", style = MaterialTheme.typography.titleMedium)
                        FilledTonalButton(
                            onClick = { copyToClipboard("স্ক্রিপ্ট প্রম্পট", promptText) },
                            modifier = Modifier.testTag("copy_prompt_btn")
                        ) {
                            Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("কপি করুন")
                        }
                    }
                    Text(
                        text = promptText,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 12
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { openExternalAi("https://claude.ai/new", promptText) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Claude") }
                        Button(
                            onClick = { openExternalAi("https://chatgpt.com/", promptText) },
                            modifier = Modifier.weight(1f)
                        ) { Text("ChatGPT") }
                        Button(
                            onClick = { openExternalAi("https://gemini.google.com/app", promptText) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Gemini") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onGoToImport,
                            modifier = Modifier.weight(1f)
                        ) { Text("JSON পেস্ট করতে যান →") }
                        OutlinedButton(
                            onClick = { improvePromptText = vm.createImprovePrompt() },
                            modifier = Modifier.weight(1f)
                        ) { Text("✨ ইম্প্রুভ প্রম্পট") }
                    }
                }
            }
        }
    }

    if (improvePromptText != null) {
        AlertDialog(
            onDismissRequest = { improvePromptText = null },
            title = { Text("✨ বর্তমান প্রজেক্ট ইম্প্রুভ প্রম্পট") },
            text = {
                Text(improvePromptText ?: "", maxLines = 14)
            },
            confirmButton = {
                Button(onClick = {
                    copyToClipboard("Improve Prompt", improvePromptText ?: "")
                    improvePromptText = null
                }) { Text("কপি করুন") }
            },
            dismissButton = {
                TextButton(onClick = { improvePromptText = null }) { Text("বন্ধ") }
            }
        )
    }
}

@Composable
private fun JsonImportTab(vm: StudioViewModel, onImportedSuccess: () -> Unit) {
    var inputText by remember { mutableStateOf("") }
    var autoPro by remember { mutableStateOf(true) }
    val ctx = LocalContext.current

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val txt = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                inputText = txt
                vm.toast("ফাইল লোড হয়েছে, এখন 'প্রজেক্ট লোড করুন' চাপুন")
            }.onFailure { vm.toast("⚠️ ফাইল পড়া যায়নি") }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Claude, ChatGPT বা Gemini থেকে পাওয়া JSON, SRT সাবটাইটেল অথবা সরাসরি বাংলা লেখা এখানে পেস্ট করুন:",
                style = MaterialTheme.typography.bodyLarge
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    modifier = Modifier.weight(1f).testTag("import_file_btn")
                ) {
                    Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ফাইল (.json/.srt)")
                }
                OutlinedButton(
                    onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = cm.primaryClip?.getItemAt(0)?.text?.toString()
                        if (!clip.isNullOrBlank()) inputText = clip else vm.toast("ক্লিপবোর্ড খালি")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.ContentPaste, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("পেস্ট করুন")
                }
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text("JSON / SRT / বাংলা স্ক্রিপ্ট") },
                placeholder = { Text("{\"title\":\"...\",\"scenes\":[...]}") },
                minLines = 9,
                maxLines = 15,
                modifier = Modifier.fillMaxWidth().testTag("json_import_input")
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = autoPro, onCheckedChange = { autoPro = it })
                Spacer(Modifier.width(10.dp))
                Text("✨ স্বয়ংক্রিয়ভাবে Pro চরিত্র ও ভিজ্যুয়াল (Spec-4) যোগ করুন")
            }

            Button(
                onClick = {
                    if (vm.importTextOrJsonOrSrt(inputText, autoConvertPro = autoPro)) {
                        onImportedSuccess()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("load_project_btn")
            ) {
                Icon(Icons.Filled.MovieCreation, null)
                Spacer(Modifier.width(8.dp))
                Text("🎬 প্রজেক্ট লোড করুন ও প্রিভিউ দেখুন")
            }

            OutlinedButton(
                onClick = {
                    if (vm.appendJsonChunk(inputText)) {
                        inputText = ""
                        onImportedSuccess()
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("append_chunk_btn")
            ) {
                Icon(Icons.Filled.PlaylistAdd, null)
                Spacer(Modifier.width(8.dp))
                Text("➕ বর্তমান প্রজেক্টের শেষে যোগ করুন (Append Chunk)")
            }
        }
    }
}
