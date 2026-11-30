package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.data.model.PillKind
import dev.sweetlogostudio.app.data.model.Slot13Default
import dev.sweetlogostudio.app.ui.component.kit.AppRow
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.component.kit.AppSwitch
import dev.sweetlogostudio.app.ui.screen.library.APPLY_SUCCESS_HOLD_MS
import dev.sweetlogostudio.app.ui.screen.library.ApplyArea
import dev.sweetlogostudio.app.ui.screen.library.ApplyPhase
import dev.sweetlogostudio.app.ui.screen.library.CircleIconButton
import dev.sweetlogostudio.app.ui.screen.library.DeleteConfirmSheet
import dev.sweetlogostudio.app.ui.screen.library.InsetHairline
import dev.sweetlogostudio.app.ui.screen.library.OptionsCard
import dev.sweetlogostudio.app.ui.screen.library.PrimaryPillButton
import dev.sweetlogostudio.app.ui.screen.library.SecondaryPillButton
import dev.sweetlogostudio.app.ui.screen.library.animApplyPhase
import dev.sweetlogostudio.app.ui.screen.library.logoApplyPhase
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

private const val SHARE_FAILED = "Couldn't share this picture"

private enum class ViewerSheet { None, Options, Info, Delete, TurnOff }

/** Top bar; video controls, filmstrip, apply area and toolbar below. Fades in at the end of the zoom and out with drag/immersive. */
@Composable
internal fun BoxScope.ViewerChrome(
    gallery: GalleryState,
    items: List<GalleryItem>,
    current: GalleryItem,
    filmstrip: FilmstripState,
    thumbs: ThumbStore,
    state: MainUiState,
    viewModel: MainViewModel,
    onSheetOpen: (Boolean) -> Unit,
    video: State<VideoClip?>,
    onCompare: (String) -> Unit,
    onEdit: (String) -> Unit,
) {
    var sheet by remember { mutableStateOf(ViewerSheet.None) }
    LaunchedEffect(sheet) { onSheetOpen(sheet != ViewerSheet.None) }
    // Held here, not with the buttons: immersive mode removes those, and neither the chosen options,
    // a running apply nor an open sheet may be lost with them.
    var startedId by remember { mutableStateOf<String?>(null) }
    val linkedAnim = remember(state.anims, current.id) { current.logo?.let { viewModel.linkedAnim(it.id, state) } }
    var slot13 by remember(state.deviceInfo.slot13Default) { mutableStateOf(state.deviceInfo.slot13Default) }
    var alsoAnim by remember(linkedAnim?.id) { mutableStateOf(linkedAnim != null) }

    // Held here too: hiding the chrome while a picture is being written must not drop the share.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }
    val latestId by rememberUpdatedState(current.id)

    fun share() {
        if (sharing) return
        val item = current
        // What is shared is what is on screen, so a video stops on it.
        val clip = video.value?.takeIf { it.id == item.id }
        clip?.state?.pause()
        val frame = clip?.state?.frame ?: 0
        sharing = true
        scope.launch {
            try {
                val file = exportPicture(context, item, frame, viewModel)
                // Moved on while it was being written: no share sheet out of nowhere.
                if (latestId != item.id || gallery.closing) return@launch
                if (file == null) {
                    viewModel.showPill(SHARE_FAILED, PillKind.Error)
                } else {
                    sharePicture(context, file)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                viewModel.showPill(SHARE_FAILED, PillKind.Error)
            } finally {
                sharing = false
            }
        }
    }

    // Fully faded chrome leaves composition, so invisible buttons can never be tapped.
    val present by remember { derivedStateOf { gallery.immersive.value < 0.98f } }
    if (present) {
        val fade = Modifier.graphicsLayer {
            alpha = ((gallery.progress.value - 0.4f) / 0.6f).coerceIn(0f, 1f) *
                (1f - gallery.dragFraction() * 5f).coerceIn(0f, 1f) *
                (1f - gallery.immersive.value).coerceIn(0f, 1f)
        }
        TopBar(
            current = current,
            onBack = { gallery.close() },
            modifier = Modifier.align(Alignment.TopCenter).then(fade),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .then(fade)
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            current.anim?.let { anim -> VideoControls(video.value?.takeIf { it.id == current.id }, anim) }
            Filmstrip(filmstrip, items, thumbs, viewModel, enabled = !gallery.closing)
            ViewerActions(
                current = current,
                state = state,
                viewModel = viewModel,
                started = startedId == current.id,
                onStarted = { startedId = it },
                slot13 = slot13,
                alsoAnim = alsoAnim,
                onSheet = { sheet = it },
            )
            ViewerToolbar(
                current = current,
                onShare = ::share,
                onInfo = { sheet = ViewerSheet.Info },
                onEdit = { onEdit(current.id) },
                onCompare = { onCompare(current.id) },
                onDelete = { sheet = ViewerSheet.Delete },
            )
        }
    }

    ViewerSheets(
        current = current,
        viewModel = viewModel,
        sheet = sheet,
        onSheet = { sheet = it },
        hasLinkedAnim = linkedAnim != null,
        slot13 = slot13,
        onSlot13 = { slot13 = it },
        alsoAnim = alsoAnim,
        onAlsoAnim = { alsoAnim = it },
    )
}

@Composable
private fun TopBar(current: GalleryItem, onBack: () -> Unit, modifier: Modifier) {
    val palette = LocalAppPalette.current
    val zone = ZoneId.systemDefault()
    val dateLine = viewerDateLine(current, LocalDate.now(zone), zone)
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = AppDimens.PageMargin, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Back", onClick = onBack)
        Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                current.title,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(dateLine, fontSize = 12.sp, lineHeight = 16.sp, color = palette.textSecondary, maxLines = 1)
        }
        // Balances the back button, so the title stays centred on the screen.
        Spacer(Modifier.size(AppDimens.IconButton))
    }
}

