package dev.sweetlogostudio.app.data.audio

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Folder in the APK assets holding the built-in boot sounds and their `index.json`. */
internal const val BuiltInSoundsAssetDir = "boot_sounds"

/** One sound shipped inside the APK; [file] is its name in [BuiltInSoundsAssetDir]. */
data class BuiltInSound(
    val id: String,
    val title: String,
    val author: String,
    val file: String,
    val durationMs: Long,
    val category: SoundCategory = SoundCategory.Startup,
)

/**
 * Reads `index.json`, which also records where each sound came from. A missing or broken index just
 * means there are no built-ins.
 */
fun parseBuiltInSounds(json: String): List<BuiltInSound> = runCatching {
    Json.parseToJsonElement(json).jsonArray.mapNotNull { element ->
        val entry: JsonObject = element.jsonObject
        fun text(key: String) = entry[key]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        val file = text("file")?.takeIf { '/' !in it && '\\' !in it }
        val duration = entry["durationMs"]?.jsonPrimitive?.longOrNull
        BuiltInSound(
            id = text("id") ?: return@mapNotNull null,
            title = text("title") ?: return@mapNotNull null,
            author = text("author") ?: return@mapNotNull null,
            file = file ?: return@mapNotNull null,
            durationMs = duration ?: return@mapNotNull null,
            category = SoundCategory.fromKey(text("category")),
        )
    }
}.getOrDefault(emptyList())
