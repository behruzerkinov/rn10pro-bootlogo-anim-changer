package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.ui.component.liquid.lens
import dev.sweetlogostudio.app.ui.component.liquid.vibrancy
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.AppPalette
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.LocalBlurBackdrop
import dev.sweetlogostudio.app.ui.theme.LocalSurfaceMode
import dev.sweetlogostudio.app.ui.theme.SurfaceMode
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

/** Glass tint (addendum A1): bright white in light mode, translucent #1C1C1E in dark mode. */
internal fun glassTint(dark: Boolean): Color =
    if (dark) Color(0xFF1C1C1E).copy(alpha = 0.40f) else Color.White.copy(alpha = 0.68f)

internal val AppPalette.isDark: Boolean get() = page.luminance() < 0.5f

/**
 * Chrome background that follows the surface setting ([LocalSurfaceMode]):
 * - Glass: liquid glass lens over the scoped backdrop — blur + refraction + vibrancy, white tint,
 *   0.5 dp top highlight rim and (light mode only) a very soft outer shadow. Never darkens in light mode.
 * - Blur: 24 dp backdrop blur with a 70 % page-colour tint.
 * - Solid: opaque [solidColor] (card by default) with a hairline.
 *
 * ## Getting glass behind a floating element
 * A surface only samples content that was explicitly recorded *behind* it. Wrap the screen in
 * [BackdropHost]: put the scrolling content in `background` and the floating chrome (back button,
 * toolbar, sheet) in `overlay`. Anywhere else there is no backdrop and Glass/Blur render as Solid,
 * which is always safe. Inside `background` the backdrop is explicitly cleared, so a surface can
 * never sample a layer that contains itself. The app root scopes its own backdrop to the dock slot.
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

/** The [AppSurface] background as a modifier, for components that need their own layout. */
internal fun Modifier.appSurface(
    shape: Shape,
    mode: SurfaceMode,
    palette: AppPalette,
    backdrop: Backdrop?,
    solidColor: Color,
): Modifier {
    val dark = palette.isDark
    val glass = mode == SurfaceMode.Glass && backdrop != null && isRuntimeShaderSupported()
    val blurred = !glass && mode != SurfaceMode.Solid && backdrop != null
    return when {
        glass -> this
            .then(if (dark) Modifier else Modifier.dropShadow(shape, Shadow(radius = 16.dp, color = Color.Black, alpha = 0.05f)))
            .drawBackdrop(
                backdrop = backdrop!!,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(6.dp.toPx(), 6.dp.toPx())
                    if (shape is CornerBasedShape) {
                        lens(refractionHeight = 14.dp.toPx(), refractionAmount = 18.dp.toPx())
                    }
                },
                onDrawSurface = { drawRect(glassTint(dark)) },
            )
            .border(AppDimens.Hairline, glassRim(palette), shape)
            .clip(shape)

        blurred -> this
            .drawBackdrop(
                backdrop = backdrop!!,
                shape = { shape },
                effects = { blur(24.dp.toPx(), 24.dp.toPx()) },
                onDrawSurface = { drawRect(palette.page.copy(alpha = 0.70f)) },
            )
            .border(AppDimens.Hairline, palette.hairline.copy(alpha = 0.6f), shape)
            .clip(shape)

        else -> this
            .clip(shape)
            .background(solidColor, shape)
            .border(AppDimens.Hairline, palette.hairline, shape)
    }
}

/** 0.5 dp inner highlight: white ~60 % at the top fading to a faint hairline at the bottom. */
internal fun glassRim(palette: AppPalette): Brush = Brush.verticalGradient(
    0f to Color.White.copy(alpha = if (palette.isDark) 0.28f else 0.60f),
    1f to palette.hairline.copy(alpha = if (palette.isDark) 0.45f else 0.35f),
)

/**
 * Records [background] as the backdrop for every [AppSurface] / [AppSheet] / [AppSwitch] inside
 * [overlay] (e.g. a blurred back button or a glass sheet over a list). In Solid mode nothing is
 * recorded. Surfaces placed inside [background] see no backdrop (they render Solid) — nest another
 * BackdropHost there if a surface inside the content needs glass.
 */
@Composable
fun BackdropHost(
    modifier: Modifier = Modifier,
    background: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit,
) {
    val mode = LocalSurfaceMode.current
    val local = rememberLayerBackdrop()
    Box(modifier) {
        CompositionLocalProvider(LocalBlurBackdrop provides null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (mode != SurfaceMode.Solid) Modifier.layerBackdrop(local) else Modifier),
                content = background,
            )
        }
        CompositionLocalProvider(LocalBlurBackdrop provides if (mode != SurfaceMode.Solid) local else null) {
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
    val mode = LocalSurfaceMode.current
    CompositionLocalProvider(LocalBlurBackdrop provides if (mode != SurfaceMode.Solid) backdrop else null, content = content)
}
