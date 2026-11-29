package dev.sweetlogostudio.app.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.ui.component.kit.LocalRootSheets
import dev.sweetlogostudio.app.ui.component.motion.Skeleton
import dev.sweetlogostudio.app.ui.component.motion.SkeletonCrossfade
import dev.sweetlogostudio.app.ui.component.motion.appearOnce
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel

private const val TURN_OFF_SHEET = "anim-turn-off"

/** The active boot animation looping in one centred phone-screen card, with a "Turn off" action. */
@Composable
fun AnimTabScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    active: Boolean = true,
) {
    val palette = LocalAppPalette.current
    val sheets = LocalRootSheets.current
    val anim = remember(state.anims, state.activeAnimId) { homeStateOf(state).anim }

    SkeletonCrossfade(
        value = if (state.loading) null else anim?.id ?: "",
        skeleton = {
            Column(
                modifier.fillMaxSize().padding(contentPadding).padding(horizontal = AppDimens.PageMargin),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
            ) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Skeleton(Modifier.portraitCard())
                }
                Skeleton(Modifier.fillMaxWidth(0.5f).padding(vertical = 8.dp))
            }
        },
    ) {
        Column(
            modifier.fillMaxSize().padding(contentPadding).padding(horizontal = AppDimens.PageMargin),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth().appearOnce(0), contentAlignment = Alignment.Center) {
                AnimShowcase(anim, viewModel, Modifier.portraitCard(), playing = active)
            }
            if (anim != null) {
                Text(
                    text = anim.name,
                    fontSize = 15.sp,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                PillButton(text = "Turn off", onClick = {
                    sheets.show(TURN_OFF_SHEET) { dismiss ->
                        Column(
                            Modifier.padding(AppDimens.PageMargin),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
                        ) {
                            Text("Turn off animation?", fontSize = 17.sp, color = palette.textPrimary, maxLines = 1)
                            Text(
                                "The ROM animation plays on the next boot.",
                                fontSize = 13.sp,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            PillButton(text = "Turn off", destructive = true, onClick = {
                                dismiss()
                                viewModel.turnOffBootAnim()
                            })
                            PillButton(text = "Cancel", onClick = dismiss)
                        }
                    }
                })
            }
        }
    }
}
