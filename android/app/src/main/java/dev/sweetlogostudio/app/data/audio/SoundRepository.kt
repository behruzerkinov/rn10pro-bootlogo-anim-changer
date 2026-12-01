package dev.sweetlogostudio.app.data.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import dev.sweetlogostudio.app.core.codec.BootAudioEncoder
import dev.sweetlogostudio.app.core.log.StudioLog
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

        installBuiltInSounds()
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
            val file = sound.file?.takeIf { it.exists() } ?: error("The file for ${sound.title} is missing")
            StudioLog.i("sound", "setting boot sound: ${sound.title} (${sound.id}, ${file.name}, ${sound.fileSize / 1024} KB)")
            try {
                // The boot animation only plays 16-bit PCM WAV, so every format is converted first.
                val wav = BootAudioEncoder.encode(file)
                rootEngine.setBootSound(wav.bytes, sound.id)
            } catch (e: Exception) {
                StudioLog.e("sound", "boot sound ${sound.id} failed", e)
                throw e
            }

            _activeSoundId.value = soundId
            _sounds.value = _sounds.value.map { it.copy(isActive = it.id == soundId) }
            saveManifest()
        }
    }

    /**
     * Deactivates the active boot sound.
     */
    suspend fun clearActiveSound(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            rootEngine.setBootSound(null, "")
            _activeSoundId.value = null
            _sounds.value = _sounds.value.map { it.copy(isActive = false) }
            saveManifest()
        }.onFailure { StudioLog.e("sound", "turning the boot sound off failed", it) }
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
                rootEngine.setBootSound(null, "")
                _activeSoundId.value = null
            }

            _sounds.value = _sounds.value.filter { it.id != soundId }
            saveManifest()
        }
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

    /** The sounds bundled in this build, in the order listed. */
    private val builtInSounds: List<BuiltInSound> by lazy {
        parseBuiltInSounds(
            runCatching {
                context.assets.open("$BuiltInSoundsAssetDir/index.json").bufferedReader().use { it.readText() }
            }.getOrDefault(""),
        )
    }

    /**
     * Copies the bundled sounds out of the APK so they play from files, and clears whatever else is
     * in the folder (sounds from an older version).
     */
    private fun installBuiltInSounds() {
        val wanted = builtInSounds.map { it.file }.toSet()
        builtinDir.listFiles()?.filter { it.name !in wanted }?.forEach { it.delete() }
        builtInSounds.forEach { sound ->
            runCatching {
                val bytes = context.assets.open("$BuiltInSoundsAssetDir/${sound.file}").use { it.readBytes() }
                val target = File(builtinDir, sound.file)
                if (!target.exists() || !target.readBytes().contentEquals(bytes)) target.writeBytes(bytes)
            }
        }
    }

    private fun loadManifest() {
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

        // Combine bundled sounds and imports
        val builtInItems = builtInSounds.mapNotNull { bundled ->
            val file = File(builtinDir, bundled.file)
            if (!file.exists()) return@mapNotNull null
            val format = SoundFormat.fromFileName(bundled.file)
            SoundItem(
                id = bundled.id,
                title = bundled.title,
                subtitle = "${format.label} • ${formatAudioSize(file.length())}",
                author = bundled.author,
                format = format,
                durationMs = bundled.durationMs,
                fileSize = file.length(),
                isBuiltIn = true,
                isActive = bundled.id == savedActiveId,
                category = bundled.category,
                localPath = file.absolutePath,
                createdAt = 0L,
                waveformPeaks = generateSimulatedWaveform(bundled.id, bundled.durationMs),
            )
        }

        val all = customItems + builtInItems
        // The chosen sound may be gone, e.g. one of the old synthesized presets.
        _activeSoundId.value = savedActiveId?.takeIf { id -> all.any { it.id == id } }
        _sounds.value = all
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
}
