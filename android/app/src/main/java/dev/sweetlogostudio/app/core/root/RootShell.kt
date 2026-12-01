package dev.sweetlogostudio.app.core.root

import android.os.SystemClock
import com.topjohnwu.superuser.Shell
import dev.sweetlogostudio.app.core.log.StudioLog
import dev.sweetlogostudio.app.core.log.summarizeCommand

/**
 * Every root command the app runs goes through here, so each one is written to the log with its
 * exit code, how long it took and the first lines of anything it printed to stderr.
 */
internal object RootShell {
    fun cmd(vararg commands: String): LoggedJob = LoggedJob(commands.toList())
}

internal class LoggedJob(private val commands: List<String>) {
    fun exec(): Shell.Result {
        val out = ArrayList<String>()
        val err = ArrayList<String>()
        val start = SystemClock.elapsedRealtime()
        val result = Shell.cmd(*commands.toTypedArray()).to(out, err).exec()
        val ms = SystemClock.elapsedRealtime() - start
        val summary = summarizeCommand(commands)
        val errText = err.filter { it.isNotBlank() }.take(3).joinToString(" | ")
        val line = buildString {
            append("su exit=").append(result.code).append(' ').append(ms).append("ms $ ").append(summary)
            if (errText.isNotEmpty()) append("  !! ").append(errText.take(300))
        }
        // A failing test like `[ -f x ]` is normal; only a failure that printed an error is a warning.
        if (!result.isSuccess && errText.isNotEmpty()) StudioLog.w("root", line) else StudioLog.d("root", line)
        return result
    }
}
