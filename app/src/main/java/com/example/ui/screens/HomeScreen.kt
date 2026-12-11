package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.MotionProject
import com.example.parser.TextSplitting
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioGold
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun HomeScreen(
    vm: StudioViewModel,
    project: MotionProject,
    studioDark: Boolean,
    simpleMode: Boolean,
    onNavigateProject: (initialTab: Int) -> Unit,
    onNavigateEditor: () -> Unit,
    onNavigateTemplates: (initialTab: Int) -> Unit,
    onNavigatePreview: () -> Unit,
    onOpenWizard: () -> Unit,
    onOpenSlots: () -> Unit,
    onOpenSeries: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDeveloper: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = vm.exportFullBackupJson()
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    vm.toast("✅ সম্পূর্ণ স্টুডিও ব্যাকআপ সেভ হয়েছে!")
                }.onFailure { vm.toast("⚠️ ব্যাকআপ সেভ করা যায়নি") }
            }
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val raw = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                    if (raw.isNotBlank()) vm.restoreFullBackupJson(raw)
                }.onFailure { vm.toast("⚠️ ফাইল পড়া যায়নি") }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Studio Hero Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF1E1B4B),
                                    Color(0xFF31102F),
                                    Color(0xFF7C2D12)
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Bangla Motion Studio 2.0",
                                    color = StudioGold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    "বাংলা মোশন ভিডিও স্টুডিও 🎬",
                                    color = Color.White,
                                    style = MaterialTheme.typography.headlineSmall
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilledTonalIconButton(
                                    onClick = { vm.toggleStudioDark() },
                                    modifier = Modifier.testTag("toggle_studio_theme_btn")
                                ) {
                                    Icon(
                                        if (studioDark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                        contentDescription = "থিম বদলান"
                                    )
                                }
                            }
                        }

                        Text(
                            "স্ক্রিপ্ট, AI প্রম্পট, ২৪+ এনিমেটেড ক্যারেক্টার, অডিও সিঙ্ক ও সরাসরি MP4 ভিডিও — সব এক জায়গায়।",
                            color = Color.White.copy(alpha = 0.88f),
                            style = MaterialTheme.typography.bodyMedium
                        )

                        // Simple vs Pro Studio Mode Toggle
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !simpleMode,
                                onClick = { vm.setSimpleMode(false) },
                                label = { Text("প্রো মোড") },
                                leadingIcon = { Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(16.dp)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudioAccent,
                                    selectedLabelColor = Color.White,
                                    labelColor = Color.White
                                ),
                                modifier = Modifier.testTag("mode_pro_chip")
                            )
                            FilterChip(
                                selected = simpleMode,
                                onClick = { vm.setSimpleMode(true) },
                                label = { Text("সহজ মোড") },
                                leadingIcon = { Icon(Icons.Filled.Bolt, null, modifier = Modifier.size(16.dp)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudioGold,
                                    selectedLabelColor = Color.Black,
                                    labelColor = Color.White
                                ),
                                modifier = Modifier.testTag("mode_simple_chip")
                            )
                        }
                    }
                }
            }

            // Primary Creation Flows
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PrimaryFlowCard(
                    title = "✍️ লেখা থেকে ভিডিও",
                    subtitle = "AI প্রম্পট তৈরি করুন বা স্ক্রিপ্ট লিখুন",
                    icon = Icons.Filled.EditNote,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = { onNavigateProject(0) },
                    modifier = Modifier.weight(1f).testTag("home_text_to_video_btn")
                )
                PrimaryFlowCard(
                    title = "🧩 JSON থেকে ভিডিও",
                    subtitle = "Claude/GPT JSON বা SRT পেস্ট করুন",
                    icon = Icons.Filled.Code,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = { onNavigateProject(1) },
                    modifier = Modifier.weight(1f).testTag("home_json_to_video_btn")
                )
            }

            // Current Project Continue Card
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("চলমান প্রজেক্ট", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(
                                project.title.ifBlank { "নতুন ভিডিও" },
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val durStr = String.format(Locale.US, "%.1f", project.totalDurationSec)
                            Text(
                                "${TextSplitting.toBanglaDigits(project.scenes.size.toString())} সিন • ${project.ratio} • ${durStr}s • ${if (project.isPro) "Spec-4 Pro" else "Classic"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = onNavigatePreview,
                            modifier = Modifier.testTag("home_continue_preview_btn")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("প্রিভিউ")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onNavigateEditor,
                            modifier = Modifier.weight(1f).testTag("home_open_editor_btn")
                        ) {
                            Icon(Icons.Filled.Tune, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("সিন এডিটর")
                        }
                        OutlinedButton(
                            onClick = onOpenWizard,
                            modifier = Modifier.weight(1f).testTag("home_open_wizard_btn")
                        ) {
                            Icon(Icons.Filled.AutoFixHigh, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("উইজার্ড")
                        }
                    }
                }
            }

            // Studio Shortcuts Grid
            Text("স্টুডিও টুলস ও গ্যালারি", style = MaterialTheme.typography.titleMedium)

            val shortcuts = buildList {
                add(Triple("🎨 লুক ও ব্র্যান্ড", "থিম, ১০ ফন্ট ও ব্র্যান্ড কিট", Icons.Filled.Palette to { onNavigateTemplates(0) }))
                add(Triple("📑 ১০০+ টেমপ্লেট", "Motion 100 ও Design 100", Icons.Filled.DashboardCustomize to { onNavigateTemplates(1) }))
                add(Triple("💾 প্রজেক্ট স্লট", "একাধিক প্রজেক্ট সংরক্ষণ", Icons.Filled.Save to onOpenSlots))
                add(Triple("🎞️ রেন্ডার হিস্ট্রি", "MP4/PNG/SRT/JSON তালিকা", Icons.Filled.History to onOpenHistory))
                if (!simpleMode) {
                    add(Triple("📺 সিরিজ ক্রিয়েটর", "চ্যানেল প্লেলিস্ট ও ব্র্যান্ডিং", Icons.Filled.LiveTv to onOpenSeries))
                    add(Triple("📤 ব্যাকআপ / রিস্টোর", "পুরো স্টুডিও .json এক্সপোর্ট", Icons.Filled.Backup to {
                        backupExportLauncher.launch("bangla_motion_backup.json")
                    }))
                }
            }

            shortcuts.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { (title, sub, pairAction) ->
                        val (icon, action) = pairAction
                        OutlinedCard(
                            onClick = action,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            // Restore Backup button
            if (!simpleMode) {
                OutlinedButton(
                    onClick = { backupRestoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    modifier = Modifier.fillMaxWidth().testTag("home_restore_backup_btn")
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("📥 পুরোনো ব্যাকআপ ফাইল (.json) থেকে রিস্টোর করুন")
                }
            }

            // Developer Profile Footer Card
            ElevatedCard(
                onClick = onOpenDeveloper,
                modifier = Modifier.fillMaxWidth().testTag("home_developer_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("AR", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ডেভেলপার: ABU RAIHAN", style = MaterialTheme.typography.titleMedium)
                        Text("যোগাযোগ, WhatsApp, Telegram ও আরও অ্যাপ দেখুন", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = "প্রোফাইল দেখুন")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PrimaryFlowCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium.copy(color = contentColor.copy(alpha = 0.85f)), maxLines = 2)
        }
    }
}
