package dev.sweetlogostudio.app.core.root

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import android.util.LruCache
import com.topjohnwu.superuser.Shell
import dev.sweetlogostudio.app.BuildConfig
import dev.sweetlogostudio.app.core.codec.BootZipComposer
import dev.sweetlogostudio.app.core.log.StudioLog
import dev.sweetlogostudio.app.core.codec.BootAnimBuildResult
import dev.sweetlogostudio.app.core.codec.LogoFormat
import dev.sweetlogostudio.app.data.model.BootAnimEntry
import dev.sweetlogostudio.app.data.model.DeviceInfo
import dev.sweetlogostudio.app.data.model.FirmwarePart
import dev.sweetlogostudio.app.data.model.ImportFolderFile
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.data.model.Slot13Default
import dev.sweetlogostudio.app.data.model.StepStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class RootSnapshot(
    val deviceInfo: DeviceInfo,
    val entries: List<LogoEntry>,
    val anims: List<BootAnimEntry>,
    val activeAnimId: String,
    val lastBootStatus: String,
    val animTarget: String,
    val studioLog: String,
    val pendingDetected: String = "",
    val pendingReapply: String = ""
)

data class FlashOutcome(
    val written: Boolean,
    val already: Boolean,
    val dryRun: Boolean,
    val demoMode: Boolean,
    val sha256: String,
    val message: String
)

data class ImportOutcome(
    val id: String,
    val duplicate: Boolean,
    val kinds: List<String>
)

data class FirmwareInfoOutcome(
    val vendorFingerprint: String,
    val parts: List<FirmwarePart>
)

@Serializable
private data class SeedPackJson(
    val id: String,
    val name: String,
    val source_file: String = "",
    val slots: List<String> = emptyList(),
    val image_sha256: String = ""
)

