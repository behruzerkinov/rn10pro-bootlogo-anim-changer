package dev.sweetlogostudio.app.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.ui.component.motion.Skeleton
import dev.sweetlogostudio.app.ui.component.motion.SkeletonCrossfade
import dev.sweetlogostudio.app.ui.component.motion.appearOnce
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel

/** Gallery-style showcase: compact active logo and autoplaying boot animation cards with chips beneath. */
@Composable
fun HomeScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    onOpenLogo: () -> Unit = {},
    onOpenAnim: () -> Unit = {},
) {
    val home = remember(state.entries, state.anims, state.activeAnimId) { homeStateOf(state) }
    SkeletonCrossfade(
        value = if (state.loading) null else home,
        skeleton = {
            HomeColumns(modifier, contentPadding) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Skeleton(Modifier.widthIn(max = 128.dp).portraitCard())
                }
            }
        },
    ) { h ->
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = AppDimens.PageMargin),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.weight(1f).appearOnce(0),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        LogoShowcase(
                            h.logo,
                            viewModel,
                            Modifier.widthIn(max = 128.dp).portraitCard().clickable(onClick = onOpenLogo),
                        )
                    }
                    StatusChip("Logo", h.logoActive, Modifier.clickable(onClick = onOpenLogo))
                }
                Column(
                    Modifier.weight(1f).appearOnce(1),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        AnimShowcase(
                            h.anim,
                            viewModel,
                            Modifier.widthIn(max = 128.dp).portraitCard().clickable(onClick = onOpenAnim),
                            playing = active,
                        )
                    }
                    StatusChip("Animation", h.animActive, Modifier.clickable(onClick = onOpenAnim))
                }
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
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(2) {
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                slot()
                Spacer(Modifier.height(AppDimens.ChipHeight))
            }
        }
    }
}
