package dev.sweetlogostudio.app.ui.screen.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.ApplyProgress
import dev.sweetlogostudio.app.data.model.StepStatus
import dev.sweetlogostudio.app.ui.component.kit.IosProgress
import dev.sweetlogostudio.app.ui.component.motion.DrawCheck
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.AnimApplyState
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text

/** How long the success line stays before the buttons come back. */
internal const val APPLY_SUCCESS_HOLD_MS = 1800L

/** Phase of the inline apply area under a preview. */
internal enum class ApplyPhase { Idle, Running, Success, Failed }

internal fun logoApplyPhase(started: Boolean, progress: ApplyProgress?): ApplyPhase = when {
    !started || progress == null -> ApplyPhase.Idle
    progress.running -> ApplyPhase.Running
    progress.isSuccess -> ApplyPhase.Success
    else -> ApplyPhase.Failed
}

internal fun animApplyPhase(started: Boolean, animId: String, state: AnimApplyState?): ApplyPhase = when {
    !started || state == null || state.animId != animId -> ApplyPhase.Idle
    state.running -> ApplyPhase.Running
    state.success -> ApplyPhase.Success
    else -> ApplyPhase.Failed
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

/** Grouped Miuix card for option rows. */
@Composable
internal fun OptionsCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = AppDimens.CardRadius,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(color = LocalAppPalette.current.elevated),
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
