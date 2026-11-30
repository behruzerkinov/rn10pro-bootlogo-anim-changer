package dev.sweetlogostudio.app.data.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import dev.sweetlogostudio.app.BuildConfig
import dev.sweetlogostudio.app.MainActivity
import dev.sweetlogostudio.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class UpdateManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val _updateCatalog = MutableStateFlow(UpdateCatalog())
    val updateCatalog: StateFlow<UpdateCatalog> = _updateCatalog.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private var downloadJob: Job? = null
    private var lastNotificationTime = 0L

    companion object {
        const val REPO = "behruzerkinov/rn10pro-bootlogo-anim-changer"
        private const val CHANNEL_ID = "sweet_app_updates"
        private const val CHANNEL_NAME = "App Updates"
        private const val NOTIFICATION_ID_PROGRESS = 9001
        private const val NOTIFICATION_ID_COMPLETE = 9002
    }

    init {
        createNotificationChannel()
        // Check if there is already a downloaded update file in the updates folder
        checkLocalDownloadedApk()
    }

    fun getUpdatesDirectory(): File {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "updates")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    private fun checkLocalDownloadedApk() {
        val dir = getUpdatesDirectory()
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".apk") } ?: return
        if (files.isNotEmpty()) {
            val latestFile = files.maxByOrNull { it.lastModified() }
            if (latestFile != null) {
                // If the file version is newer than current, report ready to install
                val name = latestFile.name
                val tagMatch = Regex("v?(\\d+\\.\\d+\\.\\d+)").find(name)
                val tag = tagMatch?.value?.let { if (it.startsWith("v")) it else "v$it" } ?: ""
                if (tag.isNotEmpty() && SemverHelper.isNewer(tag, BuildConfig.VERSION_NAME)) {
                    val item = ReleaseCatalogItem(
                        tagName = tag,
                        name = tag,
                        body = "Downloaded update ready to install.",
                        publishedAt = "",
                        apkName = latestFile.name,
                        apkSize = latestFile.length(),
                        downloadUrl = "",
                        isNewer = true,
                    )
                    _updateState.value = UpdateState.ReadyToInstall(item, latestFile)
                }
            }
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Notifications for application updates and download progress"
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    /** Check GitHub for releases and update catalog. */
    fun checkForUpdates(silent: Boolean = false) {
        if (_updateState.value is UpdateState.Downloading) {
            return // Do not interrupt an active download
        }

        scope.launch {
            if (!silent) {
                _updateState.value = UpdateState.Checking
            }

            try {
                val releases = fetchReleasesFromGithub()
                val localVersion = BuildConfig.VERSION_NAME
                val latest = releases.firstOrNull()

                val catalog = UpdateCatalog(
                    latest = latest,
                    releases = releases,
                    lastCheckedTimeMs = System.currentTimeMillis(),
                )
                _updateCatalog.value = catalog

                if (latest != null && latest.isNewer) {
                    val apkFile = File(getUpdatesDirectory(), latest.apkName)
                    if (apkFile.exists() && apkFile.length() == latest.apkSize && latest.apkSize > 0) {
                        _updateState.value = UpdateState.ReadyToInstall(latest, apkFile)
                    } else {
                        _updateState.value = UpdateState.Available(latest, isDownloaded = false)
                    }
                } else {
                    _updateState.value = UpdateState.UpToDate(localVersion)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!silent) {
                    _updateState.value = UpdateState.Error(
                        message = e.localizedMessage ?: "Failed to check for updates",
                    )
                }
            }
        }
    }

    private suspend fun fetchReleasesFromGithub(): List<ReleaseCatalogItem> = withContext(Dispatchers.IO) {
        val url = URL("https://api.github.com/repos/$REPO/releases")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("User-Agent", "SweetLogoStudio-App")
            setRequestProperty("Accept", "application/vnd.github.v3+json")
        }

        try {
            if (conn.responseCode != 200) {
                throw IllegalStateException("GitHub API returned HTTP ${conn.responseCode}")
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val jsonArray = JSONArray(text)
            val items = mutableListOf<ReleaseCatalogItem>()
            val localVersion = BuildConfig.VERSION_NAME

            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val tagName = obj.optString("tag_name", "")
                val name = obj.optString("name", tagName)
                val body = obj.optString("body", "")
                val publishedAt = obj.optString("published_at", "")
                val assets = obj.optJSONArray("assets") ?: JSONArray()

                var apkName = ""
                var apkSize = 0L
                var downloadUrl = ""

                for (j in 0 until assets.length()) {
                    val asset = assets.getJSONObject(j)
                    val aName = asset.optString("name", "")
                    if (aName.endsWith(".apk")) {
                        apkName = aName
                        apkSize = asset.optLong("size", 0L)
                        downloadUrl = asset.optString("browser_download_url", "")
                        break
                    }
                }

                if (apkName.isNotEmpty() && downloadUrl.isNotEmpty()) {
                    val isNewer = SemverHelper.isNewer(tagName, localVersion)
                    items.add(
                        ReleaseCatalogItem(
                            tagName = tagName,
                            name = name,
                            body = body,
                            publishedAt = publishedAt,
                            apkName = apkName,
                            apkSize = apkSize,
                            downloadUrl = downloadUrl,
                            isNewer = isNewer,
                        ),
                    )
                }
            }
            items
        } finally {
            conn.disconnect()
        }
    }

    /** Start or resume background download of the given update item with native progress. */
    fun startDownload(item: ReleaseCatalogItem) {
        val current = _updateState.value
        if (current is UpdateState.Downloading && !current.isPaused) {
            return
        }

        downloadJob?.cancel()
        downloadJob = scope.launch {
            val dir = getUpdatesDirectory()
            val targetFile = File(dir, item.apkName)
            val partFile = File(dir, "${item.apkName}.part")

            // If full file already exists and size matches, mark ready immediately
            if (targetFile.exists() && targetFile.length() == item.apkSize && item.apkSize > 0) {
                _updateState.value = UpdateState.ReadyToInstall(item, targetFile)
                showDownloadCompleteNotification(item, targetFile)
                return@launch
            }

            var downloadedBytes = if (partFile.exists()) partFile.length() else 0L
            val totalBytes = item.apkSize

            _updateState.value = UpdateState.Downloading(
                item = item,
                progress = if (totalBytes > 0) downloadedBytes.toFloat() / totalBytes else 0f,
                downloadedBytes = downloadedBytes,
                totalBytes = totalBytes,
                isPaused = false,
            )

            updateProgressNotification(item, downloadedBytes, totalBytes)

            var conn: HttpURLConnection? = null
            var inStream: InputStream? = null
            var outStream: FileOutputStream? = null

            try {
                val url = URL(item.downloadUrl)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 30000
                    readTimeout = 30000
                    setRequestProperty("User-Agent", "SweetLogoStudio-Downloader")
                    if (downloadedBytes > 0) {
                        setRequestProperty("Range", "bytes=$downloadedBytes-")
                    }
                }

                val code = conn.responseCode
                val append = if (code == HttpURLConnection.HTTP_PARTIAL) {
                    true
                } else if (code == HttpURLConnection.HTTP_OK) {
                    downloadedBytes = 0L
                    false
                } else {
                    throw IllegalStateException("Download HTTP $code")
                }

                inStream = conn.inputStream
                outStream = FileOutputStream(partFile, append)

                val buffer = ByteArray(32 * 1024)
                var bytesRead: Int

                while (inStream.read(buffer).also { bytesRead = it } != -1) {
                    outStream.write(buffer, 0, bytesRead)
                    downloadedBytes += bytesRead

                    val progress = if (totalBytes > 0) downloadedBytes.toFloat() / totalBytes else 0f
                    _updateState.value = UpdateState.Downloading(
                        item = item,
                        progress = progress.coerceIn(0f, 1f),
                        downloadedBytes = downloadedBytes,
                        totalBytes = totalBytes,
                        isPaused = false,
                    )

                    val now = System.currentTimeMillis()
                    if (now - lastNotificationTime >= 600) {
                        lastNotificationTime = now
                        updateProgressNotification(item, downloadedBytes, totalBytes)
                    }
                }

                outStream.flush()
                outStream.close()
                outStream = null

                // Rename .part to final APK
                if (partFile.renameTo(targetFile)) {
                    _updateState.value = UpdateState.ReadyToInstall(item, targetFile)
                    notificationManager.cancel(NOTIFICATION_ID_PROGRESS)
                    showDownloadCompleteNotification(item, targetFile)
                } else {
                    throw IllegalStateException("Could not finalize APK file")
                }
            } catch (ce: CancellationException) {
                // Download was cancelled or paused
                _updateState.value = UpdateState.Downloading(
                    item = item,
                    progress = if (totalBytes > 0) downloadedBytes.toFloat() / totalBytes else 0f,
                    downloadedBytes = downloadedBytes,
                    totalBytes = totalBytes,
                    isPaused = true,
                )
                notificationManager.cancel(NOTIFICATION_ID_PROGRESS)
                throw ce
            } catch (e: Exception) {
                notificationManager.cancel(NOTIFICATION_ID_PROGRESS)
                _updateState.value = UpdateState.Error(
                    message = "Download failed: ${e.localizedMessage ?: "Unknown error"}",
                    item = item,
                )
            } finally {
                try { outStream?.close() } catch (_: Exception) {}
                try { inStream?.close() } catch (_: Exception) {}
                conn?.disconnect()
            }
        }
    }

    /** Cancel or pause the download. */
    fun pauseDownload() {
        downloadJob?.cancel()
        notificationManager.cancel(NOTIFICATION_ID_PROGRESS)
    }

    private fun updateProgressNotification(item: ReleaseCatalogItem, downloaded: Long, total: Long) {
        val progressInt = if (total > 0) ((downloaded.toDouble() / total.toDouble()) * 100).toInt() else 0
        val downloadedStr = SemverHelper.formatBytes(downloaded)
        val totalStr = SemverHelper.formatBytes(total)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Downloading ${item.tagName}")
            .setContentText("$downloadedStr / $totalStr ($progressInt%)")
            .setProgress(100, progressInt, total <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID_PROGRESS, notification)
    }

    private fun showDownloadCompleteNotification(item: ReleaseCatalogItem, file: File) {
        val installIntent = createInstallIntent(file)
        val pendingIntent = PendingIntent.getActivity(
            context,
            1,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Update Ready to Install")
            .setContentText("Sweet Logo Studio ${item.tagName} is ready. Tap to install.")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID_COMPLETE, notification)
    }

    fun createInstallIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
    }

    fun installUpdate(file: File) {
        val intent = createInstallIntent(file)
        context.startActivity(intent)
    }
}
