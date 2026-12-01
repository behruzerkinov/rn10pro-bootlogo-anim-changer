package dev.sweetlogostudio.app

import android.app.Activity
import dev.sweetlogostudio.app.ui.component.DockHeight
import dev.sweetlogostudio.app.ui.component.dockBottomGap
import dev.sweetlogostudio.app.ui.component.kit.BackdropHost
import dev.sweetlogostudio.app.ui.component.menu.LocalMorphMenu
import dev.sweetlogostudio.app.ui.component.menu.MorphMenuHost
import dev.sweetlogostudio.app.ui.component.menu.MorphMenuState
import dev.sweetlogostudio.app.ui.sound.MiniPlayerGap
import dev.sweetlogostudio.app.ui.sound.MiniPlayerHeight
import dev.sweetlogostudio.app.ui.sound.PlayerSheet
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import dev.sweetlogostudio.app.ui.launch.LaunchMotion
import dev.sweetlogostudio.app.ui.nav.StackHost
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import dev.sweetlogostudio.app.ui.component.AppDock
import dev.sweetlogostudio.app.ui.gallery.GalleryKind
import dev.sweetlogostudio.app.ui.gallery.GalleryScreen
import dev.sweetlogostudio.app.ui.gallery.GalleryState
import dev.sweetlogostudio.app.ui.gallery.GalleryViewer
import dev.sweetlogostudio.app.ui.gallery.LogoFilter
import dev.sweetlogostudio.app.ui.gallery.ThumbStore
import dev.sweetlogostudio.app.ui.screen.library.rememberAnimPicker
import dev.sweetlogostudio.app.ui.screen.library.rememberLogoPicker
import dev.sweetlogostudio.app.data.model.MainTab
import dev.sweetlogostudio.app.data.model.PillKind
import dev.sweetlogostudio.app.ui.component.ActivityStatusPill
import dev.sweetlogostudio.app.ui.component.kit.TabPager
import dev.sweetlogostudio.app.ui.component.kit.AppRow
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.component.kit.LocalPopupBlur
import dev.sweetlogostudio.app.ui.component.kit.LocalRootSheets
import dev.sweetlogostudio.app.ui.component.kit.PopupBlurState
import dev.sweetlogostudio.app.ui.component.kit.PopupSpring
import dev.sweetlogostudio.app.ui.component.kit.popupBlur
import dev.sweetlogostudio.app.ui.component.kit.ProvideSurfaceBackdrop
import dev.sweetlogostudio.app.ui.component.kit.RootSheetsState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.mutableIntStateOf
import dev.sweetlogostudio.app.ui.theme.SurfaceMode
import dev.sweetlogostudio.app.ui.component.StudioTopBar
import dev.sweetlogostudio.app.ui.screen.BackupRestoreScreen
import dev.sweetlogostudio.app.ui.screen.CreditsScreen
import dev.sweetlogostudio.app.ui.screen.DebugScreen
import dev.sweetlogostudio.app.ui.screen.HomeScreen
import dev.sweetlogostudio.app.ui.screen.SettingsScreen
import dev.sweetlogostudio.app.ui.screen.library.CompareScreen
import dev.sweetlogostudio.app.ui.screen.StudioScreen
import dev.sweetlogostudio.app.ui.editor.PhotoEditorScreen
import dev.sweetlogostudio.app.ui.sound.SoundScreen
import dev.sweetlogostudio.app.ui.nav.NavState
import dev.sweetlogostudio.app.ui.nav.NavStateSaver
import dev.sweetlogostudio.app.ui.nav.Route
import dev.sweetlogostudio.app.ui.nav.pop
import dev.sweetlogostudio.app.ui.nav.push
import dev.sweetlogostudio.app.ui.nav.selectTab
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.LocalSurfaceMode
import dev.sweetlogostudio.app.ui.theme.SweetTheme
import dev.sweetlogostudio.app.ui.theme.keepSplash
import dev.sweetlogostudio.app.ui.theme.resolveDarkTheme
import dev.sweetlogostudio.app.ui.theme.resolveSurfaceMode
import androidx.compose.foundation.isSystemInDarkTheme
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.CancellationException
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { keepSplash(viewModel.settingsLoaded.value) }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SweetLogoAppRoot(viewModel = viewModel)
        }
    }
}

