package dev.sweetlogostudio.app.ui.sound

import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.data.audio.SoundItem
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Apple Music's thumbless slider: a rounded white bar that thickens under the finger. Dragging moves
 * the value by the distance travelled, from wherever the finger lands; it never jumps.
 * [onChange] follows the finger, [onChangeFinished] gets the value it was let go at.
 */
@Composable
internal fun GlideSlider(
    value: Float,
    label: String,
    onChangeFinished: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit = {},
    onDragValue: (Float?) -> Unit = {},
) {
    var dragged by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val finished by rememberUpdatedState(onChangeFinished)
    val dragValue by rememberUpdatedState(onDragValue)
    val shown = (if (dragging) dragged else value).coerceIn(0f, 1f)
    val thickness by animateDpAsState(
        if (dragging) 13.dp else 7.dp,
        spring(dampingRatio = 0.75f, stiffness = 500f),
        label = "sliderThickness",
    )

    Box(
        modifier
            .height(32.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                setProgress {
                    change(it)
                    finished(it)
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    dragged = latest.coerceIn(0f, 1f)
                    dragging = true
                    var lastX = down.position.x
                    var moved = false
                    var released = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!pointer.pressed) {
                            released = true
                            pointer.consume()
                            break
                        }
                        val delta = pointer.position.x - lastX
                        lastX = pointer.position.x
                        if (delta != 0f && size.width > 0) {
                            moved = true
                            dragged = (dragged + delta / size.width).coerceIn(0f, 1f)
                            change(dragged)
                            dragValue(dragged)
                        }
                        pointer.consume()
                    }
                    if (released && moved) finished(dragged)
                    dragging = false
                    dragValue(null)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.fillMaxWidth().height(thickness).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(shown)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = if (dragging) 0.95f else 0.62f)),
            )
        }
    }
}

/** The phone's media volume as 0..1, following the hardware keys, and a setter for it. */
@Composable
internal fun rememberMediaVolume(): Pair<Float, (Float) -> Unit> {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    fun read(): Float {
        val maximum = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maximum
    }
    var volume by remember { mutableFloatStateOf(read()) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                volume = read()
            }
        }
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    val set: (Float) -> Unit = { target ->
        volume = target
        val maximum = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        // Do Not Disturb can refuse a volume change.
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (target * maximum).roundToInt(), 0) }
    }
    return volume to set
}

/** The cover stored inside the audio file, if it has one. */
@Composable
internal fun rememberArtwork(sound: SoundItem): ImageBitmap? {
    val art by produceState<ImageBitmap?>(null, sound.id, sound.localPath) {
        value = null
        val path = sound.localPath ?: return@produceState
        value = withContext(Dispatchers.IO) { embeddedArtwork(path)?.asImageBitmap() }
    }
    return art
}

private fun embeddedArtwork(path: String): Bitmap? = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(path)
        retriever.embeddedPicture?.let { bytes ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1080) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    } finally {
        retriever.release()
    }
}.getOrNull()
