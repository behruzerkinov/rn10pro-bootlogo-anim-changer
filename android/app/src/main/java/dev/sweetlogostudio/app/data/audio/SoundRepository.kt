package dev.sweetlogostudio.app.data.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import dev.sweetlogostudio.app.core.root.RootEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.sin

/**
 * Repository managing built-in and user-imported boot audio files,
 * audio metadata extraction, persistence, and active boot sound application.
 */
class SoundRepository(
    private val context: Context,
    private val rootEngine: RootEngine,
) {
    private val soundsDir = File(context.filesDir, "sounds")
    private val builtinDir = File(soundsDir, "builtin")
    private val mineDir = File(soundsDir, "mine")
    private val configFile = File(soundsDir, "sounds_manifest.json")

    private val _sounds = MutableStateFlow<List<SoundItem>>(emptyList())
    val sounds: StateFlow<List<SoundItem>> = _sounds.asStateFlow()

    private val _activeSoundId = MutableStateFlow<String?>(null)
    val activeSoundId: StateFlow<String?> = _activeSoundId.asStateFlow()

    suspend fun initialize() = withContext(Dispatchers.IO) {
        soundsDir.mkdirs()
        builtinDir.mkdirs()
        mineDir.mkdirs()

        ensureBuiltInPresets()
        loadManifest()
    }

    /**
     * Imports a user-selected audio file (.mp3, .wav, .m4a, .ogg) from a content Uri.
     */
    suspend fun importAudio(uri: Uri): Result<SoundItem> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = queryDisplayName(uri) ?: "audio_${System.currentTimeMillis()}.mp3"
            val format = SoundFormat.fromFileName(fileName)
            val soundId = "custom_${UUID.randomUUID().toString().take(8)}"
            val destinationFile = File(mineDir, "$soundId.${format.extension}")

            // Copy content stream to local app storage
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destinationFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Unable to open audio stream from $uri")

            // Extract metadata using MediaMetadataRetriever
            val retriever = MediaMetadataRetriever()
            var title = fileName.substringBeforeLast('.')
            var author = "Custom Audio"
            var durationMs = 0L

            try {
                retriever.setDataSource(destinationFile.absolutePath)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let {
                    if (it.isNotBlank()) title = it.trim()
                }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let {
                    if (it.isNotBlank()) author = it.trim()
                }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let {
                    if (it > 0) durationMs = it
                }
            } catch (_: Exception) {
            } finally {
                runCatching { retriever.release() }
            }

            val fileSize = destinationFile.length()
            val waveform = generateSimulatedWaveform(soundId, durationMs)

            val item = SoundItem(
                id = soundId,
                title = title,
                subtitle = "${format.label} • ${formatAudioSize(fileSize)}",
                author = author,
                format = format,
                durationMs = durationMs,
                fileSize = fileSize,
                isBuiltIn = false,
                isActive = false,
                localPath = destinationFile.absolutePath,
                createdAt = System.currentTimeMillis(),
                waveformPeaks = waveform,
            )

            val currentList = _sounds.value.filter { it.id != soundId }
            _sounds.value = listOf(item) + currentList
            saveManifest()
            item
        }
    }

    /**
     * Sets a sound item as the active boot sound and applies it.
     */
    suspend fun setActiveSound(soundId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sound = _sounds.value.firstOrNull { it.id == soundId }
                ?: throw IllegalArgumentException("Sound $soundId not found")

            _activeSoundId.value = soundId
            _sounds.value = _sounds.value.map { it.copy(isActive = it.id == soundId) }
            saveManifest()

            // Deploy sound to active boot audio location via RootEngine / Demo
            applyBootSoundToSystem(sound)
        }
    }

    /**
     * Deactivates the active boot sound.
     */
    suspend fun clearActiveSound(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            _activeSoundId.value = null
            _sounds.value = _sounds.value.map { it.copy(isActive = false) }
            saveManifest()
        }
    }

    /**
     * Deletes a custom sound item.
     */
    suspend fun deleteSound(soundId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sound = _sounds.value.firstOrNull { it.id == soundId } ?: return@runCatching
            if (sound.isBuiltIn) {
                throw IllegalStateException("Built-in presets cannot be deleted")
            }

            sound.file?.delete()

            if (_activeSoundId.value == soundId) {
                _activeSoundId.value = null
            }

            _sounds.value = _sounds.value.filter { it.id != soundId }
            saveManifest()
        }
    }

    private suspend fun applyBootSoundToSystem(sound: SoundItem) {
        val soundFile = sound.file ?: return
        if (!soundFile.exists()) return

        // In demo mode or root mode, deploy to module bootaudio path
        // RootEngine handles local demo store or Magisk / KernelSU / APatch module
        val stageDir = File(context.filesDir, "stage_audio")
        stageDir.mkdirs()
        val stageTarget = File(stageDir, "bootaudio.wav")
        soundFile.copyTo(stageTarget, overwrite = true)
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }

    private fun generateSimulatedWaveform(seed: String, durationMs: Long): List<Float> {
        val count = 28
        val hash = seed.hashCode()
        return List(count) { i ->
            val angle = (i.toFloat() / count.toFloat()) * 3.14159f
            val base = sin(angle)
            val jitter = ((hash xor (i * 31)).rem(100)).toFloat() / 250f
            (base * 0.7f + jitter + 0.2f).coerceIn(0.12f, 1f)
        }
    }

    /**
     * Pre-creates smooth acoustic audio boot sounds (PCM WAV) on first launch.
     */
    private fun ensureBuiltInPresets() {
        val presets = listOf(
            PresetDef("preset_hyperos", "HyperOS Horizon", "Warm glass & chime boot jingle", "Sweet Studio", 2400L, 520, 780),
            PresetDef("preset_pixel", "Pixel Harmony", "Smooth ambient boot chord", "Google Design", 2900L, 440, 660),
            PresetDef("preset_cyberpunk", "Cyberpunk Neon", "Futuristic synth riser", "Studio Synth", 3200L, 330, 880),
            PresetDef("preset_retro", "Retro 8-Bit", "Nostalgic console power-on", "Classic", 1800L, 600, 1200),
            PresetDef("preset_minimal", "Minimal Pure", "Clean sub-bass & soft chime", "Sweet Studio", 2000L, 380, 570),
        )

        presets.forEach { preset ->
            val file = File(builtinDir, "${preset.id}.wav")
            if (!file.exists()) {
                generateSynthesizedWav(file, preset.durationMs, preset.freq1, preset.freq2)
            }
        }
    }

    /**
     * Generates a 44.1kHz, 16-bit mono PCM WAV sound file with harmonic frequencies and decay envelope.
     */
    private fun generateSynthesizedWav(output: File, durationMs: Long, f1: Int, f2: Int) {
        val sampleRate = 44100
        val numSamples = ((durationMs * sampleRate) / 1000).toInt()
        val pcmData = ByteArray(numSamples * 2)

        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate.toDouble()
            val totalSec = durationMs / 1000.0

            // Smooth envelope: rapid 40ms attack, exponential decay
            val attackSec = 0.04
            val envelope = if (t < attackSec) {
                t / attackSec
            } else {
                Math.exp(-3.5 * (t - attackSec) / (totalSec - attackSec))
            }

            // Harmonic tones with gentle sub-octave
            val s1 = sin(2.0 * Math.PI * f1 * t)
            val s2 = sin(2.0 * Math.PI * f2 * t) * 0.65
            val s3 = sin(2.0 * Math.PI * (f1 / 2.0) * t) * 0.35
            val sample = ((s1 + s2 + s3) / 2.0 * envelope * 0.85 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())

            pcmData[i * 2] = (sample and 0xFF).toByte()
            pcmData[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
        }

        writeWavFile(output, pcmData, sampleRate, 1, 16)
    }

    private fun writeWavFile(file: File, pcmData: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int) {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val totalDataLen = pcmData.size + 36
        val buffer = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)

        buffer.put("RIFF".toByteArray())
        buffer.putInt(totalDataLen)
        buffer.put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray())
        buffer.putInt(16) // Subchunk1Size for PCM
        buffer.putShort(1) // AudioFormat 1 = PCM
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(byteRate)
        buffer.putShort((channels * bitsPerSample / 8).toShort()) // BlockAlign
        buffer.putShort(bitsPerSample.toShort())
        buffer.put("data".toByteArray())
        buffer.putInt(pcmData.size)

        FileOutputStream(file).use { fos ->
            fos.write(buffer.array())
            fos.write(pcmData)
        }
    }

    private fun loadManifest() {
        val builtInPresets = listOf(
            PresetDef("preset_hyperos", "HyperOS Horizon", "Warm glass & chime boot jingle", "Sweet Studio", 2400L, 520, 780),
            PresetDef("preset_pixel", "Pixel Harmony", "Smooth ambient boot chord", "Google Design", 2900L, 440, 660),
            PresetDef("preset_cyberpunk", "Cyberpunk Neon", "Futuristic synth riser", "Studio Synth", 3200L, 330, 880),
            PresetDef("preset_retro", "Retro 8-Bit", "Nostalgic console power-on", "Classic", 1800L, 600, 1200),
            PresetDef("preset_minimal", "Minimal Pure", "Clean sub-bass & soft chime", "Sweet Studio", 2000L, 380, 570),
        )

        var savedActiveId: String? = null
        val customItems = mutableListOf<SoundItem>()

        if (configFile.exists()) {
            runCatching {
                val json = JSONObject(configFile.readText())
                savedActiveId = json.optString("active_sound_id").takeIf { it.isNotBlank() }
                val array = json.optJSONArray("custom_sounds") ?: JSONArray()
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.getString("id")
                    val path = obj.getString("path")
                    val file = File(path)
                    if (file.exists()) {
                        val format = SoundFormat.fromFileName(file.name)
                        customItems.add(
                            SoundItem(
                                id = id,
                                title = obj.optString("title", file.nameWithoutExtension),
                                subtitle = "${format.label} • ${formatAudioSize(file.length())}",
                                author = obj.optString("author", "Custom Audio"),
                                format = format,
                                durationMs = obj.optLong("duration_ms", 0L),
                                fileSize = file.length(),
                                isBuiltIn = false,
                                isActive = id == savedActiveId,
                                localPath = path,
                                createdAt = obj.optLong("created_at", file.lastModified()),
                                waveformPeaks = generateSimulatedWaveform(id, obj.optLong("duration_ms", 0L)),
                            )
                        )
                    }
                }
            }
        }

        // Combine built-in presets and customs
        val builtInItems = builtInPresets.map { preset ->
            val file = File(builtinDir, "${preset.id}.wav")
            SoundItem(
                id = preset.id,
                title = preset.title,
                subtitle = "WAV • ${formatAudioSize(file.length())}",
                author = preset.author,
                format = SoundFormat.Wav,
                durationMs = preset.durationMs,
                fileSize = file.length(),
                isBuiltIn = true,
                isActive = preset.id == savedActiveId,
                localPath = file.absolutePath,
                createdAt = 0L,
                waveformPeaks = generateSimulatedWaveform(preset.id, preset.durationMs),
            )
        }

        _activeSoundId.value = savedActiveId
        _sounds.value = customItems + builtInItems
    }

    private fun saveManifest() {
        runCatching {
            val json = JSONObject()
            json.put("active_sound_id", _activeSoundId.value ?: "")
            val customArray = JSONArray()
            _sounds.value.filter { !it.isBuiltIn }.forEach { item ->
                val obj = JSONObject()
                obj.put("id", item.id)
                obj.put("title", item.title)
                obj.put("author", item.author)
                obj.put("path", item.localPath ?: "")
                obj.put("duration_ms", item.durationMs)
                obj.put("created_at", item.createdAt)
                customArray.put(obj)
            }
            json.put("custom_sounds", customArray)
            configFile.writeText(json.toString(2))
        }
    }

    private data class PresetDef(
        val id: String,
        val title: String,
        val subtitle: String,
        val author: String,
        val durationMs: Long,
        val freq1: Int,
        val freq2: Int,
    )
}
