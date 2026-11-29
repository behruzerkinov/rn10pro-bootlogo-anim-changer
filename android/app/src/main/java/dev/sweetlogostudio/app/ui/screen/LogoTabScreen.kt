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
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.ui.component.motion.Skeleton
import dev.sweetlogostudio.app.ui.component.motion.SkeletonCrossfade
import dev.sweetlogostudio.app.ui.component.motion.appearOnce
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel

/** The current logo as one centred phone-screen card, its source on a single line at the bottom. */
@Composable
fun LogoTabScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    active: Boolean = true,
) {
    val palette = LocalAppPalette.current
    val logo = remember(state.entries) { homeStateOf(state).logo }
    SkeletonCrossfade(
        value = if (state.loading) null else LogoTabContent(logo),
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
    ) { content ->
        Column(
            modifier.fillMaxSize().padding(contentPadding).padding(horizontal = AppDimens.PageMargin),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth().appearOnce(0), contentAlignment = Alignment.Center) {
                LogoShowcase(content.logo, viewModel, Modifier.portraitCard())
            }
            Text(
                text = sourceLine(content.logo),
                fontSize = 13.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private data class LogoTabContent(val logo: LogoEntry?)

/** "Built-in · file.png", or just the label when no source file is recorded. */
internal fun sourceLine(logo: LogoEntry?): String = when {
    logo == null -> "No logo"
    logo.sourceFile.isBlank() -> logo.sourceLabel
    else -> "${logo.sourceLabel} · ${logo.sourceFile}"
}
