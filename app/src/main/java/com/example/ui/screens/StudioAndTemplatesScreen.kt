package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.parser.TextSplitting
import com.example.ui.theme.composeFontFamily
import com.example.viewmodel.StudioViewModel
import java.util.Locale

@Composable
fun StudioAndTemplatesScreen(
    vm: StudioViewModel,
    project: MotionProject,
    initialTab: Int = 0,
    onAppliedGoPreview: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("🎨 লুক ও ব্র্যান্ড") },
                modifier = Modifier.testTag("tab_look_brand")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("📑 টেমপ্লেট (১০০+)") },
                modifier = Modifier.testTag("tab_templates_100")
            )
        }

        if (selectedTab == 0) {
            LookAndBrandTab(vm = vm, project = project)
        } else {
            TemplatesCatalogTab(vm = vm, onAppliedGoPreview = onAppliedGoPreview)
        }
    }
}

@Composable
private fun LookAndBrandTab(vm: StudioViewModel, project: MotionProject) {
    val brandKit by vm.brandKit.collectAsState()
    val customLooks by vm.customLooks.collectAsState()
    var lookCat by remember { mutableStateOf("সব") }
    var showCreateLook by remember { mutableStateOf(false) }
    var showImportLook by remember { mutableStateOf(false) }

    var editBrand by remember(brandKit) { mutableStateOf(brandKit) }
    val logoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            editBrand = editBrand.copy(logoUri = uri.toString())
            vm.saveBrandKit(editBrand)
            vm.applyBrandKitToProject(editBrand)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Auto-Magic Style
        item {
            ElevatedCard(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🪄 অটো-ম্যাজিক স্টাইল", style = MaterialTheme.typography.titleLarge)
                    Text("আপনার ভিডিওর লেখা ও মুড বিশ্লেষণ করে সেরা থিম, এনিমেশন ও ট্রানজিশন এক ক্লিকে প্রয়োগ করে।", style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = { vm.autoMagicStyle() },
                        modifier = Modifier.fillMaxWidth().testTag("auto_magic_style_btn")
                    ) {
                        Text("🪄 অটো স্টাইল ও ট্রানজিশন প্রয়োগ করুন")
                    }
                }
            }
        }

        // Brand Kit
        item {
            val contrast = remember(editBrand.bgColor, editBrand.inkColor) {
                TextSplitting.contrastRatio(editBrand.bgColor, editBrand.inkColor)
            }
            ElevatedCard(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("🏷️ আমার ব্র্যান্ড কিট", style = MaterialTheme.typography.titleMedium)
                        AssistChip(
                            onClick = {},
                            label = { Text("কনট্রাস্ট ${String.format(Locale.US, "%.1f", contrast)}:1 ${if (contrast >= 4.5) "✓" else "⚠"}") }
                        )
                    }
                    OutlinedTextField(
                        value = editBrand.name,
                        onValueChange = { editBrand = editBrand.copy(name = it) },
                        label = { Text("ব্র্যান্ড বা চ্যানেলের নাম") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = editBrand.bgColor, onValueChange = { editBrand = editBrand.copy(bgColor = it) }, label = { Text("BG") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = editBrand.inkColor, onValueChange = { editBrand = editBrand.copy(inkColor = it) }, label = { Text("Ink") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = editBrand.accentColor, onValueChange = { editBrand = editBrand.copy(accentColor = it) }, label = { Text("Accent") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = {
                            logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }, modifier = Modifier.weight(1f)) {
                            Text(if (editBrand.logoUri != null) "🖼️ লোগো ✓" else "🖼️ লোগো যোগ")
                        }
                        FilledTonalButton(onClick = { vm.saveBrandKit(editBrand) }, modifier = Modifier.weight(1f)) {
                            Text("সেভ")
                        }
                        Button(onClick = { vm.applyBrandKitToProject(editBrand) }, modifier = Modifier.weight(1f)) {
                            Text("প্রয়োগ")
                        }
                    }
                }
            }
        }

        // 10 Bengali Google Fonts
        item {
            ElevatedCard(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🔤 বাংলা ফন্ট (১০টি স্টাইল)", style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(StudioPresets.FONT_NAMES) { fname ->
                            FilterChip(
                                selected = project.font == fname,
                                onClick = { vm.applyFont(fname) },
                                label = { Text("বাংলা — $fname", fontFamily = composeFontFamily(fname)) }
                            )
                        }
                    }
                }
            }
        }

        // Look Gallery + Custom Looks
        item {
            val allLooks = StudioPresets.BASE_LOOKS + customLooks
            val filtered = if (lookCat == "সব") allLooks else allLooks.filter { it.cat == lookCat }
            ElevatedCard(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("🎭 লুক গ্যালারি", style = MaterialTheme.typography.titleMedium)
                        Row {
                            TextButton(onClick = { showImportLook = true }) { Text(".bmlook") }
                            TextButton(onClick = { showCreateLook = true }) { Text("+ নতুন লুক") }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("সব", "ডার্ক", "লাইট", "Product", "Brand", "গল্প", "নিজের")) { c ->
                            FilterChip(selected = lookCat == c, onClick = { lookCat = c }, label = { Text(c) })
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filtered, key = { it.id }) { lk ->
                            val bg = runCatching { Color(android.graphics.Color.parseColor(lk.colors.bg)) }.getOrDefault(Color.Black)
                            val ac = runCatching { Color(android.graphics.Color.parseColor(lk.colors.accent)) }.getOrDefault(Color.Yellow)
                            val ink = runCatching { Color(android.graphics.Color.parseColor(lk.colors.ink)) }.getOrDefault(Color.White)
                            OutlinedCard(
                                onClick = { vm.applyLookPreset(lk) },
                                modifier = Modifier.width(140.dp)
                            ) {
                                Column(
                                    modifier = Modifier.background(bg).padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(lk.name, color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                    Text(lk.subStyle.uppercase(), color = ac, style = MaterialTheme.typography.labelSmall)
                                    if (lk.isCustom) {
                                        TextButton(onClick = { vm.deleteCustomLook(lk.id) }) { Text("মুছুন", color = ac) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 19 Base Themes & Text FX
        item {
            ElevatedCard(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🎨 বেস থিম ও টেক্সট এফেক্ট", style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(StudioPresets.BASE_THEMES.values.toList()) { th ->
                            val bg = Color(android.graphics.Color.parseColor(th.bg))
                            val ac = Color(android.graphics.Color.parseColor(th.ac))
                            FilterChip(
                                selected = project.theme == th.id,
                                onClick = { vm.applyTheme(th.id) },
                                label = { Text(th.name) },
                                leadingIcon = {
                                    Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(bg).border(2.dp, ac, CircleShape))
                                }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("none" to "সাধারণ", "shadow" to "শ্যাডো", "glow" to "গ্লো", "outline" to "আউটলাইন").forEach { (fx, lbl) ->
                            FilterChip(
                                selected = project.tfx == fx,
                                onClick = { vm.updateProjectMeta { it.copy(tfx = fx) } },
                                label = { Text(lbl) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateLook) {
        var name by remember { mutableStateOf("আমার কাস্টম লুক") }
        var subSt by remember { mutableStateOf(project.substyle) }
        AlertDialog(
            onDismissRequest = { showCreateLook = false },
            title = { Text("✨ বর্তমান রঙ থেকে নতুন লুক সেভ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("লুকের নাম") })
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(StudioPresets.SUBTITLE_STYLES) { (id, lbl) ->
                            FilterChip(selected = subSt == id, onClick = { subSt = id }, label = { Text(lbl) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.saveCustomLook(name, subSt, project.colors)
                    showCreateLook = false
                }) { Text("সংরক্ষণ করুন") }
            },
            dismissButton = { TextButton(onClick = { showCreateLook = false }) { Text("বাতিল") } }
        )
    }

    if (showImportLook) {
        var raw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportLook = false },
            title = { Text("📥 .bmlook JSON ইমপোর্ট") },
            text = {
                OutlinedTextField(value = raw, onValueChange = { raw = it }, label = { Text(".bmlook JSON পেস্ট করুন") }, minLines = 5)
            },
            confirmButton = {
                Button(onClick = {
                    vm.importLookBmlookJson(raw)
                    showImportLook = false
                }) { Text("ইমপোর্ট") }
            },
            dismissButton = { TextButton(onClick = { showImportLook = false }) { Text("বাতিল") } }
        )
    }
}

@Composable
private fun TemplatesCatalogTab(vm: StudioViewModel, onAppliedGoPreview: () -> Unit) {
    val customTemplates by vm.customTemplates.collectAsState()
    var section by remember { mutableIntStateOf(0) } // 0: Ready Templates, 1: Motion 100, 2: Design 100
    var catFilter by remember { mutableIntStateOf(-1) }
    var showSaveCustom by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = section == 0, onClick = { section = 0 }, label = { Text("📑 প্রস্তুত (${StudioPresets.BUILTIN_TEMPLATES.size + customTemplates.size})") })
                    FilterChip(selected = section == 1, onClick = { section = 1; catFilter = -1 }, label = { Text("🎞️ মোশন ১০০") })
                    FilterChip(selected = section == 2, onClick = { section = 2; catFilter = -1 }, label = { Text("🎨 ডিজাইন ১০০") })
                }
                OutlinedButton(onClick = { showSaveCustom = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.BookmarkAdd, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("বর্তমান প্রজেক্ট টেমপ্লেট হিসেবে সেভ করুন")
                }
            }
        }

        when (section) {
            0 -> {
                val all = customTemplates + StudioPresets.BUILTIN_TEMPLATES
                items(all, key = { it.id }) { tpl ->
                    ElevatedCard(
                        onClick = {
                            vm.applyBuiltInTemplate(tpl)
                            onAppliedGoPreview()
                        },
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(tpl.emoji, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tpl.name, style = MaterialTheme.typography.titleMedium)
                                Text("${tpl.cat} • ${tpl.scenes.size} সিন • ${tpl.ratio}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (tpl.isCustom) {
                                IconButton(onClick = { vm.deleteCustomTemplate(tpl.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "মুছুন")
                                }
                            } else {
                                FilledTonalButton(onClick = {
                                    vm.applyBuiltInTemplate(tpl)
                                    onAppliedGoPreview()
                                }) { Text("ব্যবহার") }
                            }
                        }
                    }
                }
            }
            1 -> {
                item {
                    LazyRow(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(selected = catFilter == -1, onClick = { catFilter = -1 }, label = { Text("সব (১০০)") }) }
                        items(StudioPresets.MT_GROUPS.indices.toList()) { idx ->
                            FilterChip(selected = catFilter == idx, onClick = { catFilter = idx }, label = { Text(StudioPresets.MT_GROUPS[idx]) })
                        }
                    }
                }
                val list = StudioPresets.MOTION_TEMPLATES_100.filter { catFilter == -1 || it.catIndex == catFilter }
                items(list, key = { it.id }) { mt ->
                    val bg = Color(android.graphics.Color.parseColor(mt.theme.bg))
                    val ac = Color(android.graphics.Color.parseColor(mt.theme.ac))
                    OutlinedCard(
                        onClick = { vm.applyMotionTemplate100(mt); onAppliedGoPreview() },
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(bg).border(2.dp, ac, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                                Text(mt.emoji)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("#${mt.id} ${mt.name}", style = MaterialTheme.typography.titleMedium)
                                Text("${mt.theme.name} • ${mt.font} • ${mt.trans}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { vm.applyMotionTemplate100(mt); onAppliedGoPreview() }) { Text("প্রয়োগ") }
                        }
                    }
                }
            }
            else -> {
                item {
                    val dsCats = remember { StudioPresets.DESIGN_PRESETS_100.map { it.catIndex to it.cat }.distinct() }
                    LazyRow(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(selected = catFilter == -1, onClick = { catFilter = -1 }, label = { Text("সব (১০০)") }) }
                        items(dsCats) { (idx, name) ->
                            FilterChip(selected = catFilter == idx, onClick = { catFilter = idx }, label = { Text(name) })
                        }
                    }
                }
                val list = StudioPresets.DESIGN_PRESETS_100.filter { catFilter == -1 || it.catIndex == catFilter }
                items(list, key = { it.id }) { ds ->
                    val th = StudioPresets.ALL_THEMES[ds.themeId] ?: StudioPresets.BASE_THEMES.getValue("warm")
                    val bg = Color(android.graphics.Color.parseColor(th.bg))
                    val ac = Color(android.graphics.Color.parseColor(th.ac))
                    OutlinedCard(
                        onClick = { vm.applyDesignPreset100(ds); onAppliedGoPreview() },
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(bg).border(2.dp, ac, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                                Text(ds.emoji)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("#${ds.id} ${ds.name}", style = MaterialTheme.typography.titleMedium)
                                Text("${ds.cat} • ${th.name} • ${ds.font}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { vm.applyDesignPreset100(ds); onAppliedGoPreview() }) { Text("প্রয়োগ") }
                        }
                    }
                }
            }
        }
    }

    if (showSaveCustom) {
        var name by remember { mutableStateOf("আমার টেমপ্লেট") }
        AlertDialog(
            onDismissRequest = { showSaveCustom = false },
            title = { Text("💾 কাস্টম টেমপ্লেট সংরক্ষণ") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("টেমপ্লেটের নাম") })
            },
            confirmButton = {
                Button(onClick = {
                    vm.saveCurrentAsTemplate(name)
                    showSaveCustom = false
                }) { Text("সেভ করুন") }
            },
            dismissButton = { TextButton(onClick = { showSaveCustom = false }) { Text("বাতিল") } }
        )
    }
}
