package dev.sweetlogostudio.app.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.core.log.StudioLog
import dev.sweetlogostudio.app.ui.component.kit.AppSwitch
import dev.sweetlogostudio.app.ui.component.kit.FilterChips
import dev.sweetlogostudio.app.ui.component.kit.FilterOption
import dev.sweetlogostudio.app.ui.component.kit.LargeTitleScaffold
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.ubuntuMonoFontFamily
import top.yukonga.miuix.kmp.basic.Text

/** Which lines of the log the live view shows. */
internal enum class LogFilter(val label: String) {
    All("All"),
    Boot("Boot"),
    Root("Root"),
    App("App"),
    Problems("Problems");

    fun matches(line: String): Boolean {
        // "2026-12-01 21:30:05.123 +0500 I/root   message": level letter and tag follow the zone.
        val m = LogLineRegex.find(line) ?: return this == All
        val level = m.groupValues[1]
        val tag = m.groupValues[2]
        return when (this) {
            All -> true
            Boot -> tag == "boot"
            Root -> tag == "root"
            App -> tag != "boot" && tag != "root"
            Problems -> level == "W" || level == "E"
        }
    }
}

private val LogLineRegex = Regex("""^\S+ \S+ \S+ ([DIWE])/(\S+)""")

/**
 * The in-app debugger: where the log file lives, a check of everything the boot animation and
 * sound depend on, a one-tap debug bundle, and the log itself, live.
 */
@Composable
fun DebugScreen(
    logLines: List<String>,
    diagnostics: String,
    busy: String?,
    verbose: Boolean,
    onBack: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onExportBundle: () -> Unit,
    onClearLog: () -> Unit,
    onVerbose: (Boolean) -> Unit,
    onCopied: (String) -> Unit,
) {
    val palette = LocalAppPalette.current
    val context = LocalContext.current
    val mono = remember { runCatching { ubuntuMonoFontFamily(context.assets) }.getOrDefault(FontFamily.Monospace) }
    var filter by rememberSaveable { mutableStateOf(LogFilter.All) }

    fun copy(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        onCopied(label)
    }

    LargeTitleScaffold(title = "Debug & Logs", onBack = onBack) {
        GroupHeader("Log file")
        GroupCard {
            SettingsRow(
                icon = Icons.Rounded.Description,
                title = StudioLog.ROOT_LOG_PATH,
                subtitle = "Root copy, written by the app and the boot script. Tap to copy the path.",
                onClick = { copy("Log path", StudioLog.ROOT_LOG_PATH) },
                trailing = { CopyIcon() },
            )
            RowSeparator()
            SettingsRow(
                icon = Icons.Rounded.Description,
                title = StudioLog.SD_LOG_PATH,
                subtitle = "Same log on internal storage, readable without root. Tap to copy the path.",
                onClick = { copy("Log path", StudioLog.SD_LOG_PATH) },
                trailing = { CopyIcon() },
            )
        }
        GroupFooter("Each line: date, time with milliseconds and time zone, level (D/I/W/E), source (app, root, boot, sound, power, debug, crash), message. Boot records are saved in ${StudioLog.BOOT_DIAG_DIR}.")

        GroupHeader("Debugger")
        GroupCard {
            SettingsRow(
                icon = Icons.Rounded.BugReport,
                title = "Run diagnostics",
                subtitle = busy ?: "Checks the boot script, the zip, the mounts, the boot reason and the last boot",
                onClick = onRunDiagnostics,
                trailing = { ChevronTrailing() },
            )
            RowSeparator()
            SettingsRow(
                icon = Icons.Rounded.Unarchive,
                title = "Export debug bundle",
                subtitle = "Log, boot records, logcat, dmesg and props in one zip under /sdcard/SweetLogoStudio/debug",
                onClick = onExportBundle,
                trailing = { ChevronTrailing() },
            )
            RowSeparator()
            SettingsRow(
                icon = Icons.Rounded.Terminal,
                title = "Log every root command",
                subtitle = "Each su command with its exit code, time taken and errors",
                trailing = { AppSwitch(checked = verbose, onCheckedChange = onVerbose) },
            )
            RowSeparator()
            SettingsRow(
                icon = Icons.Rounded.DeleteSweep,
                title = "Start a new log",
                subtitle = "The current one is kept as studio.log.1",
                destructive = true,
                onClick = onClearLog,
            )
        }

        if (diagnostics.isNotBlank()) {
            GroupHeader("Diagnostics report")
            MonoBlock(diagnostics, mono, onCopy = { copy("Diagnostics", diagnostics) })
        }

        GroupHeader("Live log (${logLines.size} lines)")
        FilterChips(
            options = LogFilter.entries.map { FilterOption(it, it.label) },
            selected = filter,
            onSelect = { filter = it },
            contentPadding = PaddingValues(horizontal = AppDimens.PageMargin),
        )
        val shown = remember(logLines, filter) { logLines.filter(filter::matches).takeLast(400) }
        MonoBlock(
            text = shown.asReversed().joinToString("\n").ifBlank { "Nothing logged yet." },
            mono = mono,
            onCopy = { copy("Log", shown.joinToString("\n")) },
            modifier = Modifier.padding(top = 8.dp),
        )
        GroupFooter("Newest first. Shows the last 400 matching lines; the file keeps up to 1 MB plus one older file.")
    }
}

@Composable
private fun CopyIcon() {
    top.yukonga.miuix.kmp.basic.Icon(
        Icons.Rounded.ContentCopy,
        contentDescription = "Copy",
        tint = LocalAppPalette.current.textSecondary,
    )
}

@Composable
private fun MonoBlock(text: String, mono: FontFamily, onCopy: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    Column(
        modifier
            .padding(horizontal = AppDimens.PageMargin)
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimens.CardRadius))
            .background(palette.card),
    ) {
        SettingsRow(icon = Icons.Rounded.ContentCopy, title = "Copy", onClick = onCopy)
        RowSeparator()
        SelectionContainer {
            Text(
                text = text,
                fontFamily = mono,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = palette.textPrimary,
                softWrap = false,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            )
        }
    }
}
