package dev.sweetlogostudio.app.data.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Optimized, lifecycle-safe audio playback controller using Android's native [MediaPlayer].
 * Emits reactive [PlaybackState] for the Apple Music mini-player and Now Playing sheet.
 */
class AudioPlayerController(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private var audioFocusRequest: AudioFocusRequest? = null

    init {
        initAudioFocus()
    }

    private fun initAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val playbackAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(playbackAttributes)
                .setOnAudioFocusChangeListener { focusChange ->
                    if (focusChange == AudioManager.AUDIOFOCUS_LOSS || focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                        pause()
                    }
                }
                .build()
        }
    }

    fun play(sound: SoundItem) {
        val current = _playbackState.value.currentSound
        if (current?.id == sound.id && mediaPlayer != null) {
            resume()
            return
        }

        // Looping is the listener's choice, so it survives a change of track.
        val looping = _playbackState.value.isLooping
        stop()

        val file = sound.file
        if (file == null || !file.exists()) {
            return
        }

        try {
            requestAudioFocus()

            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(file.absolutePath)
                isLooping = looping
                prepare()
                setOnCompletionListener {
                    if (!isLooping) {
                        _playbackState.value = _playbackState.value.copy(
                            isPlaying = false,
                            currentPositionMs = 0L,
                            progress = 0f,
                        )
                        stopProgressTicker()
                    }
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    true
                }
            }

            mediaPlayer = player
            player.start()

            val duration = sound.durationMs.takeIf { it > 0 } ?: player.duration.toLong().coerceAtLeast(1L)
            _playbackState.value = PlaybackState(
                currentSound = sound,
                isPlaying = true,
                currentPositionMs = 0L,
                durationMs = duration,
                progress = 0f,
                isLooping = player.isLooping,
                isLoaded = true,
            )

            startProgressTicker()
        } catch (_: Exception) {
            stop()
        }
    }

    fun pause() {
        mediaPlayer?.let { player ->
            if (player.isPlaying) {
                player.pause()
            }
        }
        _playbackState.value = _playbackState.value.copy(isPlaying = false)
        stopProgressTicker()
    }

    fun resume() {
        val player = mediaPlayer ?: return
        if (!player.isPlaying) {
            requestAudioFocus()
            player.start()
            _playbackState.value = _playbackState.value.copy(isPlaying = true)
            startProgressTicker()
        }
    }

    fun togglePlayPause(sound: SoundItem? = null) {
        val state = _playbackState.value
        if (sound != null && sound.id != state.currentSound?.id) {
            play(sound)
        } else if (state.isPlaying) {
            pause()
        } else if (state.currentSound != null) {
            resume()
        } else if (sound != null) {
            play(sound)
        }
    }

    fun seekTo(progress: Float) {
        val player = mediaPlayer ?: return
        val clamped = progress.coerceIn(0f, 1f)
        val duration = _playbackState.value.durationMs.coerceAtLeast(1L)
        val targetMs = (clamped * duration).toLong()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                player.seekTo(targetMs, MediaPlayer.SEEK_CLOSEST)
            } else {
                player.seekTo(targetMs.toInt())
            }
            _playbackState.value = _playbackState.value.copy(
                currentPositionMs = targetMs,
                progress = clamped,
            )
        } catch (_: Exception) { }
    }

    fun toggleLoop() {
        val newLoop = !_playbackState.value.isLooping
        mediaPlayer?.isLooping = newLoop
        _playbackState.value = _playbackState.value.copy(isLooping = newLoop)
    }

    fun jump(seconds: Int) {
        val state = _playbackState.value
        if (state.durationMs <= 0L) return
        val newPosition = (state.currentPositionMs + seconds * 1000L).coerceIn(0L, state.durationMs)
        val progress = (newPosition.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
        seekTo(progress)
    }

    fun stop() {
        stopProgressTicker()
        abandonAudioFocus()
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) { }
        mediaPlayer = null
        _playbackState.value = PlaybackState(
            currentSound = null,
            isPlaying = false,
            currentPositionMs = 0L,
            durationMs = 0L,
            progress = 0f,
            isLoaded = false,
        )
    }

    fun release() {
        stop()
    }

    private fun startProgressTicker() {
        stopProgressTicker()
        progressJob = scope.launch(Dispatchers.Main.immediate) {
            while (isActive) {
                val player = mediaPlayer
                if (player != null && player.isPlaying) {
                    val pos = player.currentPosition.toLong()
                    val dur = _playbackState.value.durationMs.coerceAtLeast(1L)
                    val prog = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    _playbackState.value = _playbackState.value.copy(
                        currentPositionMs = pos,
                        progress = prog,
                    )
                }
                delay(32L) // ~30fps ticker for lightweight and responsive scrubber updates
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager?.requestAudioFocus(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager?.requestAudioFocus(
                null,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager?.abandonAudioFocus(null)
        }
    }
}
