package dev.sweetlogostudio.app.ui.screen

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.Role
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

/** 32 dp status chip; cross-fades its fill and label when [active] flips. */
@Composable
internal fun StatusChip(title: String, active: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    val fill by animateColorAsState(if (active) palette.ink else palette.card, tween(200), label = "chip-fill")
    val chipShape = RoundedCornerShape(percent = 50)
    Box(
        modifier
            .height(AppDimens.ChipHeight)
            .clip(chipShape)
            .background(fill)
            .border(AppDimens.Hairline, palette.hairline, chipShape)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = active, animationSpec = tween(200), label = "chip-label") { on ->
            Text(
                text = "$title · ${if (on) "Active" else "Not active"}",
                fontSize = 13.sp,
                color = if (on) palette.onInk else palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Full-width pill button, single line. [primary] fills with ink; otherwise the elevated grey. */
@Composable
internal fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    destructive: Boolean = false,
) {
    val palette = LocalAppPalette.current
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier
            .fillMaxWidth()
            .height(AppDimens.PrimaryButtonHeight)
            .clip(shape)
            .background(if (primary) palette.ink else palette.elevated)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 16.sp,
            color = when {
                primary -> palette.onInk
                destructive -> palette.destructive
                else -> palette.textPrimary
            },
            maxLines = 1,
        )
    }
}
