package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.AppPalette
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.LocalSurfaceMode
import dev.sweetlogostudio.app.ui.theme.SurfaceMode
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

/** The layer that chrome in the current scope may blur; null = render opaque. */
val LocalBlurBackdrop = staticCompositionLocalOf<Backdrop?> { null }

internal val AppPalette.isDark: Boolean get() = page.luminance() < 0.5f

/**
 * Chrome background that follows the "Blur effects" setting:
 * - Blur: 24 dp Miuix backdrop blur with a 72 % page-colour tint.
 * - Solid: opaque [solidColor] (card by default) with a hairline.
 *
 * A surface only blurs content that was explicitly recorded behind it: wrap the screen in
 * [BackdropHost], scrolling content in `background`, floating chrome in `overlay`. Anywhere else
 * there is no backdrop and the surface renders Solid, which is always safe.
 */
@Composable
fun AppSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    solidColor: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalAppPalette.current
    val mode = LocalSurfaceMode.current
    val backdrop = LocalBlurBackdrop.current
    Box(modifier.appSurface(shape, mode, palette, backdrop, solidColor ?: palette.card), content = content)
}

internal fun surfaceTint(palette: AppPalette, solidColor: Color, tintAlpha: Float = 0.72f): Color =
    (if (tintAlpha > 0.72f) solidColor else palette.page).copy(alpha = tintAlpha)

/** The [AppSurface] background as a modifier, for components that need their own layout. */
internal fun Modifier.appSurface(
    shape: Shape,
    mode: SurfaceMode,
    palette: AppPalette,
    backdrop: Backdrop?,
    solidColor: Color,
    /** How much of the page colour lies over the blur; menus use more so text never fights what is behind. */
    tintAlpha: Float = 0.72f,
    /** What lies over the blur; a surface changing from one look to another passes its mix. */
    tint: Color = surfaceTint(palette, solidColor, tintAlpha),
): Modifier =
    if (mode == SurfaceMode.Blur && backdrop != null) {
        this
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = { blur(24.dp.toPx(), 24.dp.toPx()) },
                onDrawSurface = { drawRect(tint) },
            )
            .border(AppDimens.Hairline, palette.hairline.copy(alpha = 0.6f), shape)
            .clip(shape)
    } else {
        this
            .clip(shape)
            .background(solidColor, shape)
            .border(AppDimens.Hairline, palette.hairline, shape)
    }

/**
 * The full-width bar behind a screen's title and categories. It is never see-through: with a
 * backdrop it frosts what scrolls beneath it, otherwise it is the solid page colour.
 */
@Composable
internal fun Modifier.headerSurface(): Modifier {
    val palette = LocalAppPalette.current
    val backdrop = LocalBlurBackdrop.current
    return if (LocalSurfaceMode.current == SurfaceMode.Blur && backdrop != null) {
        this.drawBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = { blur(28.dp.toPx(), 28.dp.toPx()) },
            onDrawSurface = { drawRect(palette.page.copy(alpha = 0.74f)) },
        )
    } else {
        this.background(palette.page)
    }
}

/**
 * Records [background] as the backdrop for every [AppSurface] inside [overlay]. Surfaces placed
 * inside [background] see no backdrop (so one can never sample a layer that contains itself).
 */
@Composable
fun BackdropHost(
    modifier: Modifier = Modifier,
    background: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit,
) {
    val blurred = LocalSurfaceMode.current == SurfaceMode.Blur
    val local = rememberLayerBackdrop()
    Box(modifier) {
        CompositionLocalProvider(LocalBlurBackdrop provides null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (blurred) Modifier.layerBackdrop(local) else Modifier),
                content = background,
            )
        }
        CompositionLocalProvider(LocalBlurBackdrop provides if (blurred) local else null) {
            Box(Modifier.fillMaxSize(), content = overlay)
        }
    }
}

/**
 * App-root wiring only: provides [backdrop] (a layer that records content strictly *below* this
 * point in z-order, never [content] itself) to the surfaces in [content].
 */
@Composable
fun ProvideSurfaceBackdrop(backdrop: Backdrop?, content: @Composable () -> Unit) {
    val blurred = LocalSurfaceMode.current == SurfaceMode.Blur
    CompositionLocalProvider(LocalBlurBackdrop provides if (blurred) backdrop else null, content = content)
}
