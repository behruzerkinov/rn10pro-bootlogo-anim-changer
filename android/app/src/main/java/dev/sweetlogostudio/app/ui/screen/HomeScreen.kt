package dev.sweetlogostudio.app.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.ui.component.motion.Skeleton
import dev.sweetlogostudio.app.ui.component.motion.SkeletonCrossfade
import dev.sweetlogostudio.app.ui.component.motion.appearOnce
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel

/** Gallery-style showcase: active logo and boot animation as two phone-screen cards, chips beneath. */
@Composable
fun HomeScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    active: Boolean = true,
) {
    val home = remember(state.entries, state.anims, state.activeAnimId) { homeStateOf(state) }
    SkeletonCrossfade(
        value = if (state.loading) null else home,
        skeleton = {
            HomeColumns(modifier, contentPadding) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Skeleton(Modifier.portraitCard())
                }
            }
        },
    ) { h ->
        Row(
            modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = AppDimens.PageMargin),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
        ) {
            Column(
                Modifier.weight(1f).fillMaxSize().appearOnce(0),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
            ) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    LogoShowcase(h.logo, viewModel, Modifier.portraitCard())
                }
                StatusChip("Logo", h.logoActive)
            }
            Column(
                Modifier.weight(1f).fillMaxSize().appearOnce(1),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
            ) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AnimShowcase(h.anim, viewModel, Modifier.portraitCard(), playing = active)
                }
                StatusChip("Animation", h.animActive)
            }
        }
    }
}

/** Skeleton layout: two columns, each filled by [slot] plus a chip-height placeholder. */
@Composable
private fun HomeColumns(modifier: Modifier, contentPadding: PaddingValues, slot: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Row(
        modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = AppDimens.PageMargin),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
    ) {
        repeat(2) {
            Column(
                Modifier.weight(1f).fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
            ) {
                slot()
                Spacer(Modifier.height(AppDimens.ChipHeight))
            }
        }
    }
}
