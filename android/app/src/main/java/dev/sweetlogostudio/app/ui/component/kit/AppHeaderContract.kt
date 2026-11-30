package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette

/**
 * Single shared layout contract across every screen (Home, Logo, Anim, Settings, Credits, Backup).
 * Guarantees pixel-exact frame continuity during root tab swipes and push transitions.
 */
object AppHeaderTokens {
    /** Exact iOS navigation bar height. */
    val Height: Dp = 52.dp

    /** Uniform horizontal inset for top bars and headers. */
    val HorizontalPadding: Dp = AppDimens.PageMargin // 16.dp

    /** Circular action button standard size (40 dp). */
    val ActionSize: Dp = 40.dp

    /** Collapsed / standard top bar title size (17 sp, semi-bold). */
    val TitleSize: TextUnit = 17.sp

    /** Large-title expanded size (34 sp, bold). */
    val LargeTitleSize: TextUnit = 34.sp
}

/**
 * Unified app header component conforming to [AppHeaderTokens].
 * Used by all screens so headers and action buttons never jump a single pixel relative to screen edges.
 */
@Composable
fun AppUnifiedTopBar(
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    title: @Composable () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
    showHairline: Boolean = false,
) {
    val palette = LocalAppPalette.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .headerSurface()
            .padding(top = statusTop),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(AppHeaderTokens.Height)
                .padding(horizontal = AppHeaderTokens.HorizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            if (leading != null) {
                Box(Modifier.align(Alignment.CenterStart)) { leading() }
            }
            Box(Modifier.align(Alignment.Center)) { title() }
            if (trailing != null) {
                Box(Modifier.align(Alignment.CenterEnd)) { trailing() }
            }
        }
        if (showHairline) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(AppDimens.Hairline)
                    .background(palette.hairline),
            )
        }
    }
}

/**
 * The header of a library tab: its categories as chips, with one round action at the top right.
 * Same height and surface as [AppUnifiedTopBar].
 */
@Composable
fun AppChipsTopBar(
    chips: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    showHairline: Boolean = false,
) {
    val palette = LocalAppPalette.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Column(modifier.fillMaxWidth().headerSurface().padding(top = statusTop)) {
        Row(
            Modifier.fillMaxWidth().height(AppHeaderTokens.Height),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) { chips() }
            Box(Modifier.padding(start = 8.dp, end = AppHeaderTokens.HorizontalPadding)) { trailing() }
        }
        // Always laid out, so showing it never moves the list.
        Box(
            Modifier
                .fillMaxWidth()
                .height(AppDimens.Hairline)
                .background(if (showHairline) palette.hairline else Color.Transparent),
        )
    }
}
