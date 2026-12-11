package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.Spec4Colors
import com.example.model.StudioPresets
import com.example.parser.TextSplitting
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.theme.BanglaMotionTheme
import com.example.viewmodel.StudioViewModel

enum class StudioDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    HOME("home", "হোম", Icons.Filled.Home),
    CREATE("create", "প্রজেক্ট", Icons.Filled.Create),
    EDITOR("editor", "সিন", Icons.Filled.ViewCarousel),
    TEMPLATES("templates", "স্টাইল", Icons.Filled.Palette),
    PREVIEW("preview", "প্রিভিউ", Icons.Filled.PlayCircle)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: StudioViewModel = viewModel()
            val studioDark by vm.studioDark.collectAsStateWithLifecycle()
            BanglaMotionTheme(darkTheme = studioDark) {
                BanglaMotionApp(vm = vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BanglaMotionApp(vm: StudioViewModel) {
    val project by vm.project.collectAsStateWithLifecycle()
    val studioDark by vm.studioDark.collectAsStateWithLifecycle()
    val simpleMode by vm.simpleMode.collectAsStateWithLifecycle()
    val timeSec by vm.currentTimeSec.collectAsStateWithLifecycle()
    val isPlaying by vm.isPlaying.collectAsStateWithLifecycle()
    val editMode by vm.editMode.collectAsStateWithLifecycle()
    val selectedSceneIndex by vm.selectedSceneIndex.collectAsStateWithLifecycle()
    val selectedUids by vm.selectedUids.collectAsStateWithLifecycle()
    val renderVersion by vm.renderVersion.collectAsStateWithLifecycle()
    val savedSlots by vm.savedSlots.collectAsStateWithLifecycle()
    val seriesList by vm.seriesList.collectAsStateWithLifecycle()
    val exportHistory by vm.exportHistory.collectAsStateWithLifecycle()

    var currentDest by remember { mutableStateOf(StudioDestination.HOME) }
    var projectSubTab by remember { mutableIntStateOf(0) }
    var templatesSubTab by remember { mutableIntStateOf(0) }

    var showWizard by remember { mutableStateOf(false) }
    var showSlots by remember { mutableStateOf(false) }
    var showSeries by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showDeveloper by remember { mutableStateOf(false) }
    var showTeleprompter by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    // Handle back button when on non-home screen or modal open
    BackHandler(enabled = currentDest != StudioDestination.HOME || showWizard || showSlots || showSeries || showHistory || showDeveloper || showTeleprompter) {
        when {
            showTeleprompter -> showTeleprompter = false
            showDeveloper -> showDeveloper = false
            showHistory -> showHistory = false
            showSeries -> showSeries = false
            showSlots -> showSlots = false
            showWizard -> showWizard = false
            else -> currentDest = StudioDestination.HOME
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (currentDest != StudioDestination.HOME) {
                    TopAppBar(
                        title = {
                            Text(
                                "${currentDest.label} • ${project.title.ifBlank { "বাংলা মোশন" }}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = { currentDest = StudioDestination.HOME },
                                modifier = Modifier.testTag("topbar_home_btn")
                            ) {
                                Icon(Icons.Filled.Home, contentDescription = "হোম")
                            }
                        },
                        actions = {
                            IconButton(onClick = { showSlots = true }) {
                                Icon(Icons.Filled.Save, contentDescription = "প্রজেক্ট সেভ")
                            }
                            IconButton(onClick = { vm.toggleStudioDark() }) {
                                Icon(if (studioDark) Icons.Filled.LightMode else Icons.Filled.DarkMode, contentDescription = "থিম")
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (!isWide) {
                    NavigationBar {
                        StudioDestination.entries.forEach { dest ->
                            NavigationBarItem(
                                selected = currentDest == dest,
                                onClick = { currentDest = dest },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (isWide) {
                    NavigationRail {
                        Spacer(Modifier.height(12.dp))
                        StudioDestination.entries.forEach { dest ->
                            NavigationRailItem(
                                selected = currentDest == dest,
                                onClick = { currentDest = dest },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentDest) {
                        StudioDestination.HOME -> HomeScreen(
                            vm = vm,
                            project = project,
                            studioDark = studioDark,
                            simpleMode = simpleMode,
                            onNavigateProject = { tab ->
                                projectSubTab = tab
                                currentDest = StudioDestination.CREATE
                            },
                            onNavigateEditor = { currentDest = StudioDestination.EDITOR },
                            onNavigateTemplates = { tab ->
                                templatesSubTab = tab
                                currentDest = StudioDestination.TEMPLATES
                            },
                            onNavigatePreview = { currentDest = StudioDestination.PREVIEW },
                            onOpenWizard = { showWizard = true },
                            onOpenSlots = { showSlots = true },
                            onOpenSeries = { showSeries = true },
                            onOpenHistory = { showHistory = true },
                            onOpenDeveloper = { showDeveloper = true }
                        )
                        StudioDestination.CREATE -> PromptAndImportScreen(
                            vm = vm,
                            initialTab = projectSubTab,
                            onImportedSuccess = { currentDest = StudioDestination.PREVIEW }
                        )
                        StudioDestination.EDITOR -> SceneEditorScreen(
                            vm = vm,
                            project = project,
                            selectedSceneIndex = selectedSceneIndex,
                            renderVersion = renderVersion,
                            onGoPreview = { currentDest = StudioDestination.PREVIEW }
                        )
                        StudioDestination.TEMPLATES -> StudioAndTemplatesScreen(
                            vm = vm,
                            project = project,
                            initialTab = templatesSubTab,
                            onAppliedGoPreview = { currentDest = StudioDestination.PREVIEW }
                        )
                        StudioDestination.PREVIEW -> PreviewExportScreen(
                            vm = vm,
                            project = project,
                            timeSec = timeSec,
                            isPlaying = isPlaying,
                            editMode = editMode,
                            selectedSceneIndex = selectedSceneIndex,
                            selectedUids = selectedUids,
                            renderVersion = renderVersion,
                            onOpenTeleprompter = { showTeleprompter = true },
                            onOpenHistory = { showHistory = true }
                        )
                    }
                }
            }
        }
    }

    if (showWizard) {
        VideoWizardDialog(
            currentRatio = project.ratio,
            currentTheme = project.theme,
            onDismiss = { showWizard = false },
            onCreateFromText = { title, rawText, ratio, themeId ->
                val th = StudioPresets.ALL_THEMES[themeId] ?: StudioPresets.BASE_THEMES.getValue("warm")
                val scenes = TextSplitting.splitTextIntoScenes(rawText, 8)
                vm.updateProjectMeta {
                    it.copy(
                        spec = 0,
                        title = title.ifBlank { "নতুন ভিডিও" },
                        ratio = ratio,
                        stage = ratio,
                        theme = themeId,
                        colors = Spec4Colors(th.bg, th.bg, th.fg, th.ac, th.ac),
                        scenes = if (scenes.isNotEmpty()) scenes else it.scenes
                    )
                }
                showWizard = false
                currentDest = StudioDestination.PREVIEW
                vm.toast("🚀 উইজার্ড থেকে ভিডিও তৈরি হয়েছে!")
            }
        )
    }

    if (showSlots) {
        SaveSlotsDialog(
            slots = savedSlots,
            currentTitle = project.title,
            onDismiss = { showSlots = false },
            onSaveSlot = { vm.saveSlot(it) },
            onLoadSlot = { json ->
                vm.loadSlot(json)
                showSlots = false
                currentDest = StudioDestination.PREVIEW
            },
            onDeleteSlot = { vm.deleteSlot(it) }
        )
    }

    if (showSeries) {
        SeriesCreatorDialog(
            seriesList = seriesList,
            onDismiss = { showSeries = false },
            onSaveSeries = { vm.saveSeries(it) },
            onApplySeries = { ser, ep -> vm.applySeriesBranding(ser, ep) },
            onDeleteSeries = { vm.deleteSeries(it) }
        )
    }

    if (showHistory) {
        RenderHistoryDialog(
            files = exportHistory,
            onDismiss = { showHistory = false },
            onShare = { vm.shareFile(it) },
            onRefresh = { vm.refreshExportHistory() }
        )
    }

    if (showDeveloper) {
        DeveloperProfileDialog(
            onDismiss = { showDeveloper = false },
            onToast = { vm.toast(it) }
        )
    }

    if (showTeleprompter) {
        TeleprompterDialog(
            project = project,
            onDismiss = { showTeleprompter = false }
        )
    }
}
