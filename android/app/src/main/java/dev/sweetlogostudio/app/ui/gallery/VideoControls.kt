package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.BootAnimEntry
import dev.sweetlogostudio.app.ui.component.decodeFrame
import dev.sweetlogostudio.app.ui.screen.library.CircleIconButton
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LightPalette
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

private val ScrubberHeight = 44.dp
private val StripHeight = 40.dp
private val StripRadius = 6.dp
private val TileWidth = 22.dp
private val PlayheadWidth = 4.dp
private val TimeRowHeight = 28.dp
private val ButtonGap = 10.dp

/** Longest side wanted from a scrubber thumbnail's decode, in px. */
private const val SCRUB_DECODE_PX = 128

/**
 * Play/pause and the frame scrubber, with times, frame stepping and speed below. While [clip] is
 * still loading the same space is held with inert controls, so nothing moves when it arrives.
 */
@Composable
internal fun VideoControls(clip: VideoClip?, anim: BootAnimEntry, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = AppDimens.PageMargin)) {
        Row(Modifier.height(ScrubberHeight), verticalAlignment = Alignment.CenterVertically) {
            val playing = clip?.state?.playing != false
            CircleIconButton(
                icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Pause" else "Play",
                onClick = { clip?.state?.togglePlay() },
            )
            Scrubber(clip, Modifier.padding(start = ButtonGap).weight(1f).height(ScrubberHeight))
        }
        TimeRow(clip, anim, Modifier.padding(start = AppDimens.IconButton + ButtonGap))
    }
}

@Composable
private fun TimeRow(clip: VideoClip?, anim: BootAnimEntry, modifier: Modifier) {
    val palette = LocalAppPalette.current
    // Derived to whole seconds: the row recomposes once a second, not once a frame.
    val seconds by remember(clip, anim) {
        derivedStateOf {
            if (clip != null) {
                videoSeconds(clip.state.frame, clip.state.count, clip.state.fps)
            } else {
                videoSeconds(0, anim.frames, anim.fps)
            }
        }
    }
    Row(modifier.fillMaxWidth().height(TimeRowHeight), verticalAlignment = Alignment.CenterVertically) {
        Text(
            timeLabel(seconds.first),
            fontSize = 12.sp,
            color = palette.textSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StepButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous frame") { clip?.state?.step(-1) }
            Box(
                Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClickLabel = "Change speed") { clip?.state?.cycleSpeed() },
                contentAlignment = Alignment.Center,
            ) {
                Text(speedLabel(clip?.state?.speed ?: 1f), fontSize = 12.sp, color = palette.textPrimary, maxLines = 1)
            }
            StepButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next frame") { clip?.state?.step(1) }
        }
        Text(
            "-${timeLabel(seconds.second)}",
            fontSize = 12.sp,
            color = palette.textSecondary,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .width(40.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = LocalAppPalette.current.textPrimary, modifier = Modifier.size(20.dp))
    }
}

/**
 * iOS Photos video scrubber: a strip of frames with a playhead. Touching it moves the playhead
 * under the finger at once. All of it is one draw node, so playback never recomposes it.
 */
@Composable
private fun Scrubber(clip: VideoClip?, modifier: Modifier) {
    val palette = LocalAppPalette.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val tiles = scrubberTileCount(constraints.maxWidth.toFloat(), with(density) { TileWidth.toPx() })
        val picks = remember(clip, tiles) { clip?.let { scrubberFrames(tiles, it.frames.size) }.orEmpty() }

        LaunchedEffect(clip, picks) {
            if (clip == null) return@LaunchedEffect
            for (index in picks) {
                if (clip.thumbs.containsKey(index)) continue
                val image = withContext(Dispatchers.IO) {
                    runCatching { decodeFrame(clip.frames[index], SCRUB_DECODE_PX) }.getOrNull()
                        ?.asImageBitmap()?.also { it.prepareToDraw() }
                } ?: continue
                clip.thumbs[index] = image
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(ScrubberHeight)
                .then(
                    if (clip != null) {
                        // A scrub that starts at a screen edge belongs to the player, not to system back.
                        Modifier.systemGestureExclusion().scrubGestures(clip.state)
                    } else {
                        Modifier
                    },
                )
                .semantics {
                    contentDescription = "Video position"
                    customActions = listOf(
                        CustomAccessibilityAction("Next frame") {
                            clip?.state?.step(1)
                            true
                        },
                        CustomAccessibilityAction("Previous frame") {
                            clip?.state?.step(-1)
                            true
                        },
                    )
                }
                .drawWithCache {
                    val stripHeight = StripHeight.toPx()
                    val stripTop = (size.height - stripHeight) / 2f
                    val strip = Size(size.width, stripHeight)
                    val radius = CornerRadius(StripRadius.toPx())
                    val path = Path().apply {
                        addRoundRect(RoundRect(0f, stripTop, size.width, stripTop + stripHeight, radius))
                    }
                    val hairline = AppDimens.Hairline.toPx()
                    val head = PlayheadWidth.toPx()
                    val outline = 1.dp.toPx()
                    onDrawBehind {
                        clipPath(path) {
                            drawRect(palette.elevated, topLeft = Offset(0f, stripTop), size = strip)
                            val tile = size.width / picks.size.coerceAtLeast(1)
                            picks.forEachIndexed { i, index ->
                                val image = clip?.thumbs?.get(index) ?: return@forEachIndexed
                                val crop = cropSource(image.width, image.height, tile, stripHeight)
                                translate(left = i * tile, top = stripTop) {
                                    clipRect(right = tile, bottom = stripHeight) {
                                        drawImage(
                                            image = image,
                                            srcOffset = IntOffset(crop[0], crop[1]),
                                            srcSize = IntSize(crop[2], crop[3]),
                                            dstSize = IntSize(tile.roundToInt() + 1, stripHeight.roundToInt()),
                                        )
                                    }
                                }
                            }
                        }
                        drawRoundRect(
                            color = palette.hairline,
                            topLeft = Offset(hairline / 2f, stripTop + hairline / 2f),
                            size = Size(size.width - hairline, stripHeight - hairline),
                            cornerRadius = radius,
                            style = Stroke(hairline),
                        )
                        val state = clip?.state ?: return@onDrawBehind
                        val left = playheadX(fractionOfPosition(state.position, state.count), size.width, head) - head / 2f
                        // White with a dark rim, so it reads over any frame in either theme.
                        drawRoundRect(
                            color = LightPalette.ink.copy(alpha = 0.35f),
                            topLeft = Offset(left - outline, 0f),
                            size = Size(head + 2 * outline, size.height),
                            cornerRadius = CornerRadius(head / 2f + outline),
                        )
                        drawRoundRect(
                            color = LightPalette.page,
                            topLeft = Offset(left, outline),
                            size = Size(head, size.height - 2 * outline),
                            cornerRadius = CornerRadius(head / 2f),
                        )
                    }
                },
        )
    }
}

private fun Modifier.scrubGestures(state: VideoPlayerState): Modifier = pointerInput(state) {
    val head = PlayheadWidth.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        try {
            state.scrubTo(fractionAtX(down.position.x, size.width.toFloat(), head))
            drag(down.id) { change ->
                state.scrubTo(fractionAtX(change.position.x, size.width.toFloat(), head))
                change.consume()
            }
        } finally {
            state.scrubEnd()
        }
    }
}
