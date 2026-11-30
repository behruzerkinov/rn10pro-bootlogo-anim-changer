package dev.sweetlogostudio.app.ui.editor

import android.app.Activity
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel as composeViewModel
import dev.sweetlogostudio.app.core.codec.LogoFormat
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.data.model.PillKind
import dev.sweetlogostudio.app.ui.component.kit.IosOverscrollFactory
import dev.sweetlogostudio.app.ui.component.kit.LocalBlurBackdrop
import dev.sweetlogostudio.app.ui.component.kit.PillTabs
import dev.sweetlogostudio.app.ui.theme.DarkPalette
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.miuixColorsOf
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val PanelHeight = 188.dp

private enum class EditorSheet { None, Discard, Add, Sticker }

/**
 * iOS Photos style editor for one logo picture, on a black canvas. Saving always creates a new
 * library logo; the source is left alone and nothing is ever applied to the phone.
 * [onClose] is called after the exit animation.
 */
@Composable
fun PhotoEditorScreen(entry: LogoEntry, viewModel: MainViewModel, onClose: () -> Unit) {
    val store = composeViewModel<EditorSession>(key = "photo-editor")
    val session = remember(store, entry.id) { store.apply { bind(entry.id) } }
    val scope = rememberCoroutineScope()
    val stage = remember { EditorStage(scope) }
    val context = LocalContext.current
    val typefaces = remember { EditorTypefaces(context.assets) }

    // The small preview starts the zoom at once; the full picture replaces it when it arrives.
    var preview by remember(entry.id) { mutableStateOf<Bitmap?>(null) }
    var full by remember(entry.id) { mutableStateOf<Bitmap?>(null) }
    // Bitmaps belong to the app's caches: they are never recycled here.
    val source = full ?: preview
    val renderer = remember(source) { source?.takeIf { !it.isRecycled }?.let { EditRenderer(it, typefaces) } }

    var sheet by remember { mutableStateOf(EditorSheet.None) }
    var textDraft by remember { mutableStateOf<TextDraft?>(null) }

    fun close() {
        if (stage.closing) return
        stage.closing = true
        stage.showOriginal = false
        stage.releaseZoom()
        sheet = EditorSheet.None
        textDraft = null
        session.selectedId = null
        scope.launch {
            launch { stage.crop.animateTo(0f, StageSpring) }
            stage.enter.animateTo(0f, StageSpring)
            onClose()
        }
    }

    LaunchedEffect(entry.id) {
        launch { preview = loadOrNull { viewModel.loadPreviewBitmap(entry) } }
        val loaded = loadOrNull { entry.slots.firstOrNull()?.let { viewModel.loadSlotBitmap(it) } }
            ?: loadOrNull { viewModel.loadPreviewBitmap(entry) }
        if (loaded == null) {
            viewModel.showPill("Cannot open this picture", PillKind.Error)
            close()
        } else {
            full = loaded
        }
    }
    val ready = renderer != null
    LaunchedEffect(ready) {
        if (ready && !stage.closing) stage.enter.animateTo(1f, StageSpring)
    }
    val cropping = session.mode == EditorMode.Crop
    LaunchedEffect(cropping) {
        stage.releaseZoom()
        if (!stage.closing) stage.crop.animateTo(if (cropping) 1f else 0f, StageSpring)
    }

    // A save runs in the ViewModel; this only waits for it (also after the activity is rebuilt).
    LaunchedEffect(session.saving) {
        val job = session.saving ?: return@LaunchedEffect
        val saved = job.await()
        if (saved) close()
        session.saving = null
    }

    fun dirty() = !session.doc.isUntouched

    fun requestCancel() {
        if (stage.closing || session.saving != null) return
        if (dirty()) sheet = EditorSheet.Discard else close()
    }

    fun save() {
        val picture = full
        if (stage.closing || session.saving != null || picture == null) return
        if (!dirty()) {
            close()
            return
        }
        session.selectedId = null
        val doc = session.history.commit().present
        session.saving = viewModel.saveEditedLogo(
            name = editedLogoName(entry.name),
            sourceFile = entry.sourceFile.ifBlank { entry.name },
        ) {
            // A renderer of its own: this runs off the main thread.
            EditRenderer(picture, typefaces).export(doc, LogoFormat.BMP_WIDTH, LogoFormat.BMP_HEIGHT)
        }
    }

    // ---- Objects and text ----

    fun addItem(content: ItemContent, outputScale: Float = 1f) {
        val target = renderer ?: return
        val geometry = target.geometry(session.doc.crop, OUTPUT_W, OUTPUT_H)
        val doc = session.doc
        // Successive additions step down a little instead of hiding each other.
        val nudge = (doc.items.size % 5) * OUTPUT_W * 0.05f
        val item = geometry.placeItem(
            id = doc.nextItemId(),
            content = content,
            at = Pt(OUTPUT_W / 2f + nudge, OUTPUT_H / 2f + nudge),
            outputScale = outputScale * OUTPUT_W / target.sourceWidth,
        )
        session.edit { it.copy(items = it.items + item) }
        session.selectedId = item.id
    }

    /** Item size as seen in the output, 1 = the size a new item gets. */
    fun shownSize(item: MarkItem): Float {
        val target = renderer ?: return 1f
        val geometry = target.geometry(session.doc.crop, OUTPUT_W, OUTPUT_H)
        return geometry.itemScale(item) * target.sourceWidth / OUTPUT_W
    }

    fun editText(item: MarkItem) {
        val content = item.content as? ItemContent.Text ?: return
        session.selectedId = item.id
        textDraft = TextDraft(item.id, content, shownSize(item))
    }

    fun newText() {
        sheet = EditorSheet.None
        textDraft = TextDraft(null, ItemContent.Text("", session.penColor), 1f)
    }

    fun commitText() {
        val draft = textDraft ?: return
        textDraft = null
        val blank = draft.content.text.isBlank()
        val id = draft.itemId
        if (id == null) {
            if (!blank) addItem(draft.content, draft.size)
        } else if (blank) {
            session.selectedId = null
            session.edit { it.removeItem(id) }
        } else {
            val old = session.doc.item(id) ?: return
            val before = shownSize(old)
            // The scale only changes when the size slider moved (its range is narrower than pinch's).
            val scale = if (draft.size == draft.initialSize || before <= 0f) {
                old.scale
            } else {
                old.scale * draft.size / before
            }
            session.edit { it.replaceItem(old.copy(content = draft.content, scale = scale)) }
        }
    }

    fun addShape(kind: ShapeKind) {
        sheet = EditorSheet.None
        val (width, height) = when (kind) {
            ShapeKind.Line, ShapeKind.Arrow -> 0.5f to 0.1f
            ShapeKind.Rectangle -> 0.5f to 0.32f
            ShapeKind.Ellipse -> 0.42f to 0.42f
            ShapeKind.Bubble -> 0.56f to 0.4f
        }
        addItem(ItemContent.Shape(kind, session.penColor, width, height, stroke = 0.014f))
    }

    BackHandler {
        when {
            stage.closing -> Unit
            textDraft != null -> commitText()
            sheet != EditorSheet.None -> sheet = EditorSheet.None
            session.mode == EditorMode.Markup && session.selectedId != null -> session.selectedId = null
            else -> requestCancel()
        }
        Unit
    }

    LightSystemBarIcons()

    // The editor is always dark; its sheets (below, outside) follow the app theme.
    EditorTheme {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                // Hit-testable, so no touch reaches the pages underneath. It must not consume:
                // that would cancel the scrolls and sliders inside it.
                .pointerInput(Unit) {},
        ) {
            EditorPicture(renderer, session, stage, hiddenItem = { textDraft?.itemId })

            Column(Modifier.fillMaxSize()) {
                TopBar(
                    session = session,
                    stage = stage,
                    canSave = full != null,
                    onCancel = ::requestCancel,
                    onSave = ::save,
                    modifier = Modifier.graphicsLayer {
                        val e = stage.enter.value.coerceIn(0f, 1f)
                        alpha = e
                        translationY = -(1f - e) * 32.dp.toPx()
                    },
                )

                // Drawing near the edges must not turn into the system's back swipe.
                val handsOn = session.mode == EditorMode.Markup || session.mode == EditorMode.Crop
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .onGloballyPositioned {
                            val bounds = it.boundsInParent()
                            if (stage.area != bounds) stage.area = bounds
                        }
                        .then(if (handsOn) Modifier.systemGestureExclusion() else Modifier)
                        .editorGestures(renderer, session, stage, onEditText = ::editText),
                    contentAlignment = Alignment.Center,
                ) {
                    if (renderer == null) InfiniteProgressIndicator()
                }

                Column(
                    Modifier
                        .graphicsLayer {
                            val e = stage.enter.value.coerceIn(0f, 1f)
                            alpha = e
                            translationY = (1f - e) * 64.dp.toPx()
                        }
                        .navigationBarsPadding()
                        .padding(bottom = 8.dp),
                ) {
                    Box(Modifier.fillMaxWidth().height(PanelHeight)) {
                        Crossfade(session.mode, animationSpec = tween(180), label = "editor-panel") { mode ->
                            when (mode) {
                                EditorMode.Adjust -> AdjustPanel(session)
                                EditorMode.Filters -> FiltersPanel(session, source, typefaces)
                                EditorMode.Crop -> CropPanel(session, stage, renderer)
                                EditorMode.Markup -> MarkupPanel(
                                    session = session,
                                    renderer = renderer,
                                    onAdd = { sheet = EditorSheet.Add },
                                    onEditText = ::editText,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    PillTabs(
                        labels = EditorMode.entries.map { it.label },
                        selectedIndex = session.mode.ordinal,
                        onSelect = { index ->
                            if (!stage.closing && session.saving == null) {
                                val next = EditorMode.entries[index]
                                if (next != EditorMode.Markup) session.selectedId = null
                                session.mode = next
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }

            textDraft?.let { TextEditorOverlay(it, onDone = ::commitText) }

            if (session.saving != null && !stage.closing) SavingCover()
        }
    }

    DiscardSheet(
        visible = sheet == EditorSheet.Discard,
        onDismiss = { sheet = EditorSheet.None },
        onDiscard = {
            session.revert()
            close()
        },
    )
    AddMarkupSheet(
        visible = sheet == EditorSheet.Add,
        onDismiss = { if (sheet == EditorSheet.Add) sheet = EditorSheet.None },
        onText = ::newText,
        onSticker = { sheet = EditorSheet.Sticker },
        onShape = ::addShape,
    )
    StickerSheet(
        visible = sheet == EditorSheet.Sticker,
        onDismiss = { if (sheet == EditorSheet.Sticker) sheet = EditorSheet.None },
        onPick = { emoji ->
            sheet = EditorSheet.None
            addItem(ItemContent.Emoji(emoji))
        },
    )

    ClearSessionOnLeave(session)
}

private suspend fun loadOrNull(load: suspend () -> Bitmap?): Bitmap? = try {
    load()
} catch (c: CancellationException) {
    throw c
} catch (_: Throwable) {
    null
}

/** The edit is dropped when the editor leaves for good, kept across an activity rebuild. */
@Composable
private fun ClearSessionOnLeave(session: EditorSession) {
    val context = LocalContext.current
    DisposableEffect(session) {
        onDispose {
            if ((context as? Activity)?.isChangingConfigurations != true) session.clear()
        }
    }
}

@Composable
private fun LightSystemBarIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val status = controller?.isAppearanceLightStatusBars
        val navigation = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            controller?.let {
                if (status != null) it.isAppearanceLightStatusBars = status
                if (navigation != null) it.isAppearanceLightNavigationBars = navigation
            }
        }
    }
}

@Composable
private fun EditorTheme(content: @Composable () -> Unit) {
    val colors = remember { miuixColorsOf(DarkPalette, true) }
    CompositionLocalProvider(
        LocalAppPalette provides DarkPalette,
        LocalBlurBackdrop provides null,
    ) {
        MiuixTheme(colors = colors, textStyles = MiuixTheme.textStyles) {
            CompositionLocalProvider(
                LocalContentColor provides DarkPalette.textPrimary,
                LocalOverscrollFactory provides IosOverscrollFactory,
                content = content,
            )
        }
    }
}

/** Cancel, undo / redo, and Save (Done while nothing has changed). */
@Composable
private fun TopBar(
    session: EditorSession,
    stage: EditorStage,
    canSave: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val canUndo by remember { derivedStateOf { session.history.canUndo } }
    val canRedo by remember { derivedStateOf { session.history.canRedo } }
    val dirty by remember { derivedStateOf { !session.doc.isUntouched } }
    Row(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        EditorPill("Cancel", onClick = onCancel)
        Spacer(Modifier.weight(1f))
        EditorIconButton(
            Icons.AutoMirrored.Rounded.Undo,
            "Undo",
            onClick = {
                stage.releaseZoom()
                session.undo()
            },
            enabled = canUndo,
        )
        EditorIconButton(
            Icons.AutoMirrored.Rounded.Redo,
            "Redo",
            onClick = {
                stage.releaseZoom()
                session.redo()
            },
            enabled = canRedo,
        )
        Spacer(Modifier.weight(1f))
        EditorPill(
            text = if (dirty) "Save" else "Done",
            onClick = onSave,
            filled = true,
            enabled = !dirty || canSave,
        )
    }
}

@Composable
private fun SavingCover() {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .pointerInput(Unit) {
                awaitEachGesture {
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfiniteProgressIndicator()
            Text("Saving…", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}
