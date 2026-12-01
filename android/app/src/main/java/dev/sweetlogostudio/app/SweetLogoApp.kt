package dev.sweetlogostudio.app

import android.app.Application
import com.topjohnwu.superuser.Shell
import dev.sweetlogostudio.app.core.log.StudioLog

class SweetLogoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Shell.enableVerboseLogging = false
        Shell.setDefaultBuilder(
            Shell.Builder.create()
                .setFlags(Shell.FLAG_MOUNT_MASTER)
                .setTimeout(10)
        )
        // A crash goes into the studio log before the app dies, so it can be read later.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                StudioLog.e("crash", "app crashed on thread ${thread.name}", error)
                StudioLog.flushNow()
            }
            previous?.uncaughtException(thread, error)
        }
    }
}
