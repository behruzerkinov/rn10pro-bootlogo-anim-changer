package dev.sweetlogostudio.app.ui.screen

import androidx.compose.runtime.Immutable
import dev.sweetlogostudio.app.data.model.BootAnimEntry
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.data.model.MainUiState

/** What the Home showcase displays: the active logo and the active boot animation. */
@Immutable
data class HomeState(
    val logo: LogoEntry?,
    val anim: BootAnimEntry?,
    val logoActive: Boolean,
    val animActive: Boolean,
)

fun homeStateOf(ui: MainUiState): HomeState {
    val logo = ui.entries.firstOrNull { it.current }
    val anim = ui.anims.firstOrNull { it.id == ui.activeAnimId }
    return HomeState(
        logo = logo,
        anim = anim,
        logoActive = logo != null && logo.source != "original",
        animActive = anim != null,
    )
}
