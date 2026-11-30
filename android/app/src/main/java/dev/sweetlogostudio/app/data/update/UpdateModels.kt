package dev.sweetlogostudio.app.data.update

import java.io.File
import java.util.Locale

/** A single release entry in the update catalog. */
data class ReleaseCatalogItem(
    val tagName: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val apkName: String,
    val apkSize: Long,
    val downloadUrl: String,
    val isNewer: Boolean,
)

/** Catalog containing latest release and full release history. */
data class UpdateCatalog(
    val latest: ReleaseCatalogItem? = null,
    val releases: List<ReleaseCatalogItem> = emptyList(),
    val lastCheckedTimeMs: Long = 0L,
)

/** Sealed state representing the current update / download lifecycle. */
sealed interface UpdateState {
    object Idle : UpdateState

    object Checking : UpdateState

    data class Available(
        val item: ReleaseCatalogItem,
        val isDownloaded: Boolean = false,
    ) : UpdateState

    data class UpToDate(
        val currentVersion: String,
    ) : UpdateState

    data class Downloading(
        val item: ReleaseCatalogItem,
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val isPaused: Boolean = false,
    ) : UpdateState

    data class ReadyToInstall(
        val item: ReleaseCatalogItem,
        val file: File,
    ) : UpdateState

    data class Error(
        val message: String,
        val item: ReleaseCatalogItem? = null,
    ) : UpdateState
}

object SemverHelper {
    fun parse(version: String?): Triple<Int, Int, Int> {
        if (version.isNullOrBlank()) return Triple(0, 0, 0)
        val clean = version.trimStart('v', 'V').trim()
        val parts = clean.split('.').map { seg ->
            val num = seg.takeWhile { it.isDigit() }
            num.toIntOrNull() ?: 0
        }
        val major = parts.getOrElse(0) { 0 }
        val minor = parts.getOrElse(1) { 0 }
        val patch = parts.getOrElse(2) { 0 }
        return Triple(major, minor, patch)
    }

    fun isNewer(remoteTag: String, localVersion: String): Boolean {
        val (rMaj, rMin, rPat) = parse(remoteTag)
        val (lMaj, lMin, lPat) = parse(localVersion)
        if (rMaj != lMaj) return rMaj > lMaj
        if (rMin != lMin) return rMin > lMin
        return rPat > lPat
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            val kb = bytes.toDouble() / 1024.0
            String.format(Locale.US, "%.0f KB", kb)
        }
    }
}
