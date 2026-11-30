package dev.sweetlogostudio.app.ui.screen

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.BootAnimEntry
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.ui.component.AnimLoopPlayer
import dev.sweetlogostudio.app.ui.component.motion.Skeleton
import dev.sweetlogostudio.app.ui.motion.iosEaseInOut
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel

/** Phone-screen card: 9:20 portrait, as tall as the available height allows. */
fun Modifier.portraitCard(): Modifier =
    this.fillMaxHeight().aspectRatio(9f / 20f, matchHeightConstraintsFirst = true)

private val CardShape = RoundedCornerShape(AppDimens.CardRadius)

/** Rounded card surface with the 0.5 dp hairline; content is clipped to the shape. */
@Composable
internal fun ShowcaseCard(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalAppPalette.current
    Box(
        modifier
            .clip(CardShape)
            .background(palette.card)
            .border(AppDimens.Hairline, palette.hairline, CardShape),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** The logo's preview, fitted whole inside its card. */
@Composable
internal fun LogoShowcase(logo: LogoEntry?, viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    ShowcaseCard(modifier) {
        if (logo == null) {
            Text("No logo", fontSize = 15.sp, color = palette.textSecondary)
        } else {
            val bitmap by produceState<Bitmap?>(null, logo.id, logo.slots.firstOrNull()) {
                value = viewModel.loadPreviewBitmap(logo)
            }
            Crossfade(targetState = bitmap, animationSpec = tween(200), label = "logo-preview") { bmp ->
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = logo.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Skeleton(Modifier.fillMaxSize(), shape = RectangleShape)
                }
            }
        }
    }
}

/**
 * The active boot animation looping with a cover crop; "Stock animation" when there is none.
 * Frames are extracted once by the engine and played by [AnimLoopPlayer].
 */
@Composable
internal fun AnimShowcase(
    anim: BootAnimEntry?,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
) {
    val palette = LocalAppPalette.current
    ShowcaseCard(modifier) {
        if (anim == null) {
            Text("Stock animation", fontSize = 15.sp, color = palette.textSecondary, textAlign = TextAlign.Center)
        } else {
            var loading by remember(anim.id, anim.sha256, playing) { mutableStateOf(true) }
            var fallbackBmp by remember(anim.id, anim.sha256) { mutableStateOf<Bitmap?>(null) }
            val frames by produceState<List<java.io.File>>(emptyList(), anim.id, anim.sha256, playing) {
                if (!playing) {
                    loading = false
                    value = emptyList()
                    return@produceState
                }
                loading = true
                val dir = viewModel.animFramesDir(anim)
                val list = dir?.listFiles { f -> f.isFile && f.name.startsWith("f_") }
                    ?.sortedBy { it.name }.orEmpty()
                if (list.isEmpty()) {
                    fallbackBmp = viewModel.loadAnimPreviewBitmap(anim)
                }
                loading = false
                value = list
            }
            when {
                frames.isNotEmpty() -> AnimLoopPlayer(
                    frames = frames,
                    fps = anim.fps.coerceAtLeast(1),
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                )
                fallbackBmp != null -> Image(
                    bitmap = fallbackBmp!!.asImageBitmap(),
                    contentDescription = anim.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                loading -> Skeleton(Modifier.matchParentSize())
                else -> Text(anim.name, fontSize = 14.sp, color = palette.textSecondary, textAlign = TextAlign.Center)
            }
        }
    }
}

/** "Built-in · file.png", or just the label when no source file is recorded. */
internal fun sourceLine(logo: LogoEntry?): String = when {
    logo == null -> "No logo"
    logo.sourceFile.isBlank() -> logo.sourceLabel
    else -> "${logo.sourceLabel} · ${logo.sourceFile}"
}
