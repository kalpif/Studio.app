package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.ProjectEntity
import com.example.data.SeriesEntity
import com.example.model.*
import com.example.parser.TextSplitting
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DeveloperProfileDialog(onDismiss: () -> Unit, onToast: (String) -> Unit) {
    val dev = StudioPresets.DEVELOPER_PROFILE
    val ctx = LocalContext.current

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxWidth().height(155.dp)) {
                    AsyncImage(
                        model = dev.coverUrl,
                        contentDescription = "ডেভেলপার কভার",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f))
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                            .testTag("dev_close_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "বন্ধ করুন", tint = Color.White)
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = dev.photoUrl,
                            contentDescription = dev.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .border(2.5.dp, Color.White, CircleShape)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(dev.name, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(dev.role, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(dev.bio, style = MaterialTheme.typography.bodyMedium)

                    Text("দক্ষতা ও অভিজ্ঞতা", style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(dev.skills) { sk ->
                            AssistChip(onClick = {}, label = { Text(sk) })
                        }
                    }

                    Text("যোগাযোগ ও লিংক", style = MaterialTheme.typography.titleMedium)
                    dev.contacts.forEach { c ->
                        val tintColor = runCatching { Color(android.graphics.Color.parseColor(c.colorHex)) }
                            .getOrDefault(MaterialTheme.colorScheme.primary)
                        ElevatedCard(
                            onClick = {
                                runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }.onFailure { onToast("লিংক খোলা যায়নি") }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(tintColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = tintColor, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(c.label, style = MaterialTheme.typography.labelLarge)
                                    Text(c.value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (c.copyText != null) {
                                    IconButton(onClick = {
                                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText(c.label, c.copyText))
                                        onToast("${c.label} কপি হয়েছে ✅")
                                    }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "কপি করুন")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VideoWizardDialog(
    currentRatio: String,
    currentTheme: String,
    onDismiss: () -> Unit,
    onCreateFromText: (title: String, rawText: String, ratio: String, themeId: String) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("আমার নতুন ভিডিও") }
    var scriptText by remember { mutableStateOf("সফলতার প্রথম ধাপ হলো শুরু করা। প্রতিদিন একটু একটু করে এগিয়ে যান। একদিন আপনি লক্ষ্যে পৌঁছাবেনই।") }
    var ratio by remember { mutableStateOf(currentRatio) }
    var themeId by remember { mutableStateOf(currentTheme) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (step) {
                    0 -> "ধাপ ১/৩: বিষয় ও লেখা লিখুন ✍️"
                    1 -> "ধাপ ২/৩: ভিডিও সাইজ ও থিম 🎨"
                    else -> "ধাপ ৩/৩: ভিডিও প্রস্তুত 🚀"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                when (step) {
                    0 -> {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("ভিডিওর শিরোনাম") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = scriptText,
                            onValueChange = { scriptText = it },
                            label = { Text("গল্প বা স্ক্রিপ্ট (প্রতি বাক্যে ১টি সিন)") },
                            minLines = 4,
                            maxLines = 7,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    1 -> {
                        Text("স্ক্রিন সাইজ:", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(StageRatio.entries) { r ->
                                FilterChip(
                                    selected = ratio == r.code,
                                    onClick = { ratio = r.code },
                                    label = { Text(r.label) }
                                )
                            }
                        }
                        Text("থিম:", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(StudioPresets.BASE_THEMES.values.toList()) { th ->
                                val bg = Color(android.graphics.Color.parseColor(th.bg))
                                val ac = Color(android.graphics.Color.parseColor(th.ac))
                                FilterChip(
                                    selected = themeId == th.id,
                                    onClick = { themeId = th.id },
                                    label = { Text(th.name) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(bg)
                                                .border(2.dp, ac, CircleShape)
                                        )
                                    }
                                )
                            }
                        }
                    }
                    else -> {
                        Text("শিরোনাম: $title")
                        Text("সাইজ: $ratio • থিম: ${StudioPresets.BASE_THEMES[themeId]?.name ?: themeId}")
                        Text("বাক্য বিভাজন: স্বয়ংক্রিয়ভাবে সুন্দর সিন তৈরি হবে।")
                    }
                }
            }
        },
        confirmButton = {
            if (step < 2) {
                Button(onClick = { step++ }, modifier = Modifier.testTag("wizard_next_btn")) {
                    Text("পরবর্তী →")
                }
            } else {
                Button(
                    onClick = { onCreateFromText(title, scriptText, ratio, themeId) },
                    modifier = Modifier.testTag("wizard_finish_btn")
                ) {
                    Text("ভিডিও তৈরি করুন 🎬")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (step > 0) step-- else onDismiss() }) {
                Text(if (step > 0) "← পেছনে" else "বাতিল")
            }
        }
    )
}

@Composable
fun SaveSlotsDialog(
    slots: List<ProjectEntity>,
    currentTitle: String,
    onDismiss: () -> Unit,
    onSaveSlot: (String) -> Unit,
    onLoadSlot: (String) -> Unit,
    onDeleteSlot: (Long) -> Unit
) {
    var slotName by remember { mutableStateOf(currentTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("💾 প্রজেক্ট স্লট ও সেভ তালিকা") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(max = 380.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = slotName,
                        onValueChange = { slotName = it },
                        label = { Text("স্লটের নাম") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onSaveSlot(slotName) }, modifier = Modifier.testTag("slot_save_btn")) {
                        Text("সেভ")
                    }
                }
                HorizontalDivider()
                if (slots.isEmpty()) {
                    Text("এখনো কোনো প্রজেক্ট স্লটে সেভ করা হয়নি।", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(slots, key = { it.id }) { s ->
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).clickable { onLoadSlot(s.jsonContent) }) {
                                        Text(s.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${s.sceneCount} সিন • ${s.ratio}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { onLoadSlot(s.jsonContent) }) { Text("লোড") }
                                    IconButton(onClick = { onDeleteSlot(s.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "মুছুন")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("বন্ধ করুন") } }
    )
}

@Composable
fun LogoAndContactDialog(
    brandName: String,
    onDismiss: () -> Unit,
    onAddLogoIntroOutro: (String, Boolean, Boolean) -> Unit,
    onAddContactBox: (String, String, String) -> Unit
) {
    var logoText by remember { mutableStateOf(brandName.ifBlank { "BanglaMotion" }) }
    var intro by remember { mutableStateOf(true) }
    var outro by remember { mutableStateOf(true) }
    var phone by remember { mutableStateOf("০১৭০০-০০০০০০") }
    var social by remember { mutableStateOf("@BanglaMotion") }
    var website by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🎬 লোগো ইন্ট্রো/আউট্রো ও কন্টাক্ট বক্স") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = logoText, onValueChange = { logoText = it }, label = { Text("ব্র্যান্ড / চ্যানেল নাম") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = intro, onCheckedChange = { intro = it })
                    Text("ইন্ট্রো সিন", modifier = Modifier.weight(1f))
                    Checkbox(checked = outro, onCheckedChange = { outro = it })
                    Text("আউট্রো সিন", modifier = Modifier.weight(1f))
                }
                Button(
                    onClick = { onAddLogoIntroOutro(logoText, intro, outro); onDismiss() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("➕ লোগো ইন্ট্রো/আউট্রো যুক্ত করুন") }

                HorizontalDivider()
                Text("যোগাযোগ কার্ড সিন:", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("ফোন / WhatsApp") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = social, onValueChange = { social = it }, label = { Text("Facebook / YouTube হ্যান্ডেল") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = website, onValueChange = { website = it }, label = { Text("ওয়েবসাইট (ঐচ্ছিক)") }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = { onAddContactBox(phone, social, website); onDismiss() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("📞 কন্টাক্ট বক্স সিন যুক্ত করুন") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("বন্ধ করুন") } }
    )
}

@Composable
fun SeriesCreatorDialog(
    seriesList: List<SeriesEntity>,
    onDismiss: () -> Unit,
    onSaveSeries: (SeriesEntity) -> Unit,
    onApplySeries: (SeriesEntity, Int) -> Unit,
    onDeleteSeries: (Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var ratio by remember { mutableStateOf("9:16") }
    var theme by remember { mutableStateOf("dark") }
    var epNum by remember { mutableIntStateOf(1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("📺 চ্যানেল / সিরিজ ক্রিয়েটর") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState()).heightIn(max = 420.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("সিরিজ বা চ্যানেলের নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = handle, onValueChange = { handle = it }, label = { Text("@হ্যান্ডেল (ওয়াটারমার্ক)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("9:16", "16:9", "1:1").forEach { r ->
                        FilterChip(selected = ratio == r, onClick = { ratio = r }, label = { Text(r) })
                    }
                }
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onSaveSeries(SeriesEntity(channelName = name.trim(), handle = handle.trim(), theme = theme, font = "Hind Siliguri", ratio = ratio))
                            name = ""
                            handle = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("➕ নতুন সিরিজ সংরক্ষণ করুন") }

                if (seriesList.isNotEmpty()) {
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("পর্ব নং:", style = MaterialTheme.typography.labelLarge)
                        IconButton(onClick = { if (epNum > 1) epNum-- }) { Icon(Icons.Filled.Remove, null) }
                        Text(TextSplitting.toBanglaDigits(epNum.toString()), style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { epNum++ }) { Icon(Icons.Filled.Add, null) }
                    }
                    seriesList.forEach { s ->
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.channelName, style = MaterialTheme.typography.titleMedium)
                                    Text("${s.handle} • ${s.ratio}", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = { onApplySeries(s, epNum); onDismiss() }) { Text("প্রয়োগ") }
                                IconButton(onClick = { onDeleteSeries(s.id) }) { Icon(Icons.Filled.Delete, contentDescription = "মুছুন") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("বন্ধ করুন") } }
    )
}

@Composable
fun TeleprompterDialog(project: MotionProject, onDismiss: () -> Unit) {
    val fullScript = remember(project) { TextSplitting.extractVoiceText(project, "para", stripEmoji = false) }
    var scrolling by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    val scroll = rememberScrollState()

    LaunchedEffect(scrolling, speed) {
        while (scrolling) {
            delay(35L)
            val next = (scroll.value + (2.5f * speed).toInt()).coerceAtMost(scroll.maxValue)
            scroll.scrollTo(next)
            if (next >= scroll.maxValue) scrolling = false
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0A0D18)) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("📜 টেলিপ্রম্পটার", color = Color.White, style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "বন্ধ", tint = Color.White) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { scrolling = !scrolling }) {
                        Icon(if (scrolling) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (scrolling) "বিরতি" else "অটো স্ক্রল")
                    }
                    Text("গতি: ${String.format("%.1fx", speed)}", color = Color.White)
                    Slider(value = speed, onValueChange = { speed = it }, valueRange = 0.4f..2.5f, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scroll)
                        .padding(vertical = 24.dp, horizontal = 8.dp)
                ) {
                    Text(
                        text = fullScript.ifBlank { "কোনো স্ক্রিপ্ট লেখা নেই।" },
                        color = Color(0xFFF9FAFB),
                        style = MaterialTheme.typography.headlineSmall,
                        lineHeight = MaterialTheme.typography.headlineSmall.lineHeight * 1.45f
                    )
                }
            }
        }
    }
}

@Composable
fun RenderHistoryDialog(
    files: List<File>,
    onDismiss: () -> Unit,
    onShare: (File) -> Unit,
    onRefresh: () -> Unit
) {
    LaunchedEffect(Unit) { onRefresh() }
    val fmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🎞️ এক্সপোর্ট ও রেন্ডার হিস্ট্রি") },
        text = {
            if (files.isEmpty()) {
                Text("এখনো কোনো MP4/PNG/SRT/JSON এক্সপোর্ট করা হয়নি।", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(files, key = { it.absolutePath }) { f ->
                        val sizeKb = (f.length() / 1024L).coerceAtLeast(1L)
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(f.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${sizeKb} KB • ${fmt.format(Date(f.lastModified()))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onShare(f) }) {
                                    Icon(Icons.Filled.Share, contentDescription = "শেয়ার করুন")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("বন্ধ করুন") } }
    )
}
