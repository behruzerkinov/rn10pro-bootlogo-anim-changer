package dev.sweetlogostudio.app.data.audio

/** "Previous" past this point starts the current track again, as music players do. */
private const val RestartAfterMs = 3_000L

fun previousRestarts(positionMs: Long): Boolean = positionMs > RestartAfterMs

/** The track [step] places from [currentId], wrapping around; null when there is nowhere else to go. */
fun neighbourSound(sounds: List<SoundItem>, currentId: String, step: Int): SoundItem? {
    val index = sounds.indexOfFirst { it.id == currentId }
    if (index < 0 || sounds.size < 2) return null
    return sounds[(index + step).mod(sounds.size)]
}
