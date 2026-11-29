package dev.sweetlogostudio.app.ui.screen.library

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.ApplyProgress
import dev.sweetlogostudio.app.data.model.BootAnimEntry
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.data.model.Slot13Default
import dev.sweetlogostudio.app.data.model.StepStatus
import dev.sweetlogostudio.app.ui.component.kit.AppRow
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.component.kit.AppSwitch
import dev.sweetlogostudio.app.ui.component.kit.BackdropHost
import dev.sweetlogostudio.app.ui.component.kit.IosProgress
import dev.sweetlogostudio.app.ui.component.motion.DrawCheck
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay

/** Delay between the success line and the automatic pop. */
internal const val APPLY_SUCCESS_POP_MS = 1200L

/** Phase of the inline apply area under a preview. */
internal enum class ApplyPhase { Idle, Running, Success, Failed }

internal fun logoApplyPhase(started: Boolean, progress: ApplyProgress?): ApplyPhase = when {
    !started || progress == null -> ApplyPhase.Idle
    progress.running -> ApplyPhase.Running
    progress.isSuccess -> ApplyPhase.Success
    else -> ApplyPhase.Failed
}

/**
 * Logo preview: big phone-frame image, the slot 1/3 option and linked-animation switch, one primary
 * Apply (→ [MainViewModel.applyLogo], unchanged root path) and Compare. Applying swaps the buttons
 * for an [IosProgress]; success draws a check with one line of text and pops after 1.2 s.
 */
@Composable
fun LogoPreviewScreen(
    entry: LogoEntry,
    linkedAnim: BootAnimEntry?,
    state: MainUiState,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onCompare: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var started by remember(entry.id) { mutableStateOf(false) }
    var slot13 by remember(state.deviceInfo.slot13Default) { mutableStateOf(state.deviceInfo.slot13Default) }
    var alsoAnim by remember(linkedAnim?.id) { mutableStateOf(linkedAnim != null) }
    var slotSheet by remember { mutableStateOf(false) }

    val phase = logoApplyPhase(started, state.applyProgress)
    val latestBack by rememberUpdatedState(onBack)
    LaunchedEffect(phase) {
        if (phase == ApplyPhase.Success) {
            delay(APPLY_SUCCESS_POP_MS)
            viewModel.clearApplyProgress()
            latestBack()
        }
    }

    val bitmap by produceState<Bitmap?>(null, entry.id, entry.imageSha) {
        value = viewModel.loadPreviewBitmap(entry)
    }
    val onPhone = entry.current || entry.id == state.deviceInfo.currentEntry

    BackdropHost(
        modifier = Modifier.fillMaxSize().background(palette.page),
        background = {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppDimens.PageMargin)
                    .padding(top = statusTop + 64.dp, bottom = navBottom + 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PreviewFrame(Modifier.fillMaxWidth(0.58f)) { BitmapFill(bitmap, ContentScale.Fit) }
                Spacer(Modifier.height(20.dp))
                Text(
                    entry.name,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    if (onPhone) "${entry.sourceLabel} · On phone" else entry.sourceLabel,
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                )
                Spacer(Modifier.height(24.dp))

                if (phase == ApplyPhase.Idle || phase == ApplyPhase.Failed) {
                    OptionsCard {
                        AppRow(
                            title = "Fastboot & Destroyed",
                            trailing = { Text(slot13.label, fontSize = 15.sp, color = palette.textSecondary, maxLines = 1) },
                            onClick = { slotSheet = true },
                        )
                        if (linkedAnim != null) {
                            InsetHairline()
                            AppRow(
                                title = "Also set boot animation",
                                trailing = { AppSwitch(checked = alsoAnim, onCheckedChange = { alsoAnim = it }) },
                            )
                        }
                    }
                    Spacer(Modifier.height(AppDimens.CardGap))
                }

                ApplyArea(
                    phase = phase,
                    progress = state.applyProgress,
                    idleLabel = if (state.deviceInfo.dryRun) "Simulate apply" else "Apply",
                    successLabel = "Applied. Reboot to see it.",
                    onApply = {
                        viewModel.clearApplyProgress()
                        started = true
                        viewModel.applyLogo(entryId = entry.id, slot13 = slot13, alsoApplyBootAnim = alsoAnim)
                    },
                    secondary = { SecondaryPillButton(text = "Compare", onClick = onCompare) },
                )
            }
        },
        overlay = {
            PageTopBar(title = "Logo", onBack = onBack)
            Slot13Sheet(
                visible = slotSheet,
                selected = slot13,
                onSelect = {
                    slot13 = it
                    slotSheet = false
                },
                onDismiss = { slotSheet = false },
            )
        },
    )
}

/** Fastboot/Destroyed slot choice. Self-contained so it can move to the shared root sheet host. */
@Composable
internal fun Slot13Sheet(
    visible: Boolean,
    selected: Slot13Default,
    onSelect: (Slot13Default) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalAppPalette.current
    AppSheet(visible = visible, onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                "Fastboot & Destroyed screens",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                modifier = Modifier.padding(horizontal = AppDimens.PageMargin, vertical = 8.dp),
            )
            Slot13Default.entries.forEach { option ->
                AppRow(
                    title = option.label,
                    trailing = if (option == selected) {
                        { Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = palette.textPrimary) }
                    } else {
                        null
                    },
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}

/**
 * The shared minimal apply area: primary button (+ optional secondary) when idle, a thin
 * [IosProgress] while running, a drawn check and one line on success, and an error line with
 * "Try again" on failure.
 */
@Composable
internal fun ApplyArea(
    phase: ApplyPhase,
    progress: ApplyProgress?,
    idleLabel: String,
    successLabel: String,
    onApply: () -> Unit,
    secondary: (@Composable () -> Unit)? = null,
    runningLabel: String? = null,
    errorMessage: String? = null,
) {
    val palette = LocalAppPalette.current
    AnimatedContent(
        targetState = phase,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
        label = "applyArea",
        modifier = Modifier.fillMaxWidth(),
    ) { p ->
        Column(
            Modifier.fillMaxWidth().heightIn(min = 52.dp),
            verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (p) {
                ApplyPhase.Idle -> {
                    PrimaryPillButton(text = idleLabel, onClick = onApply)
                    secondary?.invoke()
                }

                ApplyPhase.Running -> {
                    val label = runningLabel
                        ?: progress?.steps?.firstOrNull { it.status == StepStatus.Running }?.label
                        ?: "Preparing"
                    IosProgress(
                        progress = progress?.progress,
                        label = label,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, start = 8.dp, end = 8.dp),
                    )
                }

                ApplyPhase.Success -> {
                    Row(
                        Modifier.padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DrawCheck(visible = true, color = palette.textPrimary, modifier = Modifier.size(22.dp))
                        Text(successLabel, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary, maxLines = 1)
                    }
                }

                ApplyPhase.Failed -> {
                    Text(
                        text = errorMessage ?: progress?.resultMessage ?: "Apply failed",
                        fontSize = 13.sp,
                        color = palette.destructive,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    PrimaryPillButton(text = "Try again", onClick = onApply)
                }
            }
        }
    }
}

/** Grouped card for option rows. */
@Composable
internal fun OptionsCard(content: @Composable () -> Unit) {
    val palette = LocalAppPalette.current
    val shape = RoundedCornerShape(AppDimens.CardRadius)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card, shape)
            .border(AppDimens.Hairline, palette.hairline, shape),
    ) { content() }
}

@Composable
internal fun InsetHairline() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = AppDimens.CardPadding)
            .height(AppDimens.Hairline)
            .background(LocalAppPalette.current.hairline),
    )
}