class RootEngine(private val context: Context) {
    companion object {
        const val DATA_DIR = "/data/adb/sweet_logo_studio"
        const val SD_DIR = "/sdcard/SweetLogoStudio"
        private const val MAX_BUILDS = 5
        private const val MAX_DUMP_BYTES = 67_108_864L
    }

    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }
    private val flashMutex = Mutex()
    private val random = SecureRandom()

    private val demoRootDir = File(appContext.filesDir, "demo_studio")
    private val stageDir = File(appContext.cacheDir, "sls_stage").apply { mkdirs() }

    private val previewCache = object : LruCache<String, Bitmap>(24) {}
    private val animPreviewCache = object : LruCache<String, Bitmap>(16) {}
    private val slotCache = object : LruCache<String, Bitmap>(6) {}

    private var cachedRootAvailable: Boolean = false
    private var cachedDemoMode: Boolean = true
    private var cachedRootProvider: String = "Checking…"
    private var cachedNode: String = ""
    private var cachedNodeSize: Long = 0L
    private var cachedDeviceDetected: String = "sweet"
    private var cachedBusybox: String = ""
    private var initializedRootStore: Boolean = false
    private var initializedDemoStore: Boolean = false

    private val validIdRegex = Regex("^[A-Za-z0-9_]+$")
    private val validHashRegex = Regex("^[0-9a-f]{64}$")

    // ------------------------------------------------------------------ bootstrap & state

    suspend fun loadSnapshot(fast: Boolean = true): RootSnapshot = withContext(Dispatchers.IO) {
        probeEnvironment(recheckRoot = !fast || !cachedRootAvailable)
        installLogSink()
        logStartupOnce()

        if (!cachedDemoMode) {
            ensureRootStoreInitialized()
            readRootSnapshot(fast = fast)
        } else {
            ensureDemoStoreInitialized()
            readDemoSnapshot()
        }
    }

    private fun probeEnvironment(recheckRoot: Boolean) {
        if (recheckRoot) {
            val existing = Shell.getCachedShell()
            if (existing != null && !existing.isRoot) {
                runCatching { existing.close() }
            }
        }
        val shell = Shell.getShell()
        val isRoot = shell.isRoot
        cachedRootAvailable = isRoot

        if (!isRoot) {
            cachedDemoMode = true
            cachedRootProvider = "None (Demo mode)"
            cachedDeviceDetected = readLocalProp("ro.product.device").ifBlank { "sweet" }
            cachedNode = ""
            cachedNodeSize = 0L
            return
        }
        cachedDemoMode = false

        val probeRes = RootShell.cmd(
            """
            BB=""
            for b in /data/adb/ksu/bin/busybox /data/adb/ap/bin/busybox /data/adb/magisk/busybox; do
              if [ -x "${'$'}b" ]; then BB="${'$'}b"; break; fi
            done
            DEV=""
            for p in ro.product.device ro.product.vendor.device ro.build.product; do
              d=$(getprop "${'$'}p" 2>/dev/null)
              case "${'$'}d" in sweet|sweetin) DEV="${'$'}d"; break ;; esac
            done
            [ -n "${'$'}DEV" ] || DEV=$(getprop ro.product.device 2>/dev/null)
            NODE=""
            for n in /dev/block/bootdevice/by-name/logo /dev/block/by-name/logo; do
              [ -e "${'$'}n" ] || continue
              r=$(readlink -f "${'$'}n" 2>/dev/null)
              [ -b "${'$'}r" ] && { NODE="${'$'}r"; break; }
            done
            NSIZE=0
            [ -n "${'$'}NODE" ] && NSIZE=$(blockdev --getsize64 "${'$'}NODE" 2>/dev/null || echo 0)
            PROV=""
            if [ -x /data/adb/ksud ]; then
              KV=$(/data/adb/ksud -V 2>/dev/null | head -n 1)
              PROV="KernelSU (${'$'}{KV:-granted})"
            elif [ -x /data/adb/apd ]; then
              AV=$(/data/adb/apd -V 2>/dev/null | head -n 1)
              PROV="APatch (${'$'}{AV:-granted})"
            elif command -v magisk >/dev/null 2>&1; then
              MV=$(magisk -V 2>/dev/null | head -n 1)
              PROV="Magisk (${'$'}{MV:-granted})"
            else
              PROV="Root granted"
            fi
            echo "BB=${'$'}BB"
            echo "DEV=${'$'}DEV"
            echo "NODE=${'$'}NODE"
            echo "NSIZE=${'$'}NSIZE"
            echo "PROV=${'$'}PROV"
            """.trimIndent()
        ).exec()

        val map = parseProp(probeRes.out.joinToString("\n"))
        cachedBusybox = map["BB"].orEmpty()
        cachedDeviceDetected = map["DEV"].orEmpty().ifBlank { "sweet" }
        cachedNode = map["NODE"].orEmpty()
        cachedNodeSize = map["NSIZE"]?.toLongOrNull() ?: 0L
        val baseProvider = map["PROV"].orEmpty().ifBlank { "Root granted" }

        if (cachedNode.isBlank() || cachedNodeSize < LogoFormat.IMAGE_SIZE) {
            // Root granted, e.g. emulator or non-sweet device without logo block node
            cachedDemoMode = true
            cachedRootProvider = "$baseProvider (No sweet logo node — Demo mode)"
        } else {
            cachedDemoMode = false
            cachedRootProvider = baseProvider
        }
    }

    private fun readLocalProp(key: String): String {
        return runCatching {
            val proc = Runtime.getRuntime().exec(arrayOf("getprop", key))
            proc.inputStream.bufferedReader().readText().trim()
        }.getOrDefault("")
    }

    private fun ensureDemoStoreInitialized() {
        if (initializedDemoStore && File(demoRootDir, "entries").exists()) return
        listOf("backup", "slots", "entries", "previews", "anims", "builds", "logs", "tmp", "import", "export")
            .forEach { File(demoRootDir, it).mkdirs() }

        seedAssetsIntoLocalDir(demoRootDir)

        val stateFile = File(demoRootDir, "state.prop")
        if (!stateFile.exists()) {
            val firstPack = loadSeedPacks().firstOrNull()
            val props = linkedMapOf(
                "device_detected" to cachedDeviceDetected.ifBlank { "sweet" },
                "device_selected" to "auto",
                "slot13_default" to "entry",
                "dry_run" to "0",
                "purge_on_uninstall" to "0",
                "current_entry" to (firstPack?.id ?: ""),
                "partition_sha" to (firstPack?.image_sha256 ?: ""),
                "bootanim_active" to ""
            )
            writePropFile(stateFile, props)
        }
        initializedDemoStore = true
    }

    private fun ensureRootStoreInitialized() {
        if (initializedRootStore) return

        // Create directories on /data/adb/sweet_logo_studio and /sdcard/SweetLogoStudio
        RootShell.cmd(
            "mkdir -p $DATA_DIR/backup $DATA_DIR/slots $DATA_DIR/entries $DATA_DIR/previews $DATA_DIR/anims $DATA_DIR/builds $DATA_DIR/logs/boots $DATA_DIR/tmp $DATA_DIR/active $DATA_DIR/sound $DATA_DIR/stock",
            "mkdir -p $SD_DIR/import $SD_DIR/export $SD_DIR/backup $SD_DIR/logs $SD_DIR/debug 2>/dev/null || true"
        ).exec()

        // Seed built-in packs if any are missing
        val existingEntries = RootShell.cmd("ls $DATA_DIR/entries/*.prop 2>/dev/null").exec().out
            .map { File(it).nameWithoutExtension }
            .toSet()

        val packs = loadSeedPacks()
        for (pack in packs) {
            val slotDstMissing = pack.slots.distinct().filter { hash ->
                !RootShell.cmd("[ -f $DATA_DIR/slots/$hash.bmp.gz ]").exec().isSuccess
            }
            for (hash in slotDstMissing) {
                copyAssetToRoot("seed/slots/$hash.bmp.gz", "$DATA_DIR/slots/$hash.bmp.gz")
            }
            if (pack.id !in existingEntries) {
                val propText = buildEntryProp(
                    id = pack.id,
                    name = pack.name,
                    source = "pack",
                    slots = pack.slots,
                    locked = true,
                    hidden = false,
                    sourceFile = pack.source_file,
                    frameTime = "",
                    imageSha = pack.image_sha256,
                    created = System.currentTimeMillis() / 1000L,
                    applied = ""
                )
                writeTextToRoot(propText, "$DATA_DIR/entries/${pack.id}.prop")
            }
            val hasPreview = RootShell.cmd(
                "[ -f $DATA_DIR/previews/${pack.id}.png ] || [ -f $DATA_DIR/previews/${pack.id}.jpg ]"
            ).exec().isSuccess
            if (!hasPreview) {
                copyAssetToRoot("seed/previews/${pack.id}.png", "$DATA_DIR/previews/${pack.id}.png")
            }
        }

        // Safely initialize original backup read-only if missing and logo node is valid
        val hasBackup = RootShell.cmd("[ -f $DATA_DIR/backup/logo_original.img ] && [ -f $DATA_DIR/backup/logo_original.img.sha256 ]").exec().isSuccess
        if (!hasBackup && cachedNode.isNotBlank() && cachedNodeSize >= LogoFormat.IMAGE_SIZE) {
            initializeOriginalBackupSafely()
        }

        // Ensure default state.prop keys exist
        val stateText = RootShell.cmd("cat $DATA_DIR/state.prop 2>/dev/null").exec().out.joinToString("\n")
        val st = parseProp(stateText).toMutableMap()
        var dirty = false
        if (st["device_detected"].isNullOrBlank()) { st["device_detected"] = cachedDeviceDetected; dirty = true }
        if (st["device_selected"].isNullOrBlank()) { st["device_selected"] = "auto"; dirty = true }
        if (st["slot13_default"].isNullOrBlank()) { st["slot13_default"] = "entry"; dirty = true }
        if (st["dry_run"].isNullOrBlank()) { st["dry_run"] = "0"; dirty = true }
        if (st["purge_on_uninstall"].isNullOrBlank()) { st["purge_on_uninstall"] = "0"; dirty = true }
        if (st["partition_sha"].isNullOrBlank() && cachedNode.isNotBlank()) {
            val sha = readNodeSha(cachedNode)
            if (sha.isNotBlank()) {
                st["partition_sha"] = sha
                dirty = true
            }
        }
        if (dirty) {
            writeRootStateMap(st)
        }
        initializedRootStore = true
        runCatching { maintainBootSetup() }.onFailure { StudioLog.e("boot", "boot setup check failed", it) }
    }

    private fun initializeOriginalBackupSafely() {
        val node = cachedNode
        if (node.isBlank()) return
        val dumpTmp = newStageFile("orig_dump", ".img")
        try {
            val ddRes = RootShell.cmd(
                "dd if=${shQuote(node)} of=${shQuote(dumpTmp.absolutePath)} bs=${LogoFormat.BLOCK} count=${LogoFormat.IMAGE_BLOCKS} 2>/dev/null",
                "chmod 644 ${shQuote(dumpTmp.absolutePath)}"
            ).exec()
            if (!ddRes.isSuccess || !dumpTmp.exists()) return

            val check = LogoFormat.validate(dumpTmp, strict = false)
            if (!check.valid) {
                appendRootLog("init: logo partition does not match known layout (${check.reason}); backup skipped")
                return
            }

            val slots = LogoFormat.extractSlotsFromImage(dumpTmp, rewrapOther = true)
            val slotHashes = slots.map { bmp ->
                val sha = LogoFormat.sha256Hex(bmp)
                val dstSlot = "$DATA_DIR/slots/$sha.bmp.gz"
                if (!RootShell.cmd("[ -f ${shQuote(dstSlot)} ]").exec().isSuccess) {
                    val tmpGz = newStageFile("slot_$sha", ".bmp.gz")
                    try {
                        tmpGz.writeBytes(LogoFormat.gzipCompress(bmp))
                        copyLocalToRoot(tmpGz, dstSlot)
                    } finally {
                        tmpGz.delete()
                    }
                }
                sha
            }

            val canonicalImageSha = if ("other" in check.kinds) {
                val probe = newStageFile("probe", ".img")
                try {
                    val gzList = slots.map { LogoFormat.gzipCompress(it) }
                    LogoFormat.buildLogoImage(gzList, loadHeaderBlock(), probe)
                } finally {
                    probe.delete()
                }
            } else {
                check.sha256
            }

            // Save original backup atomically
            val shaFile = newStageFile("orig_sha", ".txt")
            try {
                shaFile.writeText("${check.sha256}  logo_original.img\n")
                copyLocalToRoot(dumpTmp, "$DATA_DIR/backup/logo_original.img")
                copyLocalToRoot(shaFile, "$DATA_DIR/backup/logo_original.img.sha256")
                RootShell.cmd(
                    "mkdir -p $SD_DIR/backup 2>/dev/null || true",
                    "cp -f $DATA_DIR/backup/logo_original.img $SD_DIR/backup/logo_original.img 2>/dev/null || true",
                    "cp -f $DATA_DIR/backup/logo_original.img.sha256 $SD_DIR/backup/logo_original.img.sha256 2>/dev/null || true"
                ).exec()
            } finally {
                shaFile.delete()
            }

            // Write entries/original.prop if missing
            if (!RootShell.cmd("[ -f $DATA_DIR/entries/original.prop ]").exec().isSuccess) {
                val prop = buildEntryProp(
                    id = "original",
                    name = "Original on device",
                    source = "original",
                    slots = slotHashes,
                    locked = true,
                    hidden = false,
                    sourceFile = "logo partition at install",
                    frameTime = "",
                    imageSha = canonicalImageSha,
                    created = System.currentTimeMillis() / 1000L,
                    applied = ""
                )
                writeTextToRoot(prop, "$DATA_DIR/entries/original.prop")
            }

            // Generate restore_original_logo.zip on /sdcard/SweetLogoStudio/backup/
            val restoreZipStage = newStageFile("restore", ".zip")
            try {
                buildRecoveryZip(dumpTmp, check.sha256, restoreZipStage)
                copyLocalToRoot(restoreZipStage, "$SD_DIR/backup/restore_original_logo.zip")
            } catch (_: Throwable) {
                // Non-fatal if sdcard is unavailable right now
            } finally {
                restoreZipStage.delete()
            }

            appendRootLog("init: original backup saved (${check.sha256.take(12)}) kinds=[${check.kinds.joinToString(" ")}]")
        } finally {
            dumpTmp.delete()
        }
    }

    private fun readRootSnapshot(fast: Boolean): RootSnapshot {
        val node = cachedNode
        val liveSha = if (!fast && node.isNotBlank()) readNodeSha(node) else ""
        val liveSize = if (!fast && node.isNotBlank()) readNodeSize(node) else cachedNodeSize
        if (liveSize > 0) cachedNodeSize = liveSize

        val batch = RootShell.cmd(
            """
            echo "===STATE==="
            cat $DATA_DIR/state.prop 2>/dev/null
            echo "===BACKUP_SHA==="
            cut -c1-64 $DATA_DIR/backup/logo_original.img.sha256 2>/dev/null
            if [ -f $DATA_DIR/backup/logo_original.img ]; then
              if [ "${'$'}(stat -c %s $DATA_DIR/backup/logo_original.img 2>/dev/null || echo 0)" = "${LogoFormat.IMAGE_SIZE}" ]; then
                if [ "${if (fast) "1" else "0"}" = "1" ]; then
                  echo "===BACKUP_OK==="
                  echo "1"
                else
                  _bs=$(sha256sum $DATA_DIR/backup/logo_original.img 2>/dev/null | cut -c1-64)
                  _ws=$(cut -c1-64 $DATA_DIR/backup/logo_original.img.sha256 2>/dev/null)
                  echo "===BACKUP_OK==="
                  [ -n "${'$'}_ws" ] && [ "${'$'}_bs" = "${'$'}_ws" ] && echo "1" || echo "0"
                fi
              else
                echo "===BACKUP_OK==="
                echo "0"
              fi
            else
              echo "===BACKUP_OK==="
              echo "0"
            fi
            for f in $DATA_DIR/entries/*.prop; do
              [ -f "${'$'}f" ] || continue
              echo "===ENTRY:${'$'}(basename "${'$'}f" .prop)==="
              cat "${'$'}f"
            done
            for f in $DATA_DIR/anims/*/meta.prop; do
              [ -f "${'$'}f" ] || continue
              echo "===ANIM:${'$'}(basename "${'$'}(dirname "${'$'}f")")==="
              cat "${'$'}f"
            done
            echo "===LAST_BOOT==="
            head -n 1 $DATA_DIR/anims/last_boot.txt 2>/dev/null
            echo "===ANIM_TARGET==="
            _at=""
            for t in /apex/com.android.bootanimation/etc/bootanimation.zip /product/media/bootanimation.zip /oem/media/bootanimation.zip /system/media/bootanimation.zip; do
              [ -f "${'$'}t" ] && { _at="${'$'}t"; break; }
            done
            echo "${'$'}_at"
            echo "===LOG==="
            tail -n 400 $DATA_DIR/logs/studio.log 2>/dev/null
            """.trimIndent()
        ).exec()

        val sections = parseSections(batch.out)
        val state = parseProp(sections["STATE"].orEmpty()).toMutableMap()
        if (liveSha.isNotBlank()) {
            state["partition_sha"] = liveSha
            setRootState("partition_sha", liveSha)
        }
        val partitionSha = state["partition_sha"].orEmpty().ifBlank {
            if (node.isNotBlank()) readNodeSha(node).also {
                if (it.isNotBlank()) {
                    state["partition_sha"] = it
                    setRootState("partition_sha", it)
                }
            } else ""
        }

        val backupSha = sections["BACKUP_SHA"]?.trim().orEmpty()
        val backupOk = sections["BACKUP_OK"]?.trim() == "1" && backupSha.isNotBlank()

        val rawEntries = sections.entries
            .filter { it.key.startsWith("ENTRY:") }
            .mapNotNull { (_, body) -> parseLogoEntry(parseProp(body), partitionSha) }

        val entries = sortEntries(rawEntries)
        val activeAnimId = state["bootanim_active"].orEmpty()
        val rawAnims = sections.entries
            .filter { it.key.startsWith("ANIM:") }
            .mapNotNull { (_, body) -> parseBootAnimEntry(parseProp(body), activeAnimId) }
            .sortedByDescending { it.created }

        val currentEntry = entries.firstOrNull { it.current }?.id
            ?: state["current_entry"]?.ifBlank { "external" }
            ?: "external"

        val slot13 = if (state["slot13_default"] == Slot13Default.Original.value) {
            Slot13Default.Original
        } else {
            Slot13Default.Entry
        }

        val animTarget = sections["ANIM_TARGET"]?.trim().orEmpty()
            .ifBlank { "/product/media/bootanimation.zip" }

        val lastBootRaw = sections["LAST_BOOT"]?.trim().orEmpty()
        val info = DeviceInfo(
            deviceDetected = state["device_detected"]?.ifBlank { cachedDeviceDetected } ?: cachedDeviceDetected,
            deviceSelected = state["device_selected"]?.ifBlank { "auto" } ?: "auto",
            node = node,
            nodeSize = cachedNodeSize,
            partitionSha = partitionSha,
            currentEntry = currentEntry,
            backupOk = backupOk,
            backupSha = backupSha,
            backupSdPath = "$SD_DIR/backup/logo_original.img",
            slot13Default = slot13,
            dryRun = state["dry_run"] == "1",
            purgeOnUninstall = state["purge_on_uninstall"] == "1",
            rootAvailable = cachedRootAvailable,
            rootProvider = cachedRootProvider,
            demoMode = false
        )

        return RootSnapshot(
            deviceInfo = info,
            entries = entries,
            anims = rawAnims,
            activeAnimId = activeAnimId,
            lastBootStatus = lastBootRaw,
            animTarget = animTarget,
            studioLog = sections["LOG"].orEmpty(),
            pendingDetected = state["pending_detected"].orEmpty(),
            pendingReapply = state["pending_reapply"].orEmpty()
        )
    }

    private fun readDemoSnapshot(): RootSnapshot {
        val state = readPropFile(File(demoRootDir, "state.prop"))
        val partitionSha = state["partition_sha"].orEmpty()

        val rawEntries = File(demoRootDir, "entries").listFiles { f -> f.extension == "prop" }
            ?.mapNotNull { file -> parseLogoEntry(readPropFile(file), partitionSha) }
            .orEmpty()
        val entries = sortEntries(rawEntries)

        val activeAnimId = state["bootanim_active"].orEmpty()
        val anims = File(demoRootDir, "anims").listFiles { f -> f.isDirectory }
            ?.mapNotNull { dir ->
                val meta = File(dir, "meta.prop")
                if (meta.exists()) parseBootAnimEntry(readPropFile(meta), activeAnimId) else null
            }
            ?.sortedByDescending { it.created }
            .orEmpty()

        val currentEntry = entries.firstOrNull { it.current }?.id
            ?: state["current_entry"].orEmpty().ifBlank { entries.firstOrNull()?.id ?: "original" }

        val slot13 = if (state["slot13_default"] == Slot13Default.Original.value) {
            Slot13Default.Original
        } else {
            Slot13Default.Entry
        }

        val logFile = File(demoRootDir, "logs/studio.log")
        val logText = if (logFile.exists()) {
            logFile.readLines().takeLast(200).joinToString("\n")
        } else {
            "Demo mode active — using bundled seed packs from assets/seed/."
        }

        val info = DeviceInfo(
            deviceDetected = state["device_detected"]?.ifBlank { cachedDeviceDetected } ?: cachedDeviceDetected,
            deviceSelected = state["device_selected"]?.ifBlank { "auto" } ?: "auto",
            node = cachedNode.ifBlank { "/dev/block/sde47 (demo)" },
            nodeSize = if (cachedNodeSize > 0L) cachedNodeSize else 67108864L,
            partitionSha = partitionSha,
            currentEntry = currentEntry,
            backupOk = false,
            backupSha = "",
            backupSdPath = "$SD_DIR/backup/logo_original.img",
            slot13Default = slot13,
            dryRun = state["dry_run"] == "1",
            purgeOnUninstall = state["purge_on_uninstall"] == "1",
            rootAvailable = cachedRootAvailable,
            rootProvider = cachedRootProvider,
            demoMode = true
        )

        return RootSnapshot(
            deviceInfo = info,
            entries = entries,
            anims = anims,
            activeAnimId = activeAnimId,
            lastBootStatus = "Demo mode (no partition writes)",
            animTarget = "/product/media/bootanimation.zip",
            studioLog = logText
        )
    }

    // ------------------------------------------------------------------ previews & slots

    suspend fun loadEntryPreviewBitmap(entry: LogoEntry): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = "${entry.id}:${entry.slots.firstOrNull().orEmpty()}"
        previewCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        val bmp: Bitmap? = if (!cachedDemoMode) {
            val jpgStage = newStageFile("prev_${entry.id}", ".jpg")
            val pngStage = newStageFile("prev_${entry.id}", ".png")
            try {
                val res = RootShell.cmd(
                    """
                    if [ -f $DATA_DIR/previews/${entry.id}.jpg ]; then
                      cat $DATA_DIR/previews/${entry.id}.jpg > ${shQuote(jpgStage.absolutePath)}
                      echo "jpg"
                    elif [ -f $DATA_DIR/previews/${entry.id}.png ]; then
                      cat $DATA_DIR/previews/${entry.id}.png > ${shQuote(pngStage.absolutePath)}
                      echo "png"
                    fi
                    """.trimIndent()
                ).exec()
                when (res.out.firstOrNull()?.trim()) {
                    "jpg" -> BitmapFactory.decodeFile(jpgStage.absolutePath)
                    "png" -> BitmapFactory.decodeFile(pngStage.absolutePath)
                    else -> null
                }
            } finally {
                jpgStage.delete()
                pngStage.delete()
            }
        } else {
            val jpg = File(demoRootDir, "previews/${entry.id}.jpg")
            val png = File(demoRootDir, "previews/${entry.id}.png")
            when {
                jpg.exists() -> BitmapFactory.decodeFile(jpg.absolutePath)
                png.exists() -> BitmapFactory.decodeFile(png.absolutePath)
                else -> runCatching {
                    appContext.assets.open("seed/previews/${entry.id}.png").use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
        }

        val resolved = bmp ?: entry.slots.firstOrNull()?.let { slot0Hash ->
            loadSlotBitmap(slot0Hash)?.let { full ->
                val thumb = Bitmap.createScaledBitmap(full, 270, 600, true)
                val jpgOut = ByteArrayOutputStream(32768)
                thumb.compress(Bitmap.CompressFormat.JPEG, 86, jpgOut)
                savePreviewBytes(entry.id, jpgOut.toByteArray())
                thumb
            }
        }

        if (resolved != null) {
            previewCache.put(cacheKey, resolved)
        }
        resolved
    }

    suspend fun loadAnimPreviewBitmap(anim: BootAnimEntry): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = "${anim.id}:${anim.sha256}"
        animPreviewCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        val bmp: Bitmap? = if (!cachedDemoMode) {
            val stage = newStageFile("aprev_${anim.id}", ".jpg")
            try {
                val ok = RootShell.cmd(
                    "if [ -f $DATA_DIR/anims/${anim.id}/preview.jpg ]; then cat $DATA_DIR/anims/${anim.id}/preview.jpg > ${shQuote(stage.absolutePath)}; fi"
                ).exec().isSuccess && stage.length() > 0L
                if (ok) BitmapFactory.decodeFile(stage.absolutePath) else null
            } finally {
                stage.delete()
            }
        } else {
            val file = File(demoRootDir, "anims/${anim.id}/preview.jpg")
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        }

        if (bmp != null) {
            animPreviewCache.put(cacheKey, bmp)
        }
        bmp
    }

    /**
     * Read-only: extracts the first part folder (normally part0/) of an animation's stored zip
     * into cacheDir/anim_frames/<id>/ as numbered files and returns that directory.
     * Cached by sha256 (marker file); returns null when the zip is missing or has no frames.
     */
    suspend fun animFramesDir(anim: BootAnimEntry): File? = withContext(Dispatchers.IO) {
        if (!validIdRegex.matches(anim.id)) return@withContext null
        val outDir = File(appContext.cacheDir, "anim_frames/${anim.id}")
        val marker = File(outDir, ".sha256")
        fun cached(): List<File> =
            outDir.listFiles { f -> f.isFile && f.name.startsWith("f_") }?.sortedBy { it.name }.orEmpty()
        if (anim.sha256.isNotBlank() && marker.exists() && marker.readText() == anim.sha256 && cached().isNotEmpty()) {
            return@withContext outDir
        }
        val stage = newStageFile("anim_frames_${anim.id}", ".zip")
        try {
            if (!cachedDemoMode) {
                copyRootToLocal("$DATA_DIR/anims/${anim.id}/bootanimation.zip", stage)
            } else {
                val src = File(demoRootDir, "anims/${anim.id}/bootanimation.zip")
                if (!src.exists()) return@withContext null
                src.copyTo(stage, overwrite = true)
            }
            if (stage.length() == 0L) return@withContext null
            outDir.deleteRecursively()
            outDir.mkdirs()
            java.util.zip.ZipFile(stage).use { zip ->
                val desc = zip.getEntry("desc.txt")?.let { e ->
                    zip.getInputStream(e).bufferedReader().readLines()
                }.orEmpty()
                val partFolder = desc.map { it.trim().split(Regex("\\s+")) }
                    .firstOrNull { it.size >= 4 && (it[0] == "p" || it[0] == "c") }?.get(3) ?: "part0"
                val entries = zip.entries().asSequence()
                    .filter { !it.isDirectory && it.name.startsWith("$partFolder/") }
                    .sortedBy { it.name }
                    .toList()
                entries.forEachIndexed { i, e ->
                    val ext = e.name.substringAfterLast('.', "png").lowercase(Locale.US)
                    val dst = File(outDir, "f_%05d.%s".format(Locale.US, i, if (ext.length in 1..4) ext else "png"))
                    zip.getInputStream(e).use { input -> dst.outputStream().use { input.copyTo(it) } }
                }
            }
            if (cached().isEmpty()) {
                outDir.deleteRecursively()
                return@withContext null
            }
            marker.writeText(anim.sha256)
            outDir
        } catch (_: Exception) {
            outDir.deleteRecursively()
            null
        } finally {
            stage.delete()
        }
    }

    suspend fun loadSlotBitmap(slotHash: String): Bitmap? = withContext(Dispatchers.IO) {
        if (!validHashRegex.matches(slotHash)) return@withContext null
        slotCache.get(slotHash)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        val gzBytes = readSlotGzBytes(slotHash) ?: return@withContext null
        val bmpBytes = LogoFormat.gzipDecompress(gzBytes)
        val bitmap = LogoFormat.decodeSlotBmp(bmpBytes)
        slotCache.put(slotHash, bitmap)
        bitmap
    }

    // ------------------------------------------------------------------ apply & restore

    suspend fun applyLogo(
        entry: LogoEntry,
        slot13: Slot13Default,
        onStep: suspend (key: String, status: StepStatus, note: String, progress: Float) -> Unit
    ): FlashOutcome = withContext(Dispatchers.IO) {
        flashMutex.withLock {
            require(validIdRegex.matches(entry.id)) { "Invalid entry id" }
            require(entry.slots.size == 4) { "Entry does not have 4 slots" }

            // 1. Build
            onStep("build", StepStatus.Running, "Resolving 4 BMP slots", 0.10f)
            val resolvedSlots = resolveEntrySlots(entry, slot13)
            val slotGzList = resolvedSlots.map { hash ->
                readSlotGzBytes(hash) ?: error("Slot $hash missing from library")
            }
            val builtFile = newStageFile("build_${entry.id}", ".img")
            try {
                val builtSha = LogoFormat.buildLogoImage(slotGzList, loadHeaderBlock(), builtFile)
                onStep("build", StepStatus.Done, "Built ${builtSha.take(8)}…", 0.30f)

                // 2. Validate strictly
                onStep("validate", StepStatus.Running, "Checking LOGO!!!! table & BMP headers", 0.45f)
                val valResult = LogoFormat.validate(builtFile, strict = true)
                if (!valResult.valid || valResult.mode != "strict") {
                    onStep("validate", StepStatus.Error, valResult.reason, 0.50f)
                    error("Validation failed: ${valResult.reason}")
                }
                onStep("validate", StepStatus.Done, "Strict layout verified", 0.55f)

                // Demo mode path (no partition writes)
                if (cachedDemoMode) {
                    onStep("write", StepStatus.Running, "Demo mode simulation", 0.75f)
                    onStep("write", StepStatus.Done, "Simulated (no partition write)", 0.85f)
                    onStep("verify", StepStatus.Running, "Updating demo state", 0.92f)
                    val state = readPropFile(File(demoRootDir, "state.prop")).toMutableMap()
                    val already = state["partition_sha"] == builtSha
                    state["partition_sha"] = builtSha
                    state["current_entry"] = entry.id
                    writePropFile(File(demoRootDir, "state.prop"), state)
                    if (!already) {
                        incrementDemoEntryApplied(entry.id)
                    }
                    appendDemoLog("demo apply: ${entry.id} slot13=${slot13.value} sha=$builtSha")
                    onStep("verify", StepStatus.Done, "Demo state updated", 1.0f)
                    return@withLock FlashOutcome(
                        written = false,
                        already = already,
                        dryRun = true,
                        demoMode = true,
                        sha256 = builtSha,
                        message = if (already) {
                            "Demo mode: already active in demo library."
                        } else {
                            "Demo mode: built & strictly validated (${builtSha.take(12)}…). Root required to write /dev/block/sde47."
                        }
                    )
                }

                // Rooted hardware flash path
                val dryRun = getRootState("dry_run") == "1"
                val node = cachedNode
                require(node.isNotBlank() && cachedNodeSize >= LogoFormat.IMAGE_SIZE) {
                    "Logo partition not found or smaller than image"
                }

                // Never flash without a verified original backup!
                if (!verifyRootBackupIntact()) {
                    onStep("write", StepStatus.Error, "Original backup missing or damaged", 0.60f)
                    error("Original backup missing or damaged; refusing to write partition")
                }

                // Cache build under /data/adb/sweet_logo_studio/builds/<sha>.img
                val cachedBuildPath = "$DATA_DIR/builds/$builtSha.img"
                copyLocalToRoot(builtFile, cachedBuildPath)
                pruneRootBuilds()

                onStep("write", StepStatus.Running, "Checking current partition", 0.65f)
                val beforeSha = readNodeSha(node)
                if (beforeSha == builtSha) {
                    onStep("write", StepStatus.Done, "Already active on partition", 0.85f)
                    onStep("verify", StepStatus.Done, "SHA-256 matches", 1.0f)
                    setRootState("current_entry", entry.id)
                    setRootState("partition_sha", builtSha)
                    setRootState("last_written_sha", builtSha)
                    setRootState("pending_reapply", "")
                    setRootState("pending_detected", "")
                    appendRootLog("flash: partition already holds $builtSha")
                    return@withLock FlashOutcome(
                        written = false,
                        already = true,
                        dryRun = dryRun,
                        demoMode = false,
                        sha256 = builtSha,
                        message = "This logo is already on the partition."
                    )
                }

                if (dryRun) {
                    onStep("write", StepStatus.Done, "Dry run: skipped dd write", 0.85f)
                    onStep("verify", StepStatus.Done, "Dry run complete", 1.0f)
                    appendRootLog("flash: dry run, would write $builtSha over $beforeSha")
                    return@withLock FlashOutcome(
                        written = false,
                        already = false,
                        dryRun = true,
                        demoMode = false,
                        sha256 = builtSha,
                        message = "Dry run finished. Nothing was written."
                    )
                }

                // Write strictly validated image ONLY to logo partition
                onStep("write", StepStatus.Running, "Writing to $node", 0.72f)
                appendRootLog("flash: writing $builtSha to $node (was $beforeSha)")
                val writeRes = RootShell.cmd(
                    "dd if=${shQuote(cachedBuildPath)} of=${shQuote(node)} bs=${LogoFormat.BLOCK} count=${LogoFormat.IMAGE_BLOCKS} conv=fsync 2>>$DATA_DIR/logs/studio.log",
                    "sync",
                    "blockdev --flushbufs ${shQuote(node)} 2>/dev/null || true"
                ).exec()
                if (!writeRes.isSuccess) {
                    onStep("write", StepStatus.Error, "dd write failed", 0.78f)
                    error("Failed to write logo partition: ${writeRes.err.joinToString(" ")}")
                }
                onStep("write", StepStatus.Done, "Written & flushed", 0.85f)

                // Readback SHA-256 verification
                onStep("verify", StepStatus.Running, "Reading back partition SHA-256", 0.92f)
                val readbackSha = readNodeSha(node)
                if (readbackSha == builtSha) {
                    onStep("verify", StepStatus.Done, "Readback verified", 1.0f)
                    recordRootEntryApplied(entry.id, builtSha, slot13)
                    setRootState("current_entry", entry.id)
                    setRootState("partition_sha", builtSha)
                    setRootState("last_written_sha", builtSha)
                    setRootState("pending_reapply", "")
                    setRootState("pending_detected", "")
                    appendRootLog("flash: verified $builtSha")
                    return@withLock FlashOutcome(
                        written = true,
                        already = false,
                        dryRun = false,
                        demoMode = false,
                        sha256 = builtSha,
                        message = "Written and verified. Reboot to see the new logo."
                    )
                }

                // Readback mismatch -> auto-restore logo_original.img!
                onStep("verify", StepStatus.Error, "Mismatch! Auto-restoring original", 0.96f)
                appendRootLog("flash: VERIFY FAILED, read back $readbackSha, restoring original")
                val origPath = "$DATA_DIR/backup/logo_original.img"
                val backupSha = getBackupShaFromRoot()
                RootShell.cmd(
                    "dd if=${shQuote(origPath)} of=${shQuote(node)} bs=${LogoFormat.BLOCK} count=${LogoFormat.IMAGE_BLOCKS} conv=fsync 2>>$DATA_DIR/logs/studio.log",
                    "sync",
                    "blockdev --flushbufs ${shQuote(node)} 2>/dev/null || true"
                ).exec()
                val restoredSha = readNodeSha(node)
                if (restoredSha == backupSha && backupSha.isNotBlank()) {
                    setRootState("partition_sha", restoredSha)
                    setRootState("last_written_sha", restoredSha)
                    setRootState("current_entry", "original")
                    error("Written logo failed readback verification; the original logo was restored and verified.")
                } else {
                    error("Readback verification failed and auto-restore did not match. Restore via fastboot flash logo using $SD_DIR/backup/logo_original.img")
                }
            } finally {
                builtFile.delete()
            }
        }
    }

    suspend fun restoreOriginalLogo(dryRunOverride: Boolean? = null): FlashOutcome = withContext(Dispatchers.IO) {
        flashMutex.withLock {
            if (cachedDemoMode) {
                val first = loadSeedPacks().firstOrNull()
                val state = readPropFile(File(demoRootDir, "state.prop")).toMutableMap()
                state["current_entry"] = first?.id ?: "original"
                state["partition_sha"] = first?.image_sha256.orEmpty()
                writePropFile(File(demoRootDir, "state.prop"), state)
                return@withLock FlashOutcome(
                    written = false,
                    already = false,
                    dryRun = true,
                    demoMode = true,
                    sha256 = first?.image_sha256.orEmpty(),
                    message = "Demo mode: simulated restore."
                )
            }

            val node = cachedNode
            require(node.isNotBlank() && cachedNodeSize >= LogoFormat.IMAGE_SIZE) {
                "Logo partition not found"
            }
            require(verifyRootBackupIntact()) {
                "Original backup is missing or damaged"
            }

            val origPath = "$DATA_DIR/backup/logo_original.img"
            val origStage = newStageFile("orig_check", ".img")
            try {
                copyRootToLocal(origPath, origStage)
                val check = LogoFormat.validate(origStage, strict = false)
                require(check.valid) { "Backup failed layout check: ${check.reason}" }
                val expectedSha = getBackupShaFromRoot()
                require(check.sha256 == expectedSha) { "Backup SHA-256 mismatch" }

                val dryRun = dryRunOverride ?: (getRootState("dry_run") == "1")
                val beforeSha = readNodeSha(node)
                if (beforeSha == expectedSha) {
                    setRootState("current_entry", "original")
                    setRootState("partition_sha", expectedSha)
                    setRootState("last_written_sha", expectedSha)
                    setRootState("pending_reapply", "")
                    setRootState("pending_detected", "")
                    return@withLock FlashOutcome(
                        written = false,
                        already = true,
                        dryRun = dryRun,
                        demoMode = false,
                        sha256 = expectedSha,
                        message = "Original logo is already active."
                    )
                }

                if (dryRun) {
                    return@withLock FlashOutcome(
                        written = false,
                        already = false,
                        dryRun = true,
                        demoMode = false,
                        sha256 = expectedSha,
                        message = "Dry run: original backup verified, nothing written."
                    )
                }

                appendRootLog("restore: writing original backup $expectedSha to $node")
                RootShell.cmd(
                    "dd if=${shQuote(origPath)} of=${shQuote(node)} bs=${LogoFormat.BLOCK} count=${LogoFormat.IMAGE_BLOCKS} conv=fsync 2>>$DATA_DIR/logs/studio.log",
                    "sync",
                    "blockdev --flushbufs ${shQuote(node)} 2>/dev/null || true"
                ).exec()

                val readback = readNodeSha(node)
                if (readback != expectedSha) {
                    error("Restore readback mismatch ($readback != $expectedSha)")
                }

                setRootState("current_entry", "original")
                setRootState("partition_sha", expectedSha)
                setRootState("last_written_sha", expectedSha)
                setRootState("pending_reapply", "")
                setRootState("pending_detected", "")
                appendRootLog("restore: original restored and verified")
                FlashOutcome(
                    written = true,
                    already = false,
                    dryRun = false,
                    demoMode = false,
                    sha256 = expectedSha,
                    message = "Original restored and verified. Reboot to see it."
                )
            } finally {
                origStage.delete()
            }
        }
    }

    // ------------------------------------------------------------------ create custom logo & anim

    suspend fun saveCustomLogo(
        composited1080x2400: Bitmap,
        name: String,
        source: String,
        sourceFile: String,
        frameTime: String
    ): ImportOutcome = withContext(Dispatchers.IO) {
        flashMutex.withLock {
            require(source == "image" || source == "video") { "Unknown source: $source" }
            val slotBmp = LogoFormat.encodeSlotBmp(composited1080x2400)
            val slotSha = LogoFormat.sha256Hex(slotBmp)
            val slotGz = LogoFormat.gzipCompress(slotBmp)

            // Preview JPEG 270x600
            val thumb = Bitmap.createScaledBitmap(composited1080x2400, 270, 600, true)
            val thumbOut = ByteArrayOutputStream(32768)
            thumb.compress(Bitmap.CompressFormat.JPEG, 86, thumbOut)
            if (thumb !== composited1080x2400) thumb.recycle()
            val previewJpeg = thumbOut.toByteArray()

            // Store slot .bmp.gz
            storeSlotGzBytes(slotSha, slotGz)

            // Resolve slots 1 and 3 from original if available
            val origSlots = findEntrySlots("original")
            val fourSlots = if (origSlots.size == 4) {
                listOf(slotSha, origSlots[1], slotSha, origSlots[3])
            } else {
                listOf(slotSha, slotSha, slotSha, slotSha)
            }

            // Duplicate check
            findEntryIdBySlots(fourSlots)?.let { dupId ->
                return@withLock ImportOutcome(dupId, duplicate = true, kinds = listOf("reference"))
            }

            // Compute canonical image SHA
            val probe = newStageFile("probe_create", ".img")
            val imageSha = try {
                val gzList = fourSlots.map { readSlotGzBytes(it) ?: slotGz }
                LogoFormat.buildLogoImage(gzList, loadHeaderBlock(), probe)
            } finally {
                probe.delete()
            }

            val id = newEntryId(source)
            val prop = buildEntryProp(
                id = id,
                name = sanitizeName(name),
                source = source,
                slots = fourSlots,
                locked = false,
                hidden = false,
                sourceFile = sourceFile,
                frameTime = frameTime,
                imageSha = imageSha,
                created = System.currentTimeMillis() / 1000L,
                applied = ""
            )
            saveEntryProp(id, prop)
            savePreviewBytes(id, previewJpeg)
            appendLog("create: $id from $source $sourceFile")

            ImportOutcome(id = id, duplicate = false, kinds = listOf("reference"))
        }
    }

    suspend fun registerBuiltBootAnimation(
        build: BootAnimBuildResult,
        name: String,
        sourceFile: String,
        startSec: Float,
        logoEntryId: String
    ): BootAnimEntry = withContext(Dispatchers.IO) {
        flashMutex.withLock {
            val id = newEntryId("anim")
            val created = System.currentTimeMillis() / 1000L
            val cleanName = sanitizeName(name)
            val cleanSrc = sourceFile.replace("\n", "").replace("=", "").take(120)
            val startStr = String.format(Locale.US, "%.3f", startSec)

            val meta = buildString {
                appendLine("id=$id")
                appendLine("name=$cleanName")
                appendLine("frames=${build.frameCount}")
                appendLine("fps=${build.fps}")
                appendLine("mode=${build.mode.value}")
                appendLine("size=${build.sizeBytes}")
                appendLine("sha256=${build.sha256}")
                appendLine("source_file=$cleanSrc")
                appendLine("start=$startStr")
                appendLine("logo_entry=$logoEntryId")
                appendLine("created=$created")
            }

            if (!cachedDemoMode) {
                val animDir = "$DATA_DIR/anims/$id"
                RootShell.cmd("mkdir -p ${shQuote(animDir)}").exec()
                copyLocalToRoot(build.zipFile, "$animDir/bootanimation.zip")
                val prevStage = newStageFile("aprev_$id", ".jpg")
                try {
                    prevStage.writeBytes(build.previewJpeg)
                    copyLocalToRoot(prevStage, "$animDir/preview.jpg")
                } finally {
                    prevStage.delete()
                }
                writeTextToRoot(meta, "$animDir/meta.prop")
                RootShell.cmd(
                    "chmod 644 ${shQuote("$animDir/bootanimation.zip")} ${shQuote("$animDir/preview.jpg")} ${shQuote("$animDir/meta.prop")}",
                    "chcon u:object_r:system_file:s0 ${shQuote("$animDir/bootanimation.zip")} 2>/dev/null || true"
                ).exec()
            } else {
                val animDir = File(demoRootDir, "anims/$id").apply { mkdirs() }
                build.zipFile.copyTo(File(animDir, "bootanimation.zip"), overwrite = true)
                File(animDir, "preview.jpg").writeBytes(build.previewJpeg)
                File(animDir, "meta.prop").writeText(meta)
            }

            appendLog("anim: built $id (${build.frameCount} frames at ${build.fps} fps, ${build.mode.value}, ${build.sizeBytes} bytes)")
            BootAnimEntry(
                id = id,
                name = cleanName,
                frames = build.frameCount,
                fps = build.fps,
                mode = build.mode.value,
                size = build.sizeBytes,
                created = created,
                sourceFile = cleanSrc,
                logoEntry = logoEntryId,
                sha256 = build.sha256,
                active = false
            )
        }
    }

    // ------------------------------------------------------------------ import & export

    suspend fun scanImportFolder(): List<ImportFolderFile> = withContext(Dispatchers.IO) {
        val results = ArrayList<ImportFolderFile>()
        if (!cachedDemoMode) {
            RootShell.cmd("mkdir -p $SD_DIR/import $SD_DIR/export $SD_DIR/backup 2>/dev/null || true").exec()
            val listRes = RootShell.cmd(
                """
                for f in $SD_DIR/import/*; do
                  [ -f "${'$'}f" ] || continue
                  echo "${'$'}f|$(stat -c %s "${'$'}f" 2>/dev/null || echo 0)"
                done
                """.trimIndent()
            ).exec()
            for (line in listRes.out) {
                val sep = line.lastIndexOf('|')
                if (sep <= 0) continue
                val path = line.substring(0, sep)
                val size = line.substring(sep + 1).toLongOrNull() ?: 0L
                val name = File(path).name
                val type = detectImportFileType(name) {
                    if (name.lowercase(Locale.US).endsWith(".zip")) {
                        val tmpZip = newStageFile("scan_zip", ".zip")
                        try {
                            copyRootToLocal(path, tmpZip)
                            zipContainsLogoMember(tmpZip)
                        } catch (_: Throwable) {
                            false
                        } finally {
                            tmpZip.delete()
                        }
                    } else false
                }
                results.add(ImportFolderFile(name = name, path = path, type = type, size = size))
            }
        } else {
            val dirs = listOfNotNull(
                File(demoRootDir, "import").apply { mkdirs() },
                runCatching {
                    @Suppress("DEPRECATION")
                    File(Environment.getExternalStorageDirectory(), "SweetLogoStudio/import")
                }.getOrNull()?.takeIf { it.exists() && it.canRead() }
            )
            val seenPaths = HashSet<String>()
            for (dir in dirs) {
                dir.listFiles { f -> f.isFile }?.forEach { file ->
                    if (!seenPaths.add(file.absolutePath)) return@forEach
                    val type = detectImportFileType(file.name) {
                        zipContainsLogoMember(file)
                    }
                    results.add(
                        ImportFolderFile(
                            name = file.name,
                            path = file.absolutePath,
                            type = type,
                            size = file.length()
                        )
                    )
                }
            }
        }
        results.sortedBy { it.name.lowercase(Locale.US) }
    }

    suspend fun importSplashFromPath(path: String): ImportOutcome = withContext(Dispatchers.IO) {
        val fileName = File(path).name
        val stage = newStageFile("imp_src", ".bin")
        try {
            if (!cachedDemoMode && path.startsWith("/")) {
                copyRootToLocal(path, stage)
            } else {
                File(path).copyTo(stage, overwrite = true)
            }
            importStagedSplashFile(stage, fileName)
        } finally {
            stage.delete()
        }
    }

    suspend fun importSplashFromUri(uri: Uri, displayName: String? = null): ImportOutcome = withContext(Dispatchers.IO) {
        val name = displayName ?: queryDisplayName(appContext.contentResolver, uri) ?: "imported.zip"
        val stage = newStageFile("imp_uri", ".bin")
        try {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(stage).use { output ->
                    val buf = ByteArray(65536)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_DUMP_BYTES + 4096L) {
                            error("File is too large to be a logo image or splash zip")
                        }
                        output.write(buf, 0, n)
                    }
                }
            } ?: error("Cannot open selected file")
            importStagedSplashFile(stage, name)
        } finally {
            stage.delete()
        }
    }

    private suspend fun importStagedSplashFile(srcFile: File, originalName: String): ImportOutcome = flashMutex.withLock {
        val lower = originalName.lowercase(Locale.US)
        val rawLogoStage = newStageFile("imp_raw", ".img")
        val normalizedStage = newStageFile("imp_norm", ".img")
        try {
            val sourceType: String
            when {
                lower.endsWith(".zip") -> {
                    extractLogoFromZip(srcFile, rawLogoStage)
                    sourceType = "zip"
                }
                lower.endsWith(".img") || lower.endsWith(".bin") -> {
                    if (srcFile.length() > MAX_DUMP_BYTES + 4096L) {
                        error("Image exceeds 64 MiB maximum")
                    }
                    srcFile.copyTo(rawLogoStage, overwrite = true)
                    sourceType = "img"
                }
                else -> error("Unsupported file type for splash import: $originalName")
            }

            val normErr = LogoFormat.normalizeImageFile(rawLogoStage, normalizedStage)
            if (normErr != null) error(normErr)

            val check = LogoFormat.validate(normalizedStage, strict = false)
            if (!check.valid) error("Invalid logo image: ${check.reason}")

            val slots = LogoFormat.extractSlotsFromImage(normalizedStage, rewrapOther = true)
            val slotHashes = slots.map { bmp ->
                val sha = LogoFormat.sha256Hex(bmp)
                storeSlotGzBytes(sha, LogoFormat.gzipCompress(bmp))
                sha
            }

            findEntryIdBySlots(slotHashes)?.let { dupId ->
                return@withLock ImportOutcome(dupId, duplicate = true, kinds = check.kinds)
            }

            val canonicalSha = if ("other" in check.kinds) {
                val probe = newStageFile("imp_probe", ".img")
                try {
                    LogoFormat.buildLogoImage(slots.map { LogoFormat.gzipCompress(it) }, loadHeaderBlock(), probe)
                } finally {
                    probe.delete()
                }
            } else {
                check.sha256
            }

            val id = newEntryId(sourceType)
            val entryName = originalName.substringBeforeLast('.').ifBlank { "Imported logo" }
            val prop = buildEntryProp(
                id = id,
                name = sanitizeName(entryName),
                source = sourceType,
                slots = slotHashes,
                locked = false,
                hidden = false,
                sourceFile = originalName,
                frameTime = "",
                imageSha = canonicalSha,
                created = System.currentTimeMillis() / 1000L,
                applied = ""
            )
            saveEntryProp(id, prop)

            // Generate preview JPEG
            val slot0Bmp = LogoFormat.decodeSlotBmp(slots[0])
            try {
                val thumb = Bitmap.createScaledBitmap(slot0Bmp, 270, 600, true)
                val out = ByteArrayOutputStream(32768)
                thumb.compress(Bitmap.CompressFormat.JPEG, 86, out)
                if (thumb !== slot0Bmp) thumb.recycle()
                savePreviewBytes(id, out.toByteArray())
            } finally {
                slot0Bmp.recycle()
            }

            appendLog("import: $id from $originalName kinds=[${check.kinds.joinToString(" ")}]")
            ImportOutcome(id = id, duplicate = false, kinds = check.kinds)
        } finally {
            rawLogoStage.delete()
            normalizedStage.delete()
        }
    }

    suspend fun exportLogo(
        entry: LogoEntry,
        format: String,
        slot13: Slot13Default
    ): String = withContext(Dispatchers.IO) {
        require(validIdRegex.matches(entry.id)) { "Invalid entry id" }
        require(format == "img" || format == "zip") { "Format must be img or zip" }

        val resolvedSlots = resolveEntrySlots(entry, slot13)
        val slotGzList = resolvedSlots.map { hash ->
            readSlotGzBytes(hash) ?: error("Slot $hash missing from library")
        }

        val safeName = safeFileName(entry.name)
        val builtImg = newStageFile("exp_${entry.id}", ".img")
        val exportStage = newStageFile("exp_out", if (format == "zip") ".zip" else ".img")
        try {
            val sha = LogoFormat.buildLogoImage(slotGzList, loadHeaderBlock(), builtImg)
            val fileName = if (format == "zip") "${safeName}_splash.zip" else "${safeName}_logo.img"

            if (format == "img") {
                builtImg.copyTo(exportStage, overwrite = true)
            } else {
                buildRecoveryZip(builtImg, sha, exportStage)
            }

            val destPath = writeExportFile(exportStage, fileName, if (format == "img") "$sha  $fileName\n" else null)
            appendLog("export: ${entry.id} $format -> $destPath")
            destPath
        } finally {
            builtImg.delete()
            exportStage.delete()
        }
    }

    // ------------------------------------------------------------------ entry mutations

    suspend fun renameEntry(entryId: String, newName: String): String = withContext(Dispatchers.IO) {
        require(validIdRegex.matches(entryId)) { "Invalid entry id" }
        val clean = sanitizeName(newName)
        updateEntryProp(entryId, "name", clean)
        clean
    }

    suspend fun setEntryHidden(entryId: String, hidden: Boolean) = withContext(Dispatchers.IO) {
        require(validIdRegex.matches(entryId)) { "Invalid entry id" }
        updateEntryProp(entryId, "hidden", if (hidden) "1" else "0")
    }

    suspend fun deleteEntry(entry: LogoEntry) = withContext(Dispatchers.IO) {
        flashMutex.withLock {
            require(validIdRegex.matches(entry.id)) { "Invalid entry id" }
            require(!entry.locked) { "Built-in entries cannot be deleted; hide them instead" }
            require(!entry.current) { "This logo is currently active" }

            if (!cachedDemoMode) {
                RootShell.cmd(
                    "rm -f $DATA_DIR/entries/${entry.id}.prop $DATA_DIR/previews/${entry.id}.jpg $DATA_DIR/previews/${entry.id}.png"
                ).exec()
                gcRootSlots()
            } else {
                File(demoRootDir, "entries/${entry.id}.prop").delete()
                File(demoRootDir, "previews/${entry.id}.jpg").delete()
                File(demoRootDir, "previews/${entry.id}.png").delete()
                gcDemoSlots()
            }
            appendLog("delete: ${entry.id}")
        }
    }

    // ------------------------------------------------------------------ boot animation operations

    suspend fun applyBootAnim(anim: BootAnimEntry) = withContext(Dispatchers.IO) {
        flashMutex.withLock {
            require(validIdRegex.matches(anim.id)) { "Invalid animation id" }
            if (!cachedDemoMode) {
                val animZip = "$DATA_DIR/anims/${anim.id}/bootanimation.zip"
                val checkRes = RootShell.cmd(
                    "[ -f ${shQuote(animZip)} ]",
                    "test \"$(sha256sum ${shQuote(animZip)} | cut -c1-64)\" = ${shQuote(anim.sha256)}"
                ).exec()
                require(checkRes.isSuccess) { "Animation file missing or fails hash check" }

                RootShell.cmd(
                    "chcon u:object_r:system_file:s0 ${shQuote(animZip)} 2>/dev/null || true",
                    "chmod 644 ${shQuote(animZip)}",
                    "echo 0 > $DATA_DIR/anims/boot_count"
                ).exec()
                setRootState("bootanim_active", anim.id)
                appendRootLog("anim: ${anim.id} (${anim.name}) set as boot animation (next boot)")
                rebuildActiveZip("animation applied")
            } else {
                val animZip = File(demoRootDir, "anims/${anim.id}/bootanimation.zip")
                require(animZip.exists()) { "Animation file missing" }
                val state = readPropFile(File(demoRootDir, "state.prop")).toMutableMap()
                state["bootanim_active"] = anim.id
                writePropFile(File(demoRootDir, "state.prop"), state)
                appendDemoLog("demo anim: ${anim.id} marked active")
            }
        }
    }

    private fun installBootScript() {
        writeTextToRoot(BootScript.text, BootScript.PATH)
        val ready = RootShell.cmd("chmod 755 ${BootScript.PATH}", "[ -x ${BootScript.PATH} ]").exec()
        check(ready.isSuccess) { "Could not set the animation up for startup" }
    }

    private fun removeBootScript() {
        RootShell.cmd("rm -f ${BootScript.PATH}").exec()
    }

    suspend fun turnOffBootAnim() = withContext(Dispatchers.IO) {
        flashMutex.withLock {
            if (!cachedDemoMode) {
                setRootState("bootanim_active", "")
                appendRootLog("anim: boot animation reset to ROM default")
                rebuildActiveZip("animation turned off")
            } else {
                val state = readPropFile(File(demoRootDir, "state.prop")).toMutableMap()
                state["bootanim_active"] = ""
                writePropFile(File(demoRootDir, "state.prop"), state)
            }
        }
    }

    suspend fun renameBootAnim(animId: String, newName: String): String = withContext(Dispatchers.IO) {
        require(validIdRegex.matches(animId)) { "Invalid animation id" }
        val clean = sanitizeName(newName)
        if (!cachedDemoMode) {
            val metaPath = "$DATA_DIR/anims/$animId/meta.prop"
            val current = RootShell.cmd("cat ${shQuote(metaPath)}").exec().out.joinToString("\n")
            val props = parseProp(current).toMutableMap()
            props["name"] = clean
            writeTextToRoot(serializeProp(props), metaPath)
        } else {
            val metaFile = File(demoRootDir, "anims/$animId/meta.prop")
            val props = readPropFile(metaFile).toMutableMap()
            props["name"] = clean
            writePropFile(metaFile, props)
        }
        clean
    }

    suspend fun deleteBootAnim(anim: BootAnimEntry) = withContext(Dispatchers.IO) {
        flashMutex.withLock {
            require(validIdRegex.matches(anim.id)) { "Invalid animation id" }
            require(!anim.active) { "Turn this animation off before deleting it" }
            if (!cachedDemoMode) {
                RootShell.cmd("rm -rf $DATA_DIR/anims/${anim.id}").exec()
                appendRootLog("anim: deleted ${anim.id}")
            } else {
                File(demoRootDir, "anims/${anim.id}").deleteRecursively()
            }
        }
    }

    suspend fun exportBootAnim(anim: BootAnimEntry): String = withContext(Dispatchers.IO) {
        require(validIdRegex.matches(anim.id)) { "Invalid animation id" }

        val safeName = safeFileName(anim.name)
        val rawZipStage = newStageFile("anim_raw_${anim.id}", ".zip")
        val exportStage = newStageFile("anim_exp_${anim.id}", ".zip")
        try {
            if (!cachedDemoMode) {
                copyRootToLocal("$DATA_DIR/anims/${anim.id}/bootanimation.zip", rawZipStage)
            } else {
                File(demoRootDir, "anims/${anim.id}/bootanimation.zip").copyTo(rawZipStage, overwrite = true)
            }

            require(rawZipStage.exists() && rawZipStage.length() > 0L) { "Animation zip missing" }
            if (anim.sha256.isNotBlank()) {
                require(LogoFormat.sha256Hex(rawZipStage) == anim.sha256) {
                    "Animation file fails SHA-256 check"
                }
            }

            val fileName = "${safeName}_bootanimation.zip"
            rawZipStage.copyTo(exportStage, overwrite = true)

            val destPath = writeExportFile(exportStage, fileName, null)
            appendLog("anim: export ${anim.id} -> $destPath")
            destPath
        } finally {
            rawZipStage.delete()
            exportStage.delete()
        }
    }

    // ------------------------------------------------------------------ settings, firmware, logs, reboot

    suspend fun updateSetting(key: String, value: String) = withContext(Dispatchers.IO) {
        when (key) {
            "device_selected" -> require(value in setOf("auto", "sweet", "sweetin"))
            "slot13_default" -> require(value in setOf("entry", "original"))
            "dry_run", "purge_on_uninstall" -> require(value in setOf("0", "1"))
            else -> error("Unknown setting: $key")
        }
        if (!cachedDemoMode) {
            setRootState(key, value)
            appendRootLog("settings: $key=$value")
        } else {
            val file = File(demoRootDir, "state.prop")
            val props = readPropFile(file).toMutableMap()
            props[key] = value
            writePropFile(file, props)
        }
    }

    suspend fun dismissBanner() = withContext(Dispatchers.IO) {
        if (!cachedDemoMode) {
            setRootState("pending_reapply", "")
            setRootState("pending_detected", "")
        }
    }

    suspend fun readFirmwareInfo(): FirmwareInfoOutcome = withContext(Dispatchers.IO) {
        if (!cachedRootAvailable) {
            return@withContext FirmwareInfoOutcome(
                vendorFingerprint = readLocalProp("ro.vendor.build.fingerprint").ifBlank {
                    "Demo mode (root required to inspect bootloader partitions)"
                },
                parts = emptyList()
            )
        }

        val stringsBin = if (cachedBusybox.isNotBlank()) "${shQuote(cachedBusybox)} strings" else "strings"
        val res = RootShell.cmd(
            """
            echo "FP=$(getprop ro.vendor.build.fingerprint 2>/dev/null)"
            for p in xbl abl tz aop hyp modem keymaster; do
              n="/dev/block/bootdevice/by-name/${'$'}p"
              [ -e "${'$'}n" ] || continue
              v=$(dd if="${'$'}n" bs=1048576 count=16 2>/dev/null | $stringsBin -n 10 2>/dev/null | grep -oE '(QC|OEM)_IMAGE_VERSION_STRING=[^ ]+' | sed 's/_IMAGE_VERSION_STRING=/:/' | sort -u | xargs)
              s=$(dd if="${'$'}n" bs=1048576 2>/dev/null | sha256sum | cut -c1-64)
              echo "PART|${'$'}p|${'$'}v|${'$'}s"
            done
            """.trimIndent()
        ).exec()

        var fp = ""
        val parts = ArrayList<FirmwarePart>()
        for (line in res.out) {
            when {
                line.startsWith("FP=") -> fp = line.removePrefix("FP=").trim()
                line.startsWith("PART|") -> {
                    val cols = line.split('|', limit = 4)
                    if (cols.size == 4) {
                        parts.add(FirmwarePart(part = cols[1], version = cols[2], sha256 = cols[3]))
                    }
                }
            }
        }
        FirmwareInfoOutcome(vendorFingerprint = fp, parts = parts)
    }

    suspend fun readStudioLog(): String = withContext(Dispatchers.IO) {
        StudioLog.flushNow()
        if (!cachedDemoMode) {
            Shell.cmd("tail -n 1500 ${StudioLog.ROOT_LOG_PATH} 2>/dev/null").exec().out.joinToString("\n")
        } else {
            val f = File(demoRootDir, "logs/studio.log")
            if (f.exists()) f.readLines().takeLast(200).joinToString("\n") else ""
        }
    }

    private val rebooting = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * One clean reboot. The old `svc power reboot || reboot` could fire the second command when the
     * system killed `svc` mid-shutdown, so only one is ever sent now, and a second tap is ignored.
     */
    suspend fun rebootDevice(): Boolean = withContext(Dispatchers.IO) {
        if (!cachedRootAvailable) return@withContext false
        if (!rebooting.compareAndSet(false, true)) {
            StudioLog.w("power", "reboot already requested; ignoring the repeat")
            return@withContext true
        }
        StudioLog.i("power", "reboot requested by user; active zip: ${describeActiveForLog()}")
        StudioLog.flushNow()
        RootShell.cmd("sync").exec()
        val res = RootShell.cmd(
            "if command -v svc >/dev/null 2>&1; then svc power reboot >/dev/null 2>&1 & else setprop sys.powerctl reboot; fi"
        ).exec()
        if (!res.isSuccess) rebooting.set(false)
        res.isSuccess
    }

    // ------------------------------------------------------------------ boot sound, active zip, debugging

    @Volatile private var startupLogged = false

    private fun logStartupOnce() {
        if (startupLogged) return
        startupLogged = true
        if (!cachedDemoMode) {
            val previous = Shell.cmd("tail -n 400 ${StudioLog.ROOT_LOG_PATH} 2>/dev/null").exec().out
            StudioLog.seedTail(previous)
        }
        StudioLog.i(
            "app",
            "==== app started: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) on ${Build.MANUFACTURER} ${Build.MODEL} " +
                "(${Build.DEVICE}), Android ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT}, ROM ${Build.DISPLAY}; " +
                "root: $cachedRootProvider; mode: ${if (cachedDemoMode) "demo" else "root"}; logo node: ${cachedNode.ifBlank { "none" }}",
        )
    }

    private fun rootState(): Map<String, String> =
        parseProp(RootShell.cmd("cat $DATA_DIR/state.prop 2>/dev/null").exec().out.joinToString("\n"))

    /**
     * Runs on every app start with root: keeps a copy of the ROM's own boot animation (needed for a
     * sound without a custom animation), replaces a boot script from an older version, and builds the
     * active zip for setups made before it existed.
     */
    private fun maintainBootSetup() {
        captureStockZipIfClean()
        val state = rootState()
        val wanted = state["bootanim_active"].orEmpty().isNotBlank() || state["bootsound_active"].orEmpty().isNotBlank()
        val head = RootShell.cmd("head -n 2 ${BootScript.PATH} 2>/dev/null").exec().out.joinToString("\n")
        val hasActive = RootShell.cmd("[ -s $DATA_DIR/active/bootanimation.zip ]").exec().isSuccess
        when {
            wanted && !hasActive -> rebuildActiveZip("update: building the zip the phone boots with")
            wanted && !head.contains("boot script v${BootScript.VERSION}") -> {
                installBootScript()
                StudioLog.i("boot", "replaced an older boot script with v${BootScript.VERSION}")
            }
            !wanted && head.isNotBlank() -> {
                removeBootScript()
                StudioLog.i("boot", "removed a boot script with nothing to mount")
            }
        }
        val count = RootShell.cmd("cat $DATA_DIR/anims/boot_count 2>/dev/null").exec().out.firstOrNull()?.trim()?.toIntOrNull() ?: 0
        if (count > 0) StudioLog.w("boot", "boot counter is $count at app start (should be 0 after a finished boot)")
    }

    /** Copies the ROM's boot animation while nothing is mounted over it. Returns its path, or null. */
    private fun captureStockZipIfClean(): String? {
        val res = RootShell.cmd(
            """
            src=""; mounted=0
            for t in /product/media/bootanimation.zip /system/media/bootanimation.zip /oem/media/bootanimation.zip; do
              [ -f "${'$'}t" ] || continue
              if grep -q " ${'$'}t " /proc/self/mountinfo; then mounted=1; else src="${'$'}t"; fi
              break
            done
            S=$DATA_DIR/stock/bootanimation.zip
            mkdir -p $DATA_DIR/stock
            if [ -n "${'$'}src" ]; then
              if [ ! -f "${'$'}S" ] || [ "${'$'}(stat -c %s "${'$'}src")" != "${'$'}(stat -c %s "${'$'}S")" ]; then
                cp -f "${'$'}src" "${'$'}S.tmp" && mv -f "${'$'}S.tmp" "${'$'}S" && echo "COPIED=1"
              fi
              echo "${'$'}src" > $DATA_DIR/stock/source.txt
            fi
            echo "SRC=${'$'}src"
            echo "MOUNTED=${'$'}mounted"
            [ -s "${'$'}S" ] && echo "HAVE=1"
            """.trimIndent()
        ).exec()
        val map = parseProp(res.out.joinToString("\n"))
        if (map["COPIED"] == "1") StudioLog.i("boot", "saved a copy of the ROM's boot animation from ${map["SRC"]}")
        return if (map["HAVE"] == "1") "$DATA_DIR/stock/bootanimation.zip" else null
    }

    /**
     * Builds `active/bootanimation.zip`, the one file the boot script mounts: the chosen animation (or
     * the ROM's own) plus the chosen sound as `audio.wav` in its first part. With neither chosen, it
     * removes the script so the ROM default plays.
     */
    private fun rebuildActiveZip(reason: String) {
        val state = rootState()
        val animId = state["bootanim_active"].orEmpty().takeIf { validIdRegex.matches(it) }
        val soundId = state["bootsound_active"].orEmpty()
        val soundPath = "$DATA_DIR/sound/bootaudio.wav"
        val hasSound = soundId.isNotBlank() && RootShell.cmd("[ -s $soundPath ]").exec().isSuccess
        val active = "$DATA_DIR/active/bootanimation.zip"

        if (animId == null && !hasSound) {
            RootShell.cmd("rm -f $active $DATA_DIR/active/info.prop").exec()
            removeBootScript()
            StudioLog.i("boot", "$reason: nothing custom is set, boot script removed, the ROM default plays")
            return
        }
        val source = if (animId != null) {
            "$DATA_DIR/anims/$animId/bootanimation.zip"
        } else {
            captureStockZipIfClean() ?: error(
                "Couldn't read the ROM's own boot animation while a custom one is mounted. " +
                    "Restart once with the custom animation off, then set the sound again.",
            )
        }
        check(RootShell.cmd("[ -s ${shQuote(source)} ]").exec().isSuccess) { "Boot animation file missing: $source" }

        if (!hasSound) {
            val res = RootShell.cmd(
                "mkdir -p $DATA_DIR/active",
                "cp -f ${shQuote(source)} $active.tmp && mv -f $active.tmp $active",
            ).exec()
            check(res.isSuccess) { "Could not prepare the boot animation: ${res.err.joinToString(" ")}" }
        } else {
            val srcLocal = newStageFile("active_src", ".zip")
            val wavLocal = newStageFile("active_snd", ".wav")
            val outLocal = newStageFile("active_out", ".zip")
            try {
                copyRootToLocal(source, srcLocal)
                copyRootToLocal(soundPath, wavLocal)
                val result = BootZipComposer.compose(srcLocal, wavLocal.readBytes(), outLocal)
                copyLocalToRoot(outLocal, active)
                StudioLog.i(
                    "sound",
                    "attached $soundId as ${result.partFolder}/audio.wav (${wavLocal.length() / 1024} KB) to " +
                        "${if (animId != null) "animation $animId" else "the ROM animation"}; " +
                        "${result.entries} files copied, ${result.droppedAudio} old audio.wav dropped",
                )
            } finally {
                srcLocal.delete(); wavLocal.delete(); outLocal.delete()
            }
            val play = RootShell.cmd("getprop persist.sys.bootanim.play_sound").exec().out.firstOrNull()?.trim().orEmpty()
            if (play == "0" || play == "false") {
                RootShell.cmd("setprop persist.sys.bootanim.play_sound 1").exec()
                StudioLog.w("sound", "persist.sys.bootanim.play_sound was '$play' (boot sounds muted); set it to 1")
            }
        }

        val info = RootShell.cmd(
            "chcon u:object_r:system_file:s0 $active 2>/dev/null || true",
            "chmod 644 $active",
            "echo SIZE=$(stat -c %s $active)",
            "echo SHA=$(sha256sum $active | cut -c1-64)",
        ).exec().out.joinToString("\n").let(::parseProp)
        writeTextToRoot(
            serializeProp(
                mapOf(
                    "anim" to (animId ?: "stock"),
                    "sound" to (if (hasSound) soundId else ""),
                    "source" to source,
                    "size" to info["SIZE"].orEmpty(),
                    "sha256" to info["SHA"].orEmpty(),
                    "built" to SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date()),
                ),
            ),
            "$DATA_DIR/active/info.prop",
        )
        installBootScript()
        RootShell.cmd("echo 0 > $DATA_DIR/anims/boot_count").exec()
        StudioLog.i(
            "boot",
            "$reason: active zip ready (anim=${animId ?: "stock"}, sound=${if (hasSound) soundId else "none"}, " +
                "${info["SIZE"]} bytes, sha ${info["SHA"].orEmpty().take(12)}); boot script v${BootScript.VERSION} installed",
        )
    }

    /**
     * Sets the sound played at startup ([wav] is 16-bit PCM WAV), or turns it off with null. It plays
     * from the next boot, with the custom animation or with the ROM's own.
     */
    suspend fun setBootSound(wav: ByteArray?, soundId: String) = withContext(Dispatchers.IO) {
        flashMutex.withLock {
            val id = soundId.filter { it.isLetterOrDigit() || it == '_' }.take(64)
            if (cachedDemoMode) {
                val file = File(demoRootDir, "state.prop")
                val props = readPropFile(file).toMutableMap()
                props["bootsound_active"] = if (wav != null) id else ""
                writePropFile(file, props)
                appendDemoLog("demo sound: ${if (wav != null) "$id marked active" else "turned off"}")
                return@withLock
            }
            if (wav != null) {
                val stage = newStageFile("bootaudio", ".wav")
                try {
                    stage.writeBytes(wav)
                    copyLocalToRoot(stage, "$DATA_DIR/sound/bootaudio.wav")
                } finally {
                    stage.delete()
                }
                setRootState("bootsound_active", id)
            } else {
                RootShell.cmd("rm -f $DATA_DIR/sound/bootaudio.wav").exec()
                setRootState("bootsound_active", "")
            }
            rebuildActiveZip(if (wav != null) "boot sound set to $id" else "boot sound turned off")
        }
    }

    private fun describeActiveForLog(): String =
        RootShell.cmd("cat $DATA_DIR/active/info.prop 2>/dev/null").exec().out
            .filter { it.isNotBlank() }.joinToString(", ").ifBlank { "none (ROM default)" }

    /**
     * The debugger: checks every piece the custom boot animation and sound depend on and says in
     * plain words what is wrong. The report is also saved next to the log.
     */
    suspend fun runDiagnostics(): String = withContext(Dispatchers.IO) {
        StudioLog.i("debug", "diagnostics started")
        StudioLog.flushNow()
        val report = if (cachedDemoMode) {
            "Demo mode: no root, or not a Redmi Note 10 Pro. Nothing on the phone can be checked.\n" +
                "Root provider: $cachedRootProvider"
        } else {
            buildDiagnostics()
        }
        val problems = report.lines().count { it.startsWith("!! ") }
        StudioLog.i("debug", "diagnostics finished: $problems problem(s) found")
        if (!cachedDemoMode) {
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            runCatching { writeTextToRoot(report, "$DATA_DIR/logs/diagnostics_$ts.txt") }
            RootShell.cmd("ls -1t $DATA_DIR/logs/diagnostics_*.txt 2>/dev/null | tail -n +6 | while read -r f; do rm -f \"${'$'}f\"; done").exec()
        }
        report
    }

    private fun buildDiagnostics(): String {
        val sh = RootShell.cmd(
            """
            p() { echo "${'$'}1=${'$'}(getprop ${'$'}1)"; }
            echo "===DEVICE==="
            p ro.product.device; p ro.product.model; p ro.build.fingerprint; p ro.build.display.id; p ro.build.version.release
            p ro.miui.ui.version.name; p ro.mi.os.version.name; p ro.crdroid.version; p ro.lineage.version
            echo "selinux=$(getenforce 2>/dev/null)"; echo "uptime_s=$(cut -d' ' -f1 /proc/uptime)"
            echo "===BOOT==="
            p ro.boot.bootreason; p sys.boot.reason; p sys.boot.reason.last; p persist.sys.boot.reason
            echo "reason_history=$(getprop persist.sys.boot.reason.history | head -n 5 | tr '\n' ' ')"
            p sys.boot_completed; p init.svc.bootanim; p service.bootanim.exit; p ro.boottime.bootanim
            p persist.sys.bootanim.play_sound; p debug.sf.nobootanimation; p persist.sys.disable_bootanim
            echo "===STATE==="
            cat $DATA_DIR/state.prop 2>/dev/null
            echo "===ACTIVE==="
            cat $DATA_DIR/active/info.prop 2>/dev/null
            ls -lZ $DATA_DIR/active/bootanimation.zip 2>&1
            echo "live_sha=$(sha256sum $DATA_DIR/active/bootanimation.zip 2>/dev/null | cut -c1-64)"
            echo "boot_count=$(cat $DATA_DIR/anims/boot_count 2>/dev/null)"
            echo "last_boot=$(head -n 1 $DATA_DIR/anims/last_boot.txt 2>/dev/null)"
            echo "===SCRIPT==="
            ls -lZ ${BootScript.PATH} 2>&1
            head -n 2 ${BootScript.PATH} 2>/dev/null | tail -n 1
            ls -l /data/adb/post-fs-data.d 2>&1 | head -n 20
            echo "===TARGETS==="
            for t in ${BootScript.TARGETS.joinToString(" ")}; do
              [ -e "${'$'}t" ] || continue
              m=no; grep -q " ${'$'}t " /proc/self/mountinfo && m=yes
              echo "${'$'}t exists=yes mounted=${'$'}m size=$(stat -c %s "${'$'}t" 2>/dev/null) sha=$(sha256sum "${'$'}t" 2>/dev/null | cut -c1-12)"
            done
            echo "===BOOTS==="
            ls -1 ${StudioLog.BOOT_DIAG_DIR} 2>/dev/null | tail -n 6
            L=$(ls -1d ${StudioLog.BOOT_DIAG_DIR}/*/ 2>/dev/null | sort | tail -n 1)
            echo "===PSTORE==="
            if [ -n "${'$'}L" ] && [ -d "${'$'}L/pstore" ]; then
              for f in "${'$'}L"/pstore/*; do
                echo "--- ${'$'}(basename "${'$'}f") (last kernel lines before the previous boot ended)"
                grep -iE 'panic|watchdog|reboot|restart|shutdown|power.?off|oops|bug:|thermal|ocp|undervolt' "${'$'}f" 2>/dev/null | tail -n 25
                tail -n 8 "${'$'}f" 2>/dev/null
              done
            fi
            echo "===ANIMLOG==="
            logcat -d -b main,system,crash 2>/dev/null | grep -iE 'bootanim|BootAnimation|audioplay' | tail -n 40
            echo "===DENIALS==="
            dmesg 2>/dev/null | grep 'avc: *denied' | grep -iE 'bootanim|sweet_logo' | tail -n 15
            echo "===BOOTLOG==="
            grep -E ' [A-Z]/boot ' ${StudioLog.ROOT_LOG_PATH} 2>/dev/null | tail -n 30
            """.trimIndent()
        ).exec()
        val sec = parseSections(sh.out)
        val boot = parseProp(sec["BOOT"].orEmpty())
        val state = parseProp(sec["STATE"].orEmpty())
        val active = parseProp(sec["ACTIVE"].orEmpty())
        val targets = sec["TARGETS"].orEmpty().lines().filter { it.isNotBlank() }
        val problems = ArrayList<String>()
        val notes = ArrayList<String>()

        val animId = state["bootanim_active"].orEmpty()
        val soundId = state["bootsound_active"].orEmpty()
        val wanted = animId.isNotBlank() || soundId.isNotBlank()
        val scriptText = sec["SCRIPT"].orEmpty()
        if (wanted && !scriptText.contains(BootScript.PATH.substringAfterLast('/'))) problems += "Boot script is missing: nothing will be mounted at startup. Apply the animation again."
        if (wanted && scriptText.contains(BootScript.PATH) && !scriptText.contains("boot script v${BootScript.VERSION}")) problems += "Boot script is an old version. Open the app once with root to update it."
        if (wanted && scriptText.contains(BootScript.PATH) && !Regex("-rwx").containsMatchIn(scriptText)) problems += "Boot script is not executable, so KernelSU/Magisk won't run it."
        if (wanted && active["sha256"].isNullOrBlank()) problems += "The active zip has not been built."
        val liveSha = Regex("live_sha=([0-9a-f]{64})").find(sec["ACTIVE"].orEmpty())?.groupValues?.get(1)
        if (liveSha != null && active["sha256"].orEmpty().isNotBlank() && liveSha != active["sha256"]) problems += "Active zip changed after it was built (hash mismatch)."
        val count = Regex("boot_count=(\\d+)").find(sec["ACTIVE"].orEmpty())?.groupValues?.get(1)?.toIntOrNull() ?: 0
        if (count > 0 && boot["sys.boot_completed"] == "1") problems += "Boot counter is $count after a finished boot: the boot script's background step didn't run."
        if (wanted && boot["sys.boot_completed"] == "1" && targets.none { it.contains("mounted=yes") }) {
            problems += "Nothing is mounted over the ROM's boot animation right now, so this boot used the ROM default. See the boot lines below for why."
        }
        if (targets.isEmpty()) problems += "No boot animation file found at any known path; this ROM keeps it somewhere else."
        val reason = boot["ro.boot.bootreason"].orEmpty()
        if (reason.isNotBlank() && !reason.equals("reboot", true) && !reason.equals("normal", true) && !reason.startsWith("reboot,", true)) {
            notes += "This boot's reason is '$reason' (not a normal reboot). The kernel log of the boot before it is under PSTORE below."
        }
        if (soundId.isNotBlank() && (boot["persist.sys.bootanim.play_sound"] == "0" || boot["persist.sys.bootanim.play_sound"] == "false")) {
            problems += "persist.sys.bootanim.play_sound is off: the ROM mutes boot sounds."
        }
        val exit = boot["service.bootanim.exit"].orEmpty()
        if (boot["init.svc.bootanim"] == "restarting") problems += "bootanim keeps restarting: it is crashing on the zip."
        if (sec["DENIALS"].orEmpty().isNotBlank()) problems += "SELinux denied the boot animation something (see DENIALS)."

        // Check the zip itself the way the boot animation reads it.
        val zipReport = StringBuilder()
        if (active["sha256"].orEmpty().isNotBlank()) {
            val local = newStageFile("diag_active", ".zip")
            try {
                copyRootToLocal("$DATA_DIR/active/bootanimation.zip", local)
                java.util.zip.ZipFile(local).use { zip ->
                    val entries = zip.entries().toList().filter { !it.isDirectory }
                    val compressed = entries.count { it.method != ZipEntry.STORED }
                    val desc = zip.getEntry("desc.txt")?.let { e -> zip.getInputStream(e).use { it.readBytes().toString(Charsets.UTF_8) } }
                    val audio = entries.filter { it.name.endsWith("/audio.wav") }
                    zipReport.appendLine("entries: ${entries.size}, compressed: $compressed, audio: ${audio.joinToString { it.name }.ifBlank { "none" }}")
                    zipReport.appendLine("desc.txt: ${desc?.lines()?.filter { it.isNotBlank() }?.take(6)?.joinToString(" | ") ?: "MISSING"}")
                    if (desc == null) problems += "Active zip has no desc.txt; the boot animation will fall back to the default."
                    if (compressed > 0) problems += "$compressed file(s) in the active zip are compressed; the boot animation needs them stored."
                    if (soundId.isNotBlank() && audio.isEmpty()) problems += "A boot sound is set but the active zip has no audio.wav."
                    audio.forEach { e ->
                        val head = zip.getInputStream(e).use { it.readNBytes(dev.sweetlogostudio.app.core.codec.WavFormat.HEADER_BYTES) }
                        val wav = dev.sweetlogostudio.app.core.codec.WavFormat.parse(head)
                        if (wav == null) problems += "${e.name} is not a 16-bit PCM WAV the boot animation can play."
                        else zipReport.appendLine("${e.name}: ${wav.first} Hz, ${wav.second} ch, ${wav.third / 1024} KB")
                    }
                    val folder = desc?.let { BootZipComposer.firstPartFolder(it) }
                    if (folder != null && entries.none { it.name.startsWith("$folder/") && !it.name.endsWith(".wav") && !it.name.endsWith(".txt") }) {
                        problems += "The first part ($folder) has no frames."
                    }
                }
            } catch (e: Exception) {
                problems += "Active zip can't be read: ${e.message}"
            } finally {
                local.delete()
            }
        }

        return buildString {
            appendLine("Sweet Logo Studio diagnostics — ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())}")
            appendLine("App ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}); root: $cachedRootProvider; logo node: ${cachedNode.ifBlank { "none" }}")
            appendLine("Log file: ${StudioLog.ROOT_LOG_PATH} (copy: ${StudioLog.SD_LOG_PATH})")
            appendLine()
            if (problems.isEmpty()) appendLine("No problems found.") else problems.forEach { appendLine("!! $it") }
            notes.forEach { appendLine("-- $it") }
            if (exit.isNotBlank()) appendLine("-- bootanim exit flag: $exit")
            appendLine()
            listOf("DEVICE", "BOOT", "STATE", "ACTIVE").forEach { name ->
                appendLine("[$name]"); appendLine(sec[name].orEmpty().trim()); appendLine()
            }
            appendLine("[ACTIVE ZIP]"); appendLine(zipReport.toString().trim().ifBlank { "none" }); appendLine()
            listOf("SCRIPT", "TARGETS", "BOOTS", "PSTORE", "ANIMLOG", "DENIALS", "BOOTLOG").forEach { name ->
                appendLine("[$name]"); appendLine(sec[name].orEmpty().trim().ifBlank { "none" }); appendLine()
            }
        }
    }

    /**
     * Packs everything needed to troubleshoot into one zip on the SD card: the log, the saved boot
     * records, a fresh diagnostics report, logcat, dmesg and getprop. Returns its path.
     */
    suspend fun exportDebugBundle(): String = withContext(Dispatchers.IO) {
        val report = runDiagnostics()
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "sls_debug_$ts.zip"
        val dir = File(stageDir, "debug_$ts").apply { mkdirs() }
        val zipFile = newStageFile("debug", ".zip")
        try {
            File(dir, "diagnostics.txt").writeText(report)
            if (!cachedDemoMode) {
                val q = shQuote(dir.absolutePath)
                RootShell.cmd(
                    "cp -f $DATA_DIR/logs/studio.log $DATA_DIR/logs/studio.log.1 $q/ 2>/dev/null",
                    "cp -rf ${StudioLog.BOOT_DIAG_DIR} $q/boots 2>/dev/null",
                    "cp -f $DATA_DIR/state.prop $q/state.prop 2>/dev/null",
                    "cp -f $DATA_DIR/active/info.prop $q/active_info.prop 2>/dev/null",
                    "cp -f ${BootScript.PATH} $q/boot_script.sh 2>/dev/null",
                    "logcat -d -v threadtime -t 6000 > $q/logcat_now.txt 2>/dev/null",
                    "dmesg > $q/dmesg_now.txt 2>/dev/null",
                    "getprop > $q/getprop.txt 2>/dev/null",
                    "cat /proc/mounts > $q/mounts.txt 2>/dev/null",
                    "chmod -R a+rwX $q",
                ).exec()
            } else {
                File(demoRootDir, "logs/studio.log").takeIf { it.exists() }?.copyTo(File(dir, "studio.log"), overwrite = true)
            }
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                dir.walkTopDown().filter { it.isFile }.forEach { f ->
                    zos.putNextEntry(ZipEntry("sls_debug_$ts/" + f.relativeTo(dir).path))
                    FileInputStream(f).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            val path = if (!cachedDemoMode) {
                val target = "$SD_DIR/debug/$name"
                val res = RootShell.cmd("mkdir -p $SD_DIR/debug", "cp -f ${shQuote(zipFile.absolutePath)} ${shQuote(target)}").exec()
                check(res.isSuccess) { "Could not write $target" }
                target
            } else {
                writeExportFile(zipFile, name, null)
            }
            StudioLog.i("debug", "debug bundle exported: $path (${zipFile.length() / 1024} KB)")
            path
        } finally {
            if (!cachedDemoMode) RootShell.cmd("rm -rf ${shQuote(dir.absolutePath)}").exec() else dir.deleteRecursively()
            zipFile.delete()
        }
    }

    /** Starts a fresh log; the old one is kept as studio.log.1. */
    suspend fun clearStudioLog() = withContext(Dispatchers.IO) {
        StudioLog.flushNow()
        if (!cachedDemoMode) {
            Shell.cmd("mv -f ${StudioLog.ROOT_LOG_PATH} ${StudioLog.ROOT_LOG_PATH}.1 2>/dev/null").exec()
        } else {
            File(demoRootDir, "logs/studio.log").delete()
        }
        StudioLog.clearTail()
        StudioLog.i("debug", "log cleared by user (previous log kept as studio.log.1)")
    }

    // ------------------------------------------------------------------ private helpers

    private fun seedAssetsIntoLocalDir(root: File) {
        val packs = loadSeedPacks()
        val slotsDir = File(root, "slots").apply { mkdirs() }
        val previewsDir = File(root, "previews").apply { mkdirs() }
        val entriesDir = File(root, "entries").apply { mkdirs() }

        for (pack in packs) {
            for (hash in pack.slots.distinct()) {
                val dst = File(slotsDir, "$hash.bmp.gz")
                if (!dst.exists()) {
                    runCatching {
                        appContext.assets.open("seed/slots/$hash.bmp.gz").use { input ->
                            FileOutputStream(dst).use { output -> input.copyTo(output) }
                        }
                    }
                }
            }
            val prev = File(previewsDir, "${pack.id}.png")
            if (!prev.exists()) {
                runCatching {
                    appContext.assets.open("seed/previews/${pack.id}.png").use { input ->
                        FileOutputStream(prev).use { output -> input.copyTo(output) }
                    }
                }
            }
            val propFile = File(entriesDir, "${pack.id}.prop")
            if (!propFile.exists()) {
                propFile.writeText(
                    buildEntryProp(
                        id = pack.id,
                        name = pack.name,
                        source = "pack",
                        slots = pack.slots,
                        locked = true,
                        hidden = false,
                        sourceFile = pack.source_file,
                        frameTime = "",
                        imageSha = pack.image_sha256,
                        created = System.currentTimeMillis() / 1000L,
                        applied = ""
                    )
                )
            }
        }
    }

    private fun loadSeedPacks(): List<SeedPackJson> {
        return runCatching {
            val raw = appContext.assets.open("seed/packs.json").bufferedReader().readText()
            json.decodeFromString<List<SeedPackJson>>(raw)
        }.getOrDefault(emptyList())
    }

    private fun loadHeaderBlock(): ByteArray {
        return runCatching {
            appContext.assets.open("header_block.bin").use { it.readBytes() }
        }.getOrNull()?.takeIf { it.size == LogoFormat.BLOCK } ?: LogoFormat.defaultHeaderBlock()
    }

    private fun loadRecoveryUpdateBinary(): ByteArray {
        val candidates = listOf("recovery_template/update-binary", "update-binary")
        for (asset in candidates) {
            val bytes = runCatching { appContext.assets.open(asset).use { it.readBytes() } }.getOrNull()
            if (bytes != null) return bytes
        }
        error("Recovery template update-binary missing from assets")
    }

    private fun buildRecoveryZip(logoImgFile: File, imageSha256: String, outZip: File) {
        val updateBinary = loadRecoveryUpdateBinary()
        val updaterScript = "# Not used: update-binary is a POSIX shell installer.\n"
            .toByteArray(StandardCharsets.UTF_8)
        val shaFileContent = "$imageSha256  logo.img\n"
            .toByteArray(StandardCharsets.UTF_8)

        outZip.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outZip), 65536)).use { zos ->
            zos.putNextEntry(ZipEntry("META-INF/com/google/android/update-binary"))
            zos.write(updateBinary)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("META-INF/com/google/android/updater-script"))
            zos.write(updaterScript)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("logo.img.sha256"))
            zos.write(shaFileContent)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("logo.img"))
            FileInputStream(logoImgFile).use { input ->
                val buf = ByteArray(65536)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    zos.write(buf, 0, n)
                }
            }
            zos.closeEntry()
            zos.finish()
        }

        // Self-check extracted logo.img SHA-256
        var extractedSha: String? = null
        ZipInputStream(FileInputStream(outZip)).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                if (e.name == "logo.img") {
                    extractedSha = LogoFormat.sha256Hex(zis)
                    break
                }
            }
        }
        require(extractedSha == imageSha256) { "Exported recovery zip self-check failed" }
    }

    private fun extractLogoFromZip(zipFile: File, destFile: File) {
        var found = false
        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) continue
                val baseName = entry.name.trimEnd('/').substringAfterLast('/')
                if (baseName == "logo.img" || baseName == "splash.img") {
                    FileOutputStream(destFile).use { out ->
                        val buf = ByteArray(65536)
                        var total = 0L
                        while (true) {
                            val n = zis.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_DUMP_BYTES + 4096L) {
                                error("Embedded logo image exceeds maximum size")
                            }
                            out.write(buf, 0, n)
                        }
                    }
                    found = true
                    break
                }
            }
        }
        require(found) { "This zip has no logo.img or splash.img" }
    }

    private fun zipContainsLogoMember(zipFile: File): Boolean {
        return runCatching {
            ZipInputStream(FileInputStream(zipFile)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val base = entry.name.trimEnd('/').substringAfterLast('/')
                        if (base == "logo.img" || base == "splash.img") return@runCatching true
                    }
                }
                false
            }
        }.getOrDefault(false)
    }

    private fun writeExportFile(stageFile: File, fileName: String, shaSidecar: String?): String {
        if (!cachedDemoMode) {
            val targetPath = "$SD_DIR/export/$fileName"
            RootShell.cmd("mkdir -p $SD_DIR/export 2>/dev/null || true").exec()
            val copyRes = RootShell.cmd("cp -f ${shQuote(stageFile.absolutePath)} ${shQuote(targetPath)}").exec()
            if (copyRes.isSuccess) {
                if (shaSidecar != null) {
                    writeTextToRoot(shaSidecar, "$targetPath.sha256")
                }
                return targetPath
            }
        }

        // Try app-accessible /sdcard/SweetLogoStudio/export or fallback to app external files dir
        val sdExportDir = runCatching {
            @Suppress("DEPRECATION")
            File(Environment.getExternalStorageDirectory(), "SweetLogoStudio/export").apply { mkdirs() }
        }.getOrNull()

        if (sdExportDir != null && sdExportDir.exists() && sdExportDir.canWrite()) {
            val target = File(sdExportDir, fileName)
            stageFile.copyTo(target, overwrite = true)
            if (shaSidecar != null) {
                File(sdExportDir, "$fileName.sha256").writeText(shaSidecar)
            }
            return target.absolutePath
        }

        val fallbackDir = (appContext.getExternalFilesDir("export") ?: File(demoRootDir, "export"))
            .apply { mkdirs() }
        val fallbackTarget = File(fallbackDir, fileName)
        stageFile.copyTo(fallbackTarget, overwrite = true)
        if (shaSidecar != null) {
            File(fallbackDir, "$fileName.sha256").writeText(shaSidecar)
        }
        return fallbackTarget.absolutePath
    }

    private fun resolveEntrySlots(entry: LogoEntry, slot13: Slot13Default): List<String> {
        if (slot13 == Slot13Default.Original) {
            val orig = findEntrySlots("original")
            if (orig.size == 4) {
                return listOf(entry.slots[0], orig[1], entry.slots[2], orig[3])
            }
        }
        return entry.slots
    }

    private fun findEntrySlots(entryId: String): List<String> {
        val text = if (!cachedDemoMode) {
            val res = RootShell.cmd("cat $DATA_DIR/entries/$entryId.prop 2>/dev/null").exec()
            if (!res.isSuccess) return emptyList()
            res.out.joinToString("\n")
        } else {
            val f = File(demoRootDir, "entries/$entryId.prop")
            if (!f.exists()) return emptyList()
            f.readText()
        }
        return parseProp(text)["slots"]?.trim()?.split(Regex("\\s+"))?.filter { it.isNotBlank() }.orEmpty()
    }

    private fun findEntryIdBySlots(slots: List<String>): String? {
        val target = slots.joinToString(" ")
        return if (!cachedDemoMode) {
            val res = RootShell.cmd(
                "grep -Flx ${shQuote("slots=$target")} $DATA_DIR/entries/*.prop 2>/dev/null | head -n 1"
            ).exec()
            res.out.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }?.let { File(it).nameWithoutExtension }
        } else {
            File(demoRootDir, "entries").listFiles { f -> f.extension == "prop" }
                ?.firstOrNull { readPropFile(it)["slots"]?.trim() == target }
                ?.nameWithoutExtension
        }
    }

    private fun readSlotGzBytes(hash: String): ByteArray? {
        if (!validHashRegex.matches(hash)) return null
        if (!cachedDemoMode) {
            val stage = newStageFile("slot_$hash", ".bmp.gz")
            try {
                val res = RootShell.cmd(
                    "if [ -f $DATA_DIR/slots/$hash.bmp.gz ]; then cat $DATA_DIR/slots/$hash.bmp.gz > ${shQuote(stage.absolutePath)}; fi"
                ).exec()
                if (res.isSuccess && stage.length() > 0L) {
                    return stage.readBytes()
                }
            } finally {
                stage.delete()
            }
        } else {
            val f = File(demoRootDir, "slots/$hash.bmp.gz")
            if (f.exists()) return f.readBytes()
        }
        return runCatching {
            appContext.assets.open("seed/slots/$hash.bmp.gz").use { it.readBytes() }
        }.getOrNull()
    }

    private fun storeSlotGzBytes(hash: String, gzBytes: ByteArray) {
        if (!cachedDemoMode) {
            val exists = RootShell.cmd("[ -f $DATA_DIR/slots/$hash.bmp.gz ]").exec().isSuccess
            if (!exists) {
                val stage = newStageFile("put_slot_$hash", ".bmp.gz")
                try {
                    stage.writeBytes(gzBytes)
                    copyLocalToRoot(stage, "$DATA_DIR/slots/$hash.bmp.gz")
                } finally {
                    stage.delete()
                }
            }
        } else {
            val dst = File(demoRootDir, "slots/$hash.bmp.gz")
            if (!dst.exists()) {
                dst.parentFile?.mkdirs()
                dst.writeBytes(gzBytes)
            }
        }
    }

    private fun saveEntryProp(id: String, propContent: String) {
        if (!cachedDemoMode) {
            writeTextToRoot(propContent, "$DATA_DIR/entries/$id.prop")
        } else {
            val dst = File(demoRootDir, "entries/$id.prop")
            dst.parentFile?.mkdirs()
            dst.writeText(propContent)
        }
    }

    private fun updateEntryProp(id: String, key: String, value: String) {
        val cleanVal = value.replace("\n", "")
        if (!cachedDemoMode) {
            val path = "$DATA_DIR/entries/$id.prop"
            val raw = RootShell.cmd("cat ${shQuote(path)}").exec().out.joinToString("\n")
            require(raw.isNotBlank()) { "Entry $id not found" }
            val props = parseProp(raw).toMutableMap()
            props[key] = cleanVal
            writeTextToRoot(serializeProp(props), path)
        } else {
            val f = File(demoRootDir, "entries/$id.prop")
            require(f.exists()) { "Entry $id not found" }
            val props = readPropFile(f).toMutableMap()
            props[key] = cleanVal
            writePropFile(f, props)
        }
    }

    private fun savePreviewBytes(id: String, jpegBytes: ByteArray) {
        if (!cachedDemoMode) {
            val stage = newStageFile("put_prev_$id", ".jpg")
            try {
                stage.writeBytes(jpegBytes)
                copyLocalToRoot(stage, "$DATA_DIR/previews/$id.jpg")
                RootShell.cmd("rm -f $DATA_DIR/previews/$id.png").exec()
            } finally {
                stage.delete()
            }
        } else {
            val prevDir = File(demoRootDir, "previews").apply { mkdirs() }
            File(prevDir, "$id.jpg").writeBytes(jpegBytes)
            File(prevDir, "$id.png").delete()
        }
    }

    private fun verifyRootBackupIntact(): Boolean {
        val res = RootShell.cmd(
            """
            ORIG=$DATA_DIR/backup/logo_original.img
            [ -f "${'$'}ORIG" ] && [ -f "${'$'}ORIG.sha256" ] || exit 1
            W=$(cut -c1-64 "${'$'}ORIG.sha256")
            H=$(sha256sum "${'$'}ORIG" | cut -c1-64)
            [ -n "${'$'}W" ] && [ "${'$'}W" = "${'$'}H" ]
            """.trimIndent()
        ).exec()
        return res.isSuccess
    }

    private fun getBackupShaFromRoot(): String {
        return RootShell.cmd("cut -c1-64 $DATA_DIR/backup/logo_original.img.sha256 2>/dev/null")
            .exec().out.firstOrNull()?.trim().orEmpty()
    }

    private fun readNodeSha(node: String): String {
        val qNode = shQuote(node)
        val res = RootShell.cmd(
            """
            _got=$(dd if=$qNode bs=${LogoFormat.BLOCK} count=1 iflag=direct 2>/dev/null | wc -c)
            if [ "${'$'}_got" -eq ${LogoFormat.BLOCK} ]; then
              dd if=$qNode bs=${LogoFormat.BLOCK} count=${LogoFormat.IMAGE_BLOCKS} iflag=direct 2>/dev/null | sha256sum | cut -c1-64
            else
              blockdev --flushbufs $qNode 2>/dev/null || true
              echo 1 > /proc/sys/vm/drop_caches 2>/dev/null || true
              dd if=$qNode bs=${LogoFormat.BLOCK} count=${LogoFormat.IMAGE_BLOCKS} 2>/dev/null | sha256sum | cut -c1-64
            fi
            """.trimIndent()
        ).exec()
        return res.out.firstOrNull()?.trim().orEmpty()
    }

    private fun readNodeSize(node: String): Long {
        return RootShell.cmd("blockdev --getsize64 ${shQuote(node)} 2>/dev/null || echo 0")
            .exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
    }

    private fun getRootState(key: String): String {
        val text = RootShell.cmd("cat $DATA_DIR/state.prop 2>/dev/null").exec().out.joinToString("\n")
        return parseProp(text)[key].orEmpty()
    }

    private fun setRootState(key: String, value: String) {
        val text = RootShell.cmd("cat $DATA_DIR/state.prop 2>/dev/null").exec().out.joinToString("\n")
        val map = parseProp(text).toMutableMap()
        map[key] = value.replace("\n", "")
        writeRootStateMap(map)
    }

    private fun writeRootStateMap(map: Map<String, String>) {
        writeTextToRoot(serializeProp(map), "$DATA_DIR/state.prop")
    }

    private fun recordRootEntryApplied(id: String, sha256: String, slot13: Slot13Default) {
        val path = "$DATA_DIR/entries/$id.prop"
        val raw = RootShell.cmd("cat ${shQuote(path)}").exec().out.joinToString("\n")
        if (raw.isBlank()) return
        val props = parseProp(raw).toMutableMap()
        val now = (System.currentTimeMillis() / 1000L).toString()
        val prevApplied = props["applied"].orEmpty().trim()
        props["applied"] = if (prevApplied.isEmpty()) now else "$prevApplied $now"
        if (slot13 == Slot13Default.Entry && props["image_sha"].isNullOrBlank()) {
            props["image_sha"] = sha256
        }
        writeTextToRoot(serializeProp(props), path)
    }

    private fun incrementDemoEntryApplied(id: String) {
        val f = File(demoRootDir, "entries/$id.prop")
        if (!f.exists()) return
        val props = readPropFile(f).toMutableMap()
        val now = (System.currentTimeMillis() / 1000L).toString()
        val prev = props["applied"].orEmpty().trim()
        props["applied"] = if (prev.isEmpty()) now else "$prev $now"
        writePropFile(f, props)
    }

    private fun pruneRootBuilds() {
        RootShell.cmd(
            "ls -t $DATA_DIR/builds/*.img 2>/dev/null | tail -n +${MAX_BUILDS + 1} | while read -r f; do rm -f \"${'$'}f\"; done"
        ).exec()
    }

    private fun gcRootSlots() {
        RootShell.cmd(
            """
            REFS=$(cat $DATA_DIR/entries/*.prop 2>/dev/null | sed -n 's/^slots=//p' | tr ' ' '\n' | sort -u)
            for s in $DATA_DIR/slots/*.bmp.gz; do
              [ -f "${'$'}s" ] || continue
              h=$(basename "${'$'}s" .bmp.gz)
              echo "${'$'}REFS" | grep -qx "${'$'}h" || rm -f "${'$'}s"
            done
            """.trimIndent()
        ).exec()
    }

    private fun gcDemoSlots() {
        val referenced = File(demoRootDir, "entries").listFiles { f -> f.extension == "prop" }
            ?.flatMap { readPropFile(it)["slots"]?.split(Regex("\\s+")).orEmpty() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            .orEmpty()
        File(demoRootDir, "slots").listFiles { f -> f.name.endsWith(".bmp.gz") }?.forEach { file ->
            val hash = file.name.removeSuffix(".bmp.gz")
            if (hash !in referenced) file.delete()
        }
    }

    private fun appendLog(message: String) {
        StudioLog.i(if (cachedDemoMode) "demo" else "app", message)
    }

    private fun appendRootLog(message: String) = StudioLog.i("app", message)

    private fun appendDemoLog(message: String) = StudioLog.i("demo", message)

    /** Points the log at the file on the phone (root) or the demo folder, then writes what is queued. */
    private fun installLogSink() {
        val demo = cachedDemoMode || !cachedRootAvailable
        StudioLog.sink = if (!demo) { batch -> writeLogBatchAsRoot(batch) } else { batch ->
            val f = File(demoRootDir, "logs/studio.log").apply { parentFile?.mkdirs() }
            if (f.length() > StudioLog.MAX_BYTES) f.renameTo(File(f.parentFile, "studio.log.1"))
            f.appendText(batch.joinToString("\n", postfix = "\n"))
        }
    }

    /** Appends lines to the root log, rolls it over at 1 MB and refreshes the copy on the SD card. */
    private fun writeLogBatchAsRoot(batch: List<String>) {
        val stage = File(stageDir, "log_${System.nanoTime()}.txt")
        try {
            stage.writeText(batch.joinToString("\n", postfix = "\n"))
            val l = StudioLog.ROOT_LOG_PATH
            // Plain Shell, not RootShell: logging the log writes would loop.
            Shell.cmd(
                "mkdir -p $DATA_DIR/logs",
                "[ \"$(stat -c %s $l 2>/dev/null || echo 0)\" -gt ${StudioLog.MAX_BYTES} ] && mv -f $l $l.1",
                "cat ${shQuote(stage.absolutePath)} >> $l",
                "mkdir -p $SD_DIR/logs 2>/dev/null && cp -f $l $SD_DIR/logs/studio.log 2>/dev/null",
            ).exec()
        } finally {
            stage.delete()
        }
    }

    private fun writeTextToRoot(content: String, rootPath: String) {
        val stage = newStageFile("txt", ".tmp")
        try {
            stage.writeText(content)
            copyLocalToRoot(stage, rootPath)
        } finally {
            stage.delete()
        }
    }

    private fun copyAssetToRoot(assetPath: String, rootDst: String) {
        val stage = newStageFile("asset", ".tmp")
        try {
            appContext.assets.open(assetPath).use { input ->
                FileOutputStream(stage).use { output -> input.copyTo(output) }
            }
            copyLocalToRoot(stage, rootDst)
        } finally {
            stage.delete()
        }
    }

    suspend fun stageImportFile(path: String): File? = withContext(Dispatchers.IO) {
        val safeName = safeFileName(File(path).name)
        val tmp = newStageFile("studio_imp_$safeName", ".bin")
        runCatching {
            if (!cachedDemoMode && path.startsWith("/")) {
                copyRootToLocal(path, tmp)
            } else {
                File(path).copyTo(tmp, overwrite = true)
            }
            tmp.takeIf { it.exists() && it.length() > 0L }
        }.onFailure {
            tmp.delete()
        }.getOrNull()
    }

    private fun copyLocalToRoot(localSrc: File, rootDst: String) {
        val qSrc = shQuote(localSrc.absolutePath)
        val qDst = shQuote(rootDst)
        val qTmp = shQuote("$rootDst.tmp.${System.nanoTime()}")
        val res = RootShell.cmd(
            "mkdir -p ${shQuote(File(rootDst).parent ?: "/")}",
            "cp -f $qSrc $qTmp && chmod 644 $qTmp && mv -f $qTmp $qDst"
        ).exec()
        if (!res.isSuccess) {
            error("Root write failed for $rootDst: ${res.err.joinToString(" ")}")
        }
    }

    private fun copyRootToLocal(rootSrc: String, localDst: File) {
        localDst.parentFile?.mkdirs()
        localDst.createNewFile()
        val res = RootShell.cmd(
            "cat ${shQuote(rootSrc)} > ${shQuote(localDst.absolutePath)}"
        ).exec()
        if (!res.isSuccess) {
            error("Root read failed for $rootSrc: ${res.err.joinToString(" ")}")
        }
    }

    private fun newStageFile(prefix: String, suffix: String): File {
        stageDir.mkdirs()
        return File(stageDir, "${prefix}_${System.nanoTime()}_${random.nextInt(10000)}$suffix")
    }

    private fun newEntryId(prefix: String): String {
        val ts = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).format(Date())
        val bytes = ByteArray(3).also { random.nextBytes(it) }
        val hex = LogoFormat.bytesToHex(bytes)
        return "${prefix}_${ts}_$hex"
    }

    private fun parseLogoEntry(props: Map<String, String>, partitionSha: String): LogoEntry? {
        val id = props["id"]?.takeIf { it.isNotBlank() } ?: return null
        val slots = props["slots"]?.trim()?.split(Regex("\\s+"))?.filter { it.isNotBlank() }.orEmpty()
        val appliedTokens = props["applied"]?.trim()?.split(Regex("\\s+"))?.filter { it.isNotBlank() }.orEmpty()
        val imageSha = props["image_sha"].orEmpty()
        return LogoEntry(
            id = id,
            name = props["name"].orEmpty().ifBlank { id },
            source = props["source"].orEmpty().ifBlank { "img" },
            sourceFile = props["source_file"].orEmpty(),
            frameTime = props["frame_time"].orEmpty(),
            created = props["created"]?.toLongOrNull() ?: 0L,
            appliedCount = appliedTokens.size,
            locked = props["locked"] == "1",
            hidden = props["hidden"] == "1",
            imageSha = imageSha,
            current = partitionSha.isNotBlank() && imageSha == partitionSha,
            slots = slots
        )
    }

    private fun parseBootAnimEntry(props: Map<String, String>, activeAnimId: String): BootAnimEntry? {
        val id = props["id"]?.takeIf { it.isNotBlank() } ?: return null
        return BootAnimEntry(
            id = id,
            name = props["name"].orEmpty().ifBlank { id },
            frames = props["frames"]?.toIntOrNull() ?: 0,
            fps = props["fps"]?.toIntOrNull() ?: 30,
            mode = props["mode"].orEmpty().ifBlank { "loop" },
            size = props["size"]?.toLongOrNull() ?: 0L,
            created = props["created"]?.toLongOrNull() ?: 0L,
            sourceFile = props["source_file"].orEmpty(),
            logoEntry = props["logo_entry"].orEmpty(),
            sha256 = props["sha256"].orEmpty(),
            active = activeAnimId.isNotBlank() && id == activeAnimId
        )
    }

    private fun sortEntries(entries: List<LogoEntry>): List<LogoEntry> {
        return entries.sortedWith(
            Comparator { a, b ->
                val oa = when (a.source) {
                    "original" -> 0
                    "pack" -> 1
                    else -> 2
                }
                val ob = when (b.source) {
                    "original" -> 0
                    "pack" -> 1
                    else -> 2
                }
                if (oa != ob) {
                    when {
                        oa == 2 -> -1
                        ob == 2 -> 1
                        else -> oa.compareTo(ob)
                    }
                } else if (oa == 1) {
                    a.name.compareTo(b.name, ignoreCase = true)
                } else {
                    b.created.compareTo(a.created)
                }
            }
        )
    }

    private fun buildEntryProp(
        id: String,
        name: String,
        source: String,
        slots: List<String>,
        locked: Boolean,
        hidden: Boolean,
        sourceFile: String,
        frameTime: String,
        imageSha: String,
        created: Long,
        applied: String
    ): String = buildString {
        appendLine("id=$id")
        appendLine("name=${sanitizeName(name)}")
        appendLine("source=$source")
        appendLine("slots=${slots.joinToString(" ")}")
        appendLine("locked=${if (locked) "1" else "0"}")
        appendLine("hidden=${if (hidden) "1" else "0"}")
        appendLine("source_file=${sourceFile.replace("\n", "").replace("=", "").take(120)}")
        appendLine("frame_time=$frameTime")
        appendLine("image_sha=$imageSha")
        appendLine("created=$created")
        appendLine("applied=$applied")
    }

    private fun parseSections(lines: List<String>): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        var currentKey: String? = null
        val sb = StringBuilder()
        for (line in lines) {
            val isHeader = line.startsWith("===") && line.endsWith("===") && line.length > 6 && currentKey != "LOG"
            if (isHeader) {
                if (currentKey != null) {
                    map[currentKey] = sb.toString().trimEnd('\n')
                    sb.setLength(0)
                }
                currentKey = line.substring(3, line.length - 3)
            } else if (currentKey != null) {
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(line)
            }
        }
        if (currentKey != null) {
            map[currentKey] = sb.toString().trimEnd('\n')
        }
        return map
    }

    private fun parseProp(text: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        for (line in text.lineSequence()) {
            val idx = line.indexOf('=')
            if (idx > 0) {
                map[line.substring(0, idx).trim()] = line.substring(idx + 1)
            }
        }
        return map
    }

    private fun serializeProp(props: Map<String, String>): String = buildString {
        for ((k, v) in props) {
            append(k).append('=').append(v.replace("\n", "")).append('\n')
        }
    }

    private fun readPropFile(file: File): Map<String, String> {
        if (!file.exists()) return emptyMap()
        return parseProp(file.readText())
    }

    private fun writePropFile(file: File, props: Map<String, String>) {
        file.parentFile?.mkdirs()
        file.writeText(serializeProp(props))
    }

    private fun detectImportFileType(name: String, zipHasLogo: () -> Boolean): String {
        val lower = name.lowercase(Locale.US)
        return when {
            lower.endsWith(".zip") -> if (zipHasLogo()) "zip" else "zip_nologo"
            lower.endsWith(".img") || lower.endsWith(".bin") -> "img"
            lower.endsWith(".png") -> "png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "jpg"
            lower.endsWith(".webp") -> "webp"
            lower.endsWith(".gif") -> "gif"
            lower.endsWith(".mp4") || lower.endsWith(".m4v") ||
                lower.endsWith(".webm") || lower.endsWith(".mkv") ||
                lower.endsWith(".mov") -> "video"
            else -> "other"
        }
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun sanitizeName(raw: String): String {
        val cleaned = raw
            .filter { ch ->
                ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' ||
                    ch in " ._()+&#,:!-"
            }
            .take(40)
            .trim()
        return cleaned.ifEmpty { "Untitled" }
    }

    private fun safeFileName(raw: String): String {
        return raw.map { ch ->
            if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch in "._-") ch else '_'
        }.joinToString("").take(40).ifEmpty { "logo" }
    }

    private fun shQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"
}