/** The bottom toolbar of iOS Photos: round buttons spread across the width. */
@Composable
private fun ViewerToolbar(
    current: GalleryItem,
    onShare: () -> Unit,
    onInfo: () -> Unit,
    onEdit: () -> Unit,
    onCompare: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageMargin),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(Icons.Rounded.IosShare, "Share", onClick = onShare)
        CircleIconButton(Icons.Outlined.Info, "Info", onClick = onInfo)
        if (current.logo != null) {
            CircleIconButton(Icons.Rounded.Edit, "Edit", onClick = onEdit)
            CircleIconButton(Icons.Rounded.Compare, "Compare with the phone", onClick = onCompare)
        }
        if (current.deletable) {
            CircleIconButton(Icons.Rounded.DeleteOutline, "Delete", onClick = onDelete)
        }
    }
}

@Composable
private fun ViewerActions(
    current: GalleryItem,
    state: MainUiState,
    viewModel: MainViewModel,
    started: Boolean,
    onStarted: (String?) -> Unit,
    slot13: Slot13Default,
    alsoAnim: Boolean,
    onSheet: (ViewerSheet) -> Unit,
) {
    val palette = LocalAppPalette.current
    val animApply by viewModel.animApply.collectAsStateWithLifecycle()
    val phase = if (current.logo != null) {
        logoApplyPhase(started, state.applyProgress)
    } else {
        animApplyPhase(started, current.id, animApply)
    }
    LaunchedEffect(phase) {
        if (phase == ApplyPhase.Success) {
            delay(APPLY_SUCCESS_HOLD_MS)
            viewModel.clearApplyProgress()
            viewModel.clearAnimApply()
            onStarted(null)
        }
    }

    fun apply() {
        onStarted(current.id)
        if (current.logo != null) {
            viewModel.clearApplyProgress()
            viewModel.applyLogo(entryId = current.id, slot13 = slot13, alsoApplyBootAnim = alsoAnim)
        } else {
            viewModel.clearAnimApply()
            viewModel.applyBootAnim(current.id)
        }
    }

    Row(
        Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageMargin),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (current.logo != null) {
            CircleIconButton(Icons.Rounded.Tune, "Apply options") { onSheet(ViewerSheet.Options) }
        }
        Box(Modifier.weight(1f)) {
            if (current.anim != null && current.isCurrent && phase == ApplyPhase.Idle) {
                SecondaryPillButton("Turn off animation", textColor = palette.destructive, onClick = { onSheet(ViewerSheet.TurnOff) })
            } else {
                ApplyArea(
                    phase = phase,
                    progress = if (current.logo != null) state.applyProgress else null,
                    idleLabel = when {
                        current.anim != null -> "Use this animation"
                        state.deviceInfo.dryRun -> "Simulate apply"
                        current.isCurrent -> "Apply again"
                        else -> "Apply logo"
                    },
                    successLabel = if (current.logo != null) "Applied. Reboot to see it." else "Plays on next reboot",
                    runningLabel = if (current.anim != null) "Setting boot animation" else null,
                    errorMessage = if (current.anim != null) animApply?.message else null,
                    onApply = ::apply,
                )
            }
        }
        // Balances the options button, so a logo's apply button stays centred.
        if (current.logo != null) {
            Spacer(Modifier.size(AppDimens.IconButton))
        }
    }
}