@Composable
private fun SweetLogoAppRoot(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val surfaceMode = resolveSurfaceMode(appSettings)
    val backdropEnabled = surfaceMode != SurfaceMode.Solid
    val pillMessage by viewModel.pillMessage.collectAsStateWithLifecycle()
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val sounds by viewModel.sounds.collectAsStateWithLifecycle()
    val activeSoundId by viewModel.activeSoundId.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    var nowPlayingVisible by remember { mutableStateOf(false) }

    var nav by rememberSaveable(stateSaver = NavStateSaver) { mutableStateOf(NavState()) }
    val context = LocalContext.current

    var lastBackSwipeMs by remember { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope()
    val gallery = remember { GalleryState(scope) }
    val thumbs = remember { ThumbStore() }
    // Root tab pager (addendum A6): nav.tab is the single source of truth.
    val pagerState = rememberPagerState(initialPage = nav.tab.ordinal) { MainTab.entries.size }
    var tabTapGeneration by remember { mutableIntStateOf(0) }

    // Open Studio automatically when a source is loaded from ImportScreen / root media picker
    LaunchedEffect(studioState.sourceUri) {
        if (studioState.sourceUri != null && Route.Studio !in nav.stack) {
            nav = nav.push(Route.Studio)
        }
    }
    // Studio left the stack (back swipe, back button or tab change): reset its editor state.
    val studioInStack = Route.Studio in nav.stack
    var studioWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(studioInStack) {
        if (studioInStack) {
            studioWasOpen = true
        } else if (studioWasOpen) {
            studioWasOpen = false
            viewModel.closeStudio()
        }
    }

    // Show a logo in the gallery viewer (after an import, or "Inspect" in Studio).
    fun openDetail(id: String) {
        viewModel.resetDetailState()
        nav = nav.selectTab(MainTab.Logo)
        gallery.logoFilter = LogoFilter.All
        gallery.open(GalleryKind.Logo, id)
    }
    LaunchedEffect(viewModel) {
        viewModel.openDetailRequests.collect { id -> openDetail(id) }
    }
    // A tab change or a Studio visit that did not come from the viewer closes it.
    LaunchedEffect(nav.tab) {
        val kind = gallery.session?.kind ?: return@LaunchedEffect
        val home = if (kind == GalleryKind.Logo) MainTab.Logo else MainTab.Animation
        if (nav.tab != home) gallery.dismissNow()
    }
    LaunchedEffect(studioInStack) { if (studioInStack) gallery.dismissNow() }
    val currentEntry = remember(uiState.entries, uiState.deviceInfo.currentEntry) {
        viewModel.currentEntry(uiState)
    }

    val isAtRoot = !nav.canPop

    fun handleRootBackAttempt() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBackSwipeMs <= 1600L) {
            (context as? Activity)?.finish()
        } else {
            lastBackSwipeMs = now
            viewModel.showPill("Swipe back again to exit", PillKind.Info)
        }
    }

    PredictiveBackHandler(enabled = isAtRoot) { progress ->
        try {
            progress.collect { }
            handleRootBackAttempt()
        } catch (_: CancellationException) {
            // Gesture cancelled
        }
    }

    val darkTheme = resolveDarkTheme(appSettings.themeMode, isSystemInDarkTheme())
    SweetTheme(darkTheme = darkTheme) { LaunchMotion(ready = !uiState.loading) {
        // Records the root tab pager only; provided to the dock slot alone (never app-wide), so
        // surfaces elsewhere can't sample root content that isn't behind them.
        val backdrop = rememberLayerBackdrop()
        var plusSheetVisible by remember { mutableStateOf(false) }
        LaunchedEffect(nav.stack.isEmpty()) { if (nav.stack.isNotEmpty()) plusSheetVisible = false }
        val pickLogo = rememberLogoPicker(viewModel)
        val pickAnim = rememberAnimPicker(viewModel)
        val audioPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            uri?.let { viewModel.importSound(it) }
        }
        fun pickSound() {
            audioPicker.launch(dev.sweetlogostudio.app.data.audio.SoundFormat.supportedMimeTypes)
        }

        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val miniPlayerRoom = if (playbackState.currentSound != null) MiniPlayerHeight + MiniPlayerGap else 0.dp
        val dockBottomClearance = dockBottomGap(navBottom) + DockHeight + 12.dp + miniPlayerRoom
        LaunchedEffect(playbackState.currentSound == null) {
            if (playbackState.currentSound == null) nowPlayingVisible = false
        }
        val morphMenu = remember { MorphMenuState() }
        // Records everything under the open menu, so its glass has something real to blur.
        val menuBackdrop = rememberLayerBackdrop()
        LaunchedEffect(nav) { morphMenu.close() }
        val dockContentPadding = PaddingValues(
            start = 16.dp,
            top = 12.dp,
            end = 16.dp,
            bottom = dockBottomClearance
        )

        val rootSheets = remember { RootSheetsState() }
        val rootMissing = !uiState.loading && !uiState.deviceInfo.rootAvailable
        val palette = LocalAppPalette.current
        val popupStack = remember { PopupBlurState() }
        val blurPopups = surfaceMode == SurfaceMode.Blur
        // The root-access card is a popup of its own, below the sheets. Read in layer/draw blocks only.
        val rootGate = animateFloatAsState(if (rootMissing) 1f else 0f, PopupSpring, label = "root-gate")
        val rootGateOnScreen by remember { derivedStateOf { rootGate.value > 0.001f } }
        CompositionLocalProvider(
            LocalSurfaceMode provides surfaceMode,
            LocalRootSheets provides rootSheets,
            LocalPopupBlur provides popupStack,
            LocalMorphMenu provides morphMenu,
        ) {
            // The Miuix Scaffold hosts every popup (bottom sheets) above all app content.
            Scaffold(containerColor = palette.page, contentWindowInsets = WindowInsets(0, 0, 0, 0)) { _ ->
            // Everything below the popup host: blurred while any sheet is up.
            Box(Modifier.fillMaxSize().popupBlur(blurPopups) { popupStack.progress }) {
            // Everything below the root-access card.
            Box(Modifier.fillMaxSize().popupBlur(blurPopups) { rootGate.value }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.page)
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (blurPopups && morphMenu.isShowing) Modifier.layerBackdrop(menuBackdrop) else Modifier)
                        .background(palette.page),
                ) {
                StackHost(
                    nav = nav,
                    onPop = { nav = nav.pop() },
                    bar = {
                        ProvideSurfaceBackdrop(backdrop) {
                            Box(Modifier.fillMaxSize()) {
                                AppDock(
                                    selected = nav.tab,
                                    // Live pager position: the pill follows a page swipe.
                                    position = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                                    onSelect = { tab ->
                                        tabTapGeneration++
                                        nav = nav.selectTab(tab)
                                    },
                                    // "+" adds to the gallery you are in; elsewhere it asks which.
                                    onPlus = {
                                        when (nav.tab) {
                                            MainTab.Logo -> pickLogo()
                                            MainTab.Animation -> pickAnim()
                                            MainTab.Sound -> pickSound()
                                            else -> plusSheetVisible = true
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.BottomCenter),
                                )
                                // Covers tabs and dock; pushed pages (Compare) slide over it.
                                GalleryViewer(
                                    gallery = gallery,
                                    thumbs = thumbs,
                                    state = uiState,
                                    viewModel = viewModel,
                                    interactive = nav.stack.isEmpty(),
                                    onCompare = { id -> nav = nav.push(Route.Compare(id)) },
                                    onEdit = { id -> nav = nav.push(Route.Edit(id)) },
                                )
                                // Polarsteps-style bottom modal
                                AppSheet(
                                    visible = plusSheetVisible,
                                    onDismiss = { plusSheetVisible = false }
                                ) {
                                    var choice by remember { mutableIntStateOf(0) }
                                    Column(
                                        Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageMargin, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = "What do you want to create?",
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.textPrimary,
                                            textAlign = TextAlign.Center,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Choose a studio flow to customize your device.",
                                            fontSize = 13.sp,
                                            color = palette.textSecondary,
                                            textAlign = TextAlign.Center,
                                        )
                                        Spacer(Modifier.height(16.dp))
                                        listOf(
                                            "New bootloader logo" to "Create or import a splash image",
                                            "New boot animation" to "Turn a video or GIF into bootanim",
                                            "New boot sound" to "Import an MP3, WAV, M4A or OGG track",
                                        ).forEachIndexed { idx, (label, sub) ->
                                            val selected = choice == idx
                                            val cardShape = RoundedCornerShape(16.dp)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp)
                                                    .clip(cardShape)
                                                    .background(if (selected) palette.card else palette.page.copy(alpha = 0.5f))
                                                    .border(
                                                        width = if (selected) 1.5.dp else 0.5.dp,
                                                        color = if (selected) palette.accent else palette.hairline,
                                                        shape = cardShape,
                                                    )
                                                    .clickable { choice = idx }
                                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                                        .border(
                                                            width = if (selected) 6.dp else 1.5.dp,
                                                            color = if (selected) palette.accent else palette.hairline,
                                                            shape = androidx.compose.foundation.shape.CircleShape,
                                                        ),
                                                )
                                                Column(Modifier.weight(1f)) {
                                                    Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                                    Text(sub, fontSize = 12.sp, color = palette.textSecondary)
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(16.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .clip(RoundedCornerShape(percent = 50))
                                                .background(palette.ink)
                                                .clickable {
                                                    plusSheetVisible = false
                                                    when (choice) {
                                                        0 -> pickLogo()
                                                        1 -> pickAnim()
                                                        else -> pickSound()
                                                    }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text("Continue", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = palette.onInk)
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .clip(RoundedCornerShape(percent = 50))
                                                .border(0.5.dp, palette.hairline, RoundedCornerShape(percent = 50))
                                                .clickable { plusSheetVisible = false },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text("Cancel", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                                        }
                                    }
                                }
                                // The mini player and Now Playing are one sheet: it covers the dock and,
                                // when open, the viewer.
                                PlayerSheet(
                                    expanded = nowPlayingVisible,
                                    onExpandedChange = { nowPlayingVisible = it },
                                    miniAllowed = nav.stack.isEmpty() && gallery.session == null,
                                    playbackState = playbackState,
                                    activeSoundId = activeSoundId,
                                    onTogglePlay = {
                                        playbackState.currentSound?.let { viewModel.togglePlaySound(it) }
                                    },
                                    onSeek = viewModel::seekSound,
                                    onSkip = viewModel::skipSound,
                                    onToggleLoop = viewModel::toggleLoopSound,
                                    onSetAsBootSound = viewModel::applyBootSound,
                                    onDelete = viewModel::deleteSound,
                                    onClose = { viewModel.stopSound() },
                                )
                                // Screen-requested sheets; last, so they cover the dock.
                                rootSheets.Host()
                            }
                        }
                    },
                    root = {
                        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                        val topBarContentPadding = PaddingValues(
                            start = 16.dp,
                            top = statusTop + dev.sweetlogostudio.app.ui.component.kit.AppHeaderTokens.Height + 12.dp,
                            end = 16.dp,
                            bottom = dockBottomClearance
                        )
                        // Sampling layer for the dock's Miuix blur
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(palette.page)
                                .then(if (backdropEnabled) Modifier.layerBackdrop(backdrop) else Modifier)
                        ) {
                            TabPager(
                                state = pagerState,
                                tab = nav.tab,
                                tapGeneration = tabTapGeneration,
                                userScrollEnabled = nav.stack.isEmpty(),
                                onUserSettled = { tab -> if (nav.tab != tab) nav = nav.selectTab(tab) },
                                modifier = Modifier.fillMaxSize()
                            ) { pageTab ->
                                Box(modifier = Modifier.fillMaxSize()) {
                                    when (pageTab) {
                                        MainTab.Home -> BackdropHost(
                                            modifier = Modifier.fillMaxSize(),
                                            background = {
                                                Box(Modifier.fillMaxSize().background(palette.page)) {
                                                    HomeScreen(
                                                        active = nav.tab == pageTab,
                                                        state = uiState,
                                                        viewModel = viewModel,
                                                        contentPadding = topBarContentPadding,
                                                        onOpenLogo = { nav = nav.selectTab(MainTab.Logo) },
                                                        onOpenAnim = { nav = nav.selectTab(MainTab.Animation) },
                                                    )
                                                }
                                            },
                                            overlay = {
                                                StudioTopBar(
                                                    title = pageTab.label,
                                                    deviceInfo = uiState.deviceInfo,
                                                    modifier = Modifier.align(Alignment.TopCenter),
                                                )
                                            },
                                        )

                                        MainTab.Logo, MainTab.Animation -> GalleryScreen(
                                            kind = if (pageTab == MainTab.Logo) GalleryKind.Logo else GalleryKind.Anim,
                                            state = uiState,
                                            viewModel = viewModel,
                                            gallery = gallery,
                                            thumbs = thumbs,
                                            contentPadding = topBarContentPadding,
                                            active = nav.tab == pageTab,
                                        )

                                        MainTab.Sound -> SoundScreen(
                                            sounds = sounds,
                                            activeSoundId = activeSoundId,
                                            playbackState = playbackState,
                                            contentPadding = topBarContentPadding,
                                            onTogglePlay = viewModel::togglePlaySound,
                                            onSelectSoundForNowPlaying = { sound ->
                                                // Opening the page must not pause what is already playing.
                                                if (playbackState.currentSound?.id != sound.id) viewModel.togglePlaySound(sound)
                                                nowPlayingVisible = true
                                            },
                                            onSetAsBootSound = viewModel::applyBootSound,
                                            onTurnOffBootSound = viewModel::turnOffBootSound,
                                            onDeleteSound = viewModel::deleteSound,
                                            onImportAudio = ::pickSound,
                                        )

                                        MainTab.Settings -> SettingsScreen(
                                            settings = appSettings,
                                            updateState = updateState,
                                            onThemeMode = viewModel::setThemeMode,
                                            onBlurEffects = viewModel::setBlurEffects,
                                            onOpenBackupRestore = { nav = nav.push(Route.BackupRestore) },
                                            onOpenCredits = { nav = nav.push(Route.Credits) },
                                            onOpenDebug = { nav = nav.push(Route.Debug) },
                                            onCheckForUpdates = { viewModel.checkForUpdates(silent = false) },
                                            onStartDownload = viewModel::startUpdateDownload,
                                            onInstallUpdate = viewModel::installUpdate,
                                            bottomPadding = dockBottomClearance,
                                        )
                                    }
                                }
                            }
                        }
                    },
                    page = { route ->
                        when (route) {
                            is Route.Compare -> {
                                val entry = uiState.entries.firstOrNull { it.id == route.id }
                                if (entry != null) {
                                    CompareScreen(entry = entry, currentEntry = currentEntry, viewModel = viewModel, onBack = { nav = nav.pop() })
                                } else {
                                    Box(Modifier.fillMaxSize())
                                }
                            }

                            is Route.Edit -> {
                                val entry = uiState.entries.firstOrNull { it.id == route.id }
                                // Only ever pops itself: it can also be asked while already leaving.
                                val close: () -> Unit = { if (nav.top == route) nav = nav.pop() }
                                if (entry != null) {
                                    PhotoEditorScreen(entry = entry, viewModel = viewModel, onClose = close)
                                } else {
                                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black))
                                    LaunchedEffect(route, uiState.loading) { if (!uiState.loading) close() }
                                }
                            }

                            Route.Studio -> StudioScreen(
                                viewModel = viewModel,
                                onBack = { nav = nav.pop() },
                                onOpenDetail = { id -> openDetail(id) }
                            )

                            Route.Credits -> CreditsScreen(onBack = { nav = nav.pop() })

                            Route.Debug -> {
                                val logLines by viewModel.logLines.collectAsStateWithLifecycle()
                                val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
                                val debugBusy by viewModel.debugBusy.collectAsStateWithLifecycle()
                                val verbose by viewModel.verboseLogging.collectAsStateWithLifecycle()
                                DebugScreen(
                                    logLines = logLines,
                                    diagnostics = diagnostics,
                                    busy = debugBusy,
                                    verbose = verbose,
                                    onBack = { nav = nav.pop() },
                                    onRunDiagnostics = viewModel::runDiagnostics,
                                    onExportBundle = viewModel::exportDebugBundle,
                                    onClearLog = viewModel::clearStudioLog,
                                    onVerbose = viewModel::setVerboseLogging,
                                    onCopied = { label -> viewModel.showPill("$label copied") },
                                )
                            }

                            Route.BackupRestore -> BackupRestoreScreen(
                                deviceInfo = uiState.deviceInfo,
                                onBack = { nav = nav.pop() },
                                onRestoreOriginal = viewModel::restoreOriginalLogo,
                                onRestoreStockAll = {
                                    viewModel.turnOffBootAnim()
                                    viewModel.restoreOriginalLogo()
                                },
                                onVerifyPartition = viewModel::verifyPartitionAndBackup,
                                onReboot = viewModel::rebootDevice
                            )
                        }
                    }
                )
                }

                MorphMenuHost(morphMenu, menuBackdrop.takeIf { blurPopups })

                // Floating activity status pill
                ActivityStatusPill(
                    pill = pillMessage,
                    onDismiss = { viewModel.dismissPill() },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 56.dp, start = 16.dp, end = 16.dp)
                )
            }
            }
            // Stays composed while it animates out.
            if (rootMissing || rootGateOnScreen) {
                RootRequiredPopup(
                    progress = { rootGate.value },
                    onExit = { (context as? Activity)?.finishAffinity() },
                    onRetry = { viewModel.refresh(fast = false) },
                )
            }
            }
            }
        }
    } }
}

/** Blocking "root access required" card: solid, over the same dim as a sheet. */
@Composable
private fun RootRequiredPopup(progress: () -> Float, onExit: () -> Unit, onRetry: () -> Unit) {
    val palette = LocalAppPalette.current
    val dimming = MiuixTheme.colorScheme.windowDimming
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawRect(dimming, alpha = progress().coerceIn(0f, 1f)) }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        val cardShape = RoundedCornerShape(26.dp)
        Column(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val p = progress().coerceIn(0f, 1f)
                    alpha = p
                    scaleX = 0.94f + 0.06f * p
                    scaleY = scaleX
                }
                .clip(cardShape)
                .background(palette.card)
                .border(0.5.dp, palette.hairline, cardShape)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Root access required",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Grant root permission in KernelSU / Magisk to read or flash the logo partition and boot animations.",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(palette.elevated)
                        .border(0.5.dp, palette.hairline, RoundedCornerShape(percent = 50))
                        .clickable(onClick = onExit),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Exit",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(palette.ink)
                        .clickable(onClick = onRetry),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Retry",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.onInk,
                    )
                }
            }
        }
    }
}
