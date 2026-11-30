package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import java.io.File

/**
 * Playback of one frame sequence. [position] changes every frame: read it in draw lambdas only.
 * [frame] changes at the video's rate; composition should read something coarser still.
 */
@Stable
internal class VideoPlayerState(val count: Int, val fps: Int) {
    var position by mutableFloatStateOf(0f)
        private set

    /** What the user chose. A scrub holds playback without changing it, so it resumes by itself. */
    var playing by mutableStateOf(true)
        private set
    var scrubbing by mutableStateOf(false)
        private set
    var speed by mutableFloatStateOf(1f)
        private set

    /** The frame on screen. */
    val frame: Int by derivedStateOf { frameOfPosition(position, count) }

    /** True while the clock may move [position]. */
    val advancing: Boolean get() = playing && !scrubbing && count > 1

    fun tick(elapsedNanos: Long) {
        if (advancing) position = advancePosition(position, elapsedNanos, fps, speed, count)
    }

    fun togglePlay() {
        playing = !playing
    }

    fun pause() {
        playing = false
    }

    fun scrubTo(fraction: Float) {
        scrubbing = true
        position = positionAtFraction(fraction, count)
    }

    fun scrubEnd() {
        scrubbing = false
    }

    /** Pauses and moves [delta] frames. */
    fun step(delta: Int) {
        playing = false
        position = stepFrame(frame, delta, count).toFloat()
    }

    fun cycleSpeed() {
        speed = nextSpeed(speed)
    }
}

/** The video of the animation on screen: its frame files, playback and scrubber thumbnails. */
@Stable
internal class VideoClip(val id: String, val frames: List<File>, fps: Int) {
    val state = VideoPlayerState(frames.size, fps.coerceAtLeast(1))

    /** Small pictures by frame index, kept here so hiding the chrome does not decode them again. */
    val thumbs = mutableStateMapOf<Int, ImageBitmap>()
}
