package dev.sweetlogostudio.app.core.log

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * The app's one timestamped event log.
 *
 * Every line goes to three places: Android's logcat (tag [LOGCAT_TAG]), an in-memory tail the Debug
 * screen shows live, and the log file on the phone ([ROOT_LOG_PATH], mirrored to [SD_LOG_PATH]),
 * which the boot script writes into too. Lines are batched and written by [sink], which the
 * root engine installs once it knows whether root is available; until then they wait in memory.
 *
 * Line format: `2026-12-01 21:30:05.123 +0500 I/root   message`
 */
object StudioLog {
    const val LOGCAT_TAG = "SweetLogoStudio"
    const val DATA_DIR = "/data/adb/sweet_logo_studio"
    const val ROOT_LOG_PATH = "$DATA_DIR/logs/studio.log"
    const val BOOT_DIAG_DIR = "$DATA_DIR/logs/boots"
    const val SD_LOG_PATH = "/sdcard/SweetLogoStudio/logs/studio.log"

    /** The file rolls over to `studio.log.1` at this size. */
    const val MAX_BYTES = 1_048_576L

    private const val TAIL_LINES = 1500
    private const val FLUSH_DELAY_MS = 800L

    enum class Level(val letter: Char) { Debug('D'), Info('I'), Warn('W'), Error('E') }

    /** When off, [Level.Debug] lines (every root command) stay out of the file and the tail. */
    @Volatile var verbose: Boolean = true

    /** Writes a batch of finished lines to the file. Called on a background thread. */
    @Volatile var sink: ((List<String>) -> Unit)? = null
        set(value) {
            field = value
            scheduleFlush()
        }

    private val lock = Any()
    private val pending = ArrayList<String>()
    private val tail = ArrayDeque<String>()
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    private val writer = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "studio-log").apply { isDaemon = true }
    }
    private var flushTask: ScheduledFuture<*>? = null

    private val stampFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US)
    }

    fun d(tag: String, message: String) = log(Level.Debug, tag, message)
    fun i(tag: String, message: String) = log(Level.Info, tag, message)
    fun w(tag: String, message: String, error: Throwable? = null) = log(Level.Warn, tag, message, error)
    fun e(tag: String, message: String, error: Throwable? = null) = log(Level.Error, tag, message, error)

    fun log(level: Level, tag: String, message: String, error: Throwable? = null) {
        val text = if (error == null) message else "$message | ${error.javaClass.simpleName}: ${error.message}"
        when (level) {
            Level.Debug -> Log.d(LOGCAT_TAG, "[$tag] $text")
            Level.Info -> Log.i(LOGCAT_TAG, "[$tag] $text")
            Level.Warn -> Log.w(LOGCAT_TAG, "[$tag] $text", error)
            Level.Error -> Log.e(LOGCAT_TAG, "[$tag] $text", error)
        }
        if (level == Level.Debug && !verbose) return
        val stamp = stampFormat.get()!!.format(Date())
        val lines = buildList {
            add(formatLine(stamp, level, tag, text))
            // Keep a short stack for errors so a crash can be traced from the file alone.
            error?.stackTrace?.take(12)?.forEach { add(formatLine(stamp, level, tag, "    at $it")) }
            error?.cause?.let { add(formatLine(stamp, level, tag, "    caused by ${it.javaClass.name}: ${it.message}")) }
        }
        synchronized(lock) {
            pending.addAll(lines)
            lines.forEach { tail.addLast(it) }
            while (tail.size > TAIL_LINES) tail.removeFirst()
            _lines.value = tail.toList()
        }
        scheduleFlush()
    }

    /** Writes everything queued now, on the calling thread. Used before a reboot or a crash. */
    fun flushNow() {
        val batch = takePending()
        if (batch.isEmpty()) return
        val s = sink
        if (s == null) {
            requeue(batch)
            return
        }
        runCatching { s(batch) }.onFailure {
            Log.w(LOGCAT_TAG, "log write failed", it)
            requeue(batch)
        }
    }

    /** Adds lines read back from the file (boot script entries) so the live view starts complete. */
    fun seedTail(fileLines: List<String>) {
        synchronized(lock) {
            val known = tail.toHashSet()
            val merged = (fileLines.filter { it !in known } + tail).takeLast(TAIL_LINES)
            tail.clear()
            tail.addAll(merged)
            _lines.value = tail.toList()
        }
    }

    fun clearTail() {
        synchronized(lock) {
            tail.clear()
            _lines.value = emptyList()
        }
    }

    private fun scheduleFlush() {
        synchronized(lock) {
            if (sink == null || pending.isEmpty()) return
            if (flushTask?.isDone == false) return
            flushTask = writer.schedule({ flushNow() }, FLUSH_DELAY_MS, TimeUnit.MILLISECONDS)
        }
    }

    private fun takePending(): List<String> = synchronized(lock) {
        val out = pending.toList()
        pending.clear()
        out
    }

    private fun requeue(batch: List<String>) = synchronized(lock) {
        pending.addAll(0, batch)
        // Never let an unwritable log grow without bound.
        while (pending.size > 5000) pending.removeAt(0)
    }
}

/** One log line; tags are padded so the columns line up in a text editor. */
internal fun formatLine(stamp: String, level: StudioLog.Level, tag: String, text: String): String =
    "$stamp ${level.letter}/${tag.padEnd(6)} ${text.replace('\n', ' ').replace('\r', ' ')}"

/** Shortens a shell script to its first line for the log, noting how much was left out. */
internal fun summarizeCommand(commands: List<String>, max: Int = 240): String {
    val joined = commands.joinToString(" ; ") { it.trim() }
    val lines = joined.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val first = lines.firstOrNull().orEmpty()
    val more = if (lines.size > 1) " (+${lines.size - 1} lines)" else ""
    val cut = if (first.length > max) first.take(max) + "…" else first
    return cut + more
}
