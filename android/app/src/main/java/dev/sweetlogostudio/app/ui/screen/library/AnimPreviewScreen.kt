package dev.sweetlogostudio.app.ui.screen.library

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sweetlogostudio.app.data.model.BootAnimEntry
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.ui.component.AnimLoopPlayer
import dev.sweetlogostudio.app.ui.component.kit.BackdropHost
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.AnimApplyState
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import java.io.File

internal fun animApplyPhase(started: Boolean, animId: String, state: AnimApplyState?): ApplyPhase = when {
    !started || state == null || state.animId != animId -> ApplyPhase.Idle
    state.running -> ApplyPhase.Running
    state.success -> ApplyPhase.Success
    else -> ApplyPhase.Failed
}

/**
 * Animation preview: looping [AnimLoopPlayer] (still frame until frames are extracted), one primary
 * Apply (→ [MainViewModel.applyBootAnim], unchanged root path) with inline minimal progress,
 * check + one line on success, auto-pop after 1.2 s.
 */
@Composable
fun AnimPreviewScreen(
    anim: BootAnimEntry,
    state: MainUiState,
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val applyState by viewModel.animApply.collectAsStateWithLifecycle()

    var started by remember(anim.id) { mutableStateOf(false) }
    val phase = animApplyPhase(started, anim.id, applyState)
    val latestBack by rememberUpdatedState(onBack)
    LaunchedEffect(phase) {
        if (phase == ApplyPhase.Success) {
            delay(APPLY_SUCCESS_POP_MS)
            viewModel.clearAnimApply()
            latestBack()
        }
    }

    val still by produceState<Bitmap?>(null, anim.id, anim.sha256) {
        value = viewModel.loadAnimPreviewBitmap(anim)
    }
    val frames by produceState(emptyList<File>(), anim.id, anim.sha256) {
        value = viewModel.loadAnimFrames(anim)
    }
    val active = anim.active || anim.id == state.activeAnimId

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
                PreviewFrame(Modifier.fillMaxWidth(0.58f)) {
                    BitmapFill(still)
                    if (frames.isNotEmpty()) {
                        AnimLoopPlayer(frames = frames, fps = anim.fps.coerceAtLeast(1), modifier = Modifier.matchParentSize())
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    anim.name,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(animSubtitle(anim, active), fontSize = 13.sp, color = palette.textSecondary)
                Spacer(Modifier.height(24.dp))
                ApplyArea(
                    phase = phase,
                    progress = null,
                    idleLabel = "Apply",
                    successLabel = applyState?.message?.ifBlank { null } ?: "Plays on next reboot",
                    runningLabel = "Setting boot animation",
                    errorMessage = applyState?.message,
                    onApply = {
                        viewModel.clearAnimApply()
                        started = true
                        viewModel.applyBootAnim(anim.id)
                    },
                )
            }
        },
        overlay = {
            PageTopBar(title = "Animation", onBack = onBack)
        },
    )
}
