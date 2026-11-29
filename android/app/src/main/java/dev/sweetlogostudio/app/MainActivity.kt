package dev.sweetlogostudio.app

import android.app.Activity
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
import androidx.compose.material3.Text
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.ui.launch.LaunchMotion
import dev.sweetlogostudio.app.ui.nav.StackHost
import dev.sweetlogostudio.app.ui.nav.plusTargetFor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import dev.sweetlogostudio.app.data.model.MainTab
import dev.sweetlogostudio.app.data.model.PillKind
import dev.sweetlogostudio.app.ui.component.ActivityStatusPill
import dev.sweetlogostudio.app.ui.component.FloatingDock
import dev.sweetlogostudio.app.ui.component.kit.TabPager
import dev.sweetlogostudio.app.ui.component.kit.AppRow
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.component.kit.LocalRootSheets
import dev.sweetlogostudio.app.ui.component.kit.ProvideSurfaceBackdrop
import dev.sweetlogostudio.app.ui.component.kit.RootSheetsState
import dev.sweetlogostudio.app.ui.component.kit.continuousPosition
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.mutableIntStateOf
import dev.sweetlogostudio.app.ui.theme.SurfaceMode
import dev.sweetlogostudio.app.ui.component.StudioTopBar
import dev.sweetlogostudio.app.ui.screen.AnimTabScreen
import dev.sweetlogostudio.app.ui.screen.BackupRestoreScreen
import dev.sweetlogostudio.app.ui.screen.CreditsScreen
import dev.sweetlogostudio.app.ui.screen.HomeScreen
import dev.sweetlogostudio.app.ui.screen.LogoTabScreen
import dev.sweetlogostudio.app.ui.screen.SettingsScreen
import dev.sweetlogostudio.app.ui.screen.library.AnimLibrary
import dev.sweetlogostudio.app.ui.screen.library.AnimPreviewScreen
import dev.sweetlogostudio.app.ui.screen.library.CompareScreen
import dev.sweetlogostudio.app.ui.screen.library.LogoLibrary
import dev.sweetlogostudio.app.ui.screen.library.LogoPreviewScreen
import dev.sweetlogostudio.app.ui.screen.StudioScreen
import dev.sweetlogostudio.app.ui.nav.NavState
import dev.sweetlogostudio.app.ui.nav.NavStateSaver
import dev.sweetlogostudio.app.ui.nav.Route
import dev.sweetlogostudio.app.ui.nav.pop
import dev.sweetlogostudio.app.ui.nav.push
import dev.sweetlogostudio.app.ui.nav.selectTab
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

    var nav by rememberSaveable(stateSaver = NavStateSaver) { mutableStateOf(NavState()) }
    val context = LocalContext.current

    var lastBackSwipeMs by remember { mutableLongStateOf(0L) }
    val plusBounds = remember { BoundsHolder() }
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

    val detailId = (nav.top as? Route.LogoPreview)?.id
    val detailEntry = remember(uiState.entries, detailId) {
        detailId?.let { id -> uiState.entries.firstOrNull { it.id == id } }
    }
    fun openDetail(id: String) {
        val route = Route.LogoPreview(id)
        if (nav.top == route) return
        viewModel.resetDetailState()
        nav = nav.push(route)
    }
    LaunchedEffect(viewModel) {
        viewModel.openDetailRequests.collect { id -> openDetail(id) }
    }
    // Pop a preview only if its entry was observed present and then disappeared (deleted);
    // a freshly pushed preview whose entries have not arrived yet is never auto-popped.
    var detailSeen by remember(detailId) { mutableStateOf(false) }
    LaunchedEffect(detailId, detailEntry) {
        if (detailId == null) return@LaunchedEffect
        if (detailEntry != null) {
            detailSeen = true
        } else if (detailSeen) {
            nav = nav.pop()
        }
    }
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

        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val dockBottomClearance = 104.dp + navBottom
        val dockContentPadding = PaddingValues(
            start = 16.dp,
            top = 12.dp,
            end = 16.dp,
            bottom = dockBottomClearance
        )

        val rootSheets = remember { RootSheetsState() }
        val rootMissing = !uiState.loading && !uiState.deviceInfo.rootAvailable
        val palette = dev.sweetlogostudio.app.ui.theme.LocalAppPalette.current
        CompositionLocalProvider(LocalSurfaceMode provides surfaceMode, LocalRootSheets provides rootSheets) {
            Box(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .then(if (rootMissing) Modifier.blur(18.dp) else Modifier)
            ) {
                StackHost(
                    nav = nav,
                    onPop = { nav = nav.pop() },
                    plusButtonBounds = { plusBounds.rect },
                    bar = { barOffset ->
                        ProvideSurfaceBackdrop(backdrop) {
                            Box(Modifier.fillMaxSize()) {
                                // Stateless dock: pill follows the pager; slides down while the + page expands.
                                FloatingDock(
                                    selected = nav.tab,
                                    onSelect = { tab ->
                                        tabTapGeneration++
                                        nav = nav.selectTab(tab)
                                    },
                                    // One + on every tab: Logo/Animation morph into their library,
                                    // Home/Settings open the "new" sheet.
                                    plusVisible = true,
                                    onPlus = { bounds ->
                                        if (!bounds.isEmpty) plusBounds.rect = bounds
                                        val target = plusTargetFor(nav.tab)
                                        if (target != null) nav = nav.push(target) else plusSheetVisible = true
                                    },
                                    onPlusBounds = { bounds -> plusBounds.rect = bounds },
                                    barOffsetFraction = barOffset,
                                    pillPosition = { pagerState.continuousPosition() },
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                                // Polarsteps-style bottom modal above the dock
                                AppSheet(
                                    visible = plusSheetVisible,
                                    onDismiss = { plusSheetVisible = false }
                                ) {
                                    var choice by remember { mutableIntStateOf(0) }
                                    Column(
                                        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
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
                                                    nav = nav.push(if (choice == 0) Route.LogoLibrary else Route.AnimLibrary)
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
                                // Screen-requested sheets; last, so they cover the dock.
                                rootSheets.Host()
                            }
                        }
                    },
                    root = {
                        // Sampling layer for Miuix liquid glass refraction
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .then(
                                    if (backdropEnabled) {
                                        Modifier.layerBackdrop(backdrop)
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            TabPager(
                                state = pagerState,
                                tab = nav.tab,
                                tapGeneration = tabTapGeneration,
                                userScrollEnabled = nav.stack.isEmpty(),
                                onUserSettled = { tab -> if (nav.tab != tab) nav = nav.selectTab(tab) },
                                modifier = Modifier.fillMaxSize()
                            ) { pageTab ->
                                Column(modifier = Modifier.fillMaxSize()) {
                                    if (pageTab != MainTab.Settings) ProvideSurfaceBackdrop(backdrop) {
                                        StudioTopBar(
                                            title = pageTab.label,
                                            deviceInfo = uiState.deviceInfo,
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                    ) {
                                        when (pageTab) {
                                            MainTab.Home -> HomeScreen(
                                                active = nav.tab == pageTab,
                                                state = uiState,
                                                viewModel = viewModel,
                                                contentPadding = dockContentPadding,
                                                onOpenLogo = { nav = nav.push(Route.LogoLibrary) },
                                                onOpenAnim = { nav = nav.push(Route.AnimLibrary) },
                                            )

                                            MainTab.Logo -> LogoTabScreen(
                                                active = nav.tab == pageTab,
                                                state = uiState,
                                                viewModel = viewModel,
                                                contentPadding = dockContentPadding
                                            )

                                            MainTab.Animation -> AnimTabScreen(
                                                active = nav.tab == pageTab,
                                                state = uiState,
                                                viewModel = viewModel,
                                                contentPadding = dockContentPadding
                                            )

                                            MainTab.Settings -> SettingsScreen(
                                                settings = appSettings,
                                                onThemeMode = viewModel::setThemeMode,
                                                onLiquidGlass = viewModel::setLiquidGlass,
                                                onNativeBlur = viewModel::setNativeBlur,
                                                onOpenBackupRestore = { nav = nav.push(Route.BackupRestore) },
                                                onOpenCredits = { nav = nav.push(Route.Credits) },
                                                bottomPadding = dockBottomClearance
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    page = { route ->
                        when (route) {
                            Route.LogoLibrary -> LogoLibrary(
                                state = uiState,
                                viewModel = viewModel,
                                onBack = { nav = nav.pop() },
                                onOpen = { id -> openDetail(id) }
                            )

                            Route.AnimLibrary -> AnimLibrary(
                                state = uiState,
                                viewModel = viewModel,
                                onBack = { nav = nav.pop() },
                                onOpen = { id -> nav = nav.push(Route.AnimPreview(id)) }
                            )

                            is Route.LogoPreview -> {
                                val entry = uiState.entries.firstOrNull { it.id == route.id }
                                if (entry != null) {
                                    val linkedAnim = remember(uiState.anims, entry) {
                                        viewModel.linkedAnim(entry.id, uiState)
                                    }
                                    LogoPreviewScreen(
                                        entry = entry,
                                        linkedAnim = linkedAnim,
                                        state = uiState,
                                        viewModel = viewModel,
                                        onBack = { nav = nav.pop() },
                                        onCompare = { nav = nav.push(Route.Compare(entry.id)) }
                                    )
                                } else {
                                    Box(Modifier.fillMaxSize())
                                }
                            }

                            is Route.AnimPreview -> {
                                val anim = uiState.anims.firstOrNull { it.id == route.id }
                                if (anim != null) {
                                    AnimPreviewScreen(anim = anim, state = uiState, viewModel = viewModel, onBack = { nav = nav.pop() })
                                } else {
                                    Box(Modifier.fillMaxSize())
                                }
                            }

                            is Route.Compare -> {
                                val entry = uiState.entries.firstOrNull { it.id == route.id }
                                if (entry != null) {
                                    CompareScreen(entry = entry, currentEntry = currentEntry, viewModel = viewModel, onBack = { nav = nav.pop() })
                                } else {
                                    Box(Modifier.fillMaxSize())
                                }
                            }

                            Route.Studio -> StudioScreen(
                                viewModel = viewModel,
                                onBack = { nav = nav.pop() },
                                onOpenDetail = { id ->
                                    viewModel.resetDetailState()
                                    nav = nav.pop().push(Route.LogoPreview(id))
                                }
                            )

                            Route.Credits -> CreditsScreen(onBack = { nav = nav.pop() })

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
            if (rootMissing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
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
                                    .clickable { (context as? Activity)?.finishAffinity() },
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
                                    .clickable { viewModel.refresh(fast = false) },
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
            }
        }
    } }
}

/** Plain holder so + bounds updates never trigger recomposition. */
private class BoundsHolder {
    var rect: Rect = Rect.Zero
}