@Composable
private fun ViewerSheets(
    current: GalleryItem,
    viewModel: MainViewModel,
    sheet: ViewerSheet,
    onSheet: (ViewerSheet) -> Unit,
    hasLinkedAnim: Boolean,
    slot13: Slot13Default,
    onSlot13: (Slot13Default) -> Unit,
    alsoAnim: Boolean,
    onAlsoAnim: (Boolean) -> Unit,
) {
    val palette = LocalAppPalette.current
    val kind = if (current.logo != null) GalleryKind.Logo else GalleryKind.Anim
    ViewerInfoSheet(
        visible = sheet == ViewerSheet.Info,
        current = current,
        viewModel = viewModel,
        onDismiss = { onSheet(ViewerSheet.None) },
    )

    DeleteConfirmSheet(
        visible = sheet == ViewerSheet.Delete,
        count = 1,
        noun = { n -> deleteNoun(kind, n) },
        note = deleteNote(kind),
        onConfirm = {
            onSheet(ViewerSheet.None)
            if (current.logo != null) viewModel.deleteLogo(current.id) else viewModel.deleteBootAnim(current.id)
        },
        onDismiss = { onSheet(ViewerSheet.None) },
    )

    AppSheet(visible = sheet == ViewerSheet.TurnOff, onDismiss = { onSheet(ViewerSheet.None) }) {
        Column(
            Modifier.padding(horizontal = AppDimens.PageMargin).padding(bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
        ) {
            Text("Turn off animation?", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            Text("The ROM animation plays on the next boot.", fontSize = 13.sp, color = palette.textSecondary)
            SecondaryPillButton("Turn off", textColor = palette.destructive, onClick = {
                onSheet(ViewerSheet.None)
                viewModel.turnOffBootAnim()
            })
            PrimaryPillButton("Cancel", onClick = { onSheet(ViewerSheet.None) })
        }
    }

    AppSheet(visible = sheet == ViewerSheet.Options, onDismiss = { onSheet(ViewerSheet.None) }) {
        Column(
            Modifier.padding(horizontal = AppDimens.PageMargin).padding(bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
        ) {
            Text("Fastboot & Destroyed screens", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            OptionsCard {
                Slot13Default.entries.forEachIndexed { index, option ->
                    if (index > 0) InsetHairline()
                    AppRow(
                        title = option.label,
                        trailing = if (option == slot13) {
                            { Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = palette.textPrimary) }
                        } else {
                            null
                        },
                        onClick = { onSlot13(option) },
                    )
                }
            }
            if (hasLinkedAnim) {
                OptionsCard {
                    AppRow(
                        title = "Also set boot animation",
                        trailing = { AppSwitch(checked = alsoAnim, onCheckedChange = onAlsoAnim) },
                    )
                }
            }
            PrimaryPillButton("Done", onClick = { onSheet(ViewerSheet.None) })
        }
    }
}
