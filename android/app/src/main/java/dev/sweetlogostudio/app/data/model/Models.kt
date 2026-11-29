package dev.sweetlogostudio.app.data.model

import dev.sweetlogostudio.app.core.anim.ANIM_MIN_SEC
import dev.sweetlogostudio.app.core.anim.animMaxSec
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Immutable

enum class MainTab(val label: String) {
    Home("Home"),
    Logo("Logo"),
    Animation("Animation"),
    Settings("Settings")
}

enum class FitMode(val label: String) {
    Contain("Contain"),
    Cover("Cover"),
    Original("Original")
}

enum class AnimEndMode(val value: String, val label: String) {
    Loop("loop", "Loop clip"),
    Hold("hold", "Hold last frame")
}

enum class Slot13Default(val value: String, val label: String) {
    Entry("entry", "From this logo"),
    Original("original", "Phone's original")
}

enum class StepStatus {
    Pending,
    Running,
    Done,
    Error
}

enum class PillKind {
    Info,
    Success,
    Error,
    Busy
}

@Immutable
data class AppSettings(
    val liquidGlass: Boolean = true,
    val nativeBlur: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.System,
    val fontChoice: FontChoice = FontChoice.Inter,
)

/** Selectable UI font family; defaults to [Inter]. */
enum class FontChoice(val label: String) {
    Inter("Inter"),
    JetBrainsSans("JetBrains Sans"),
    OpenSans("Open Sans"),
    HarmonyOsSans("HarmonyOS Sans"),
    GoogleSans("Google Sans"),
    Poppins("Poppins"),
    Roboto("Roboto"),
    RobotoCondensed("Roboto Condensed"),
    UbuntuSans("Ubuntu Sans"),
}

/** Maps a persisted enum name back to a [FontChoice]; unknown or missing values fall back to Inter. */
fun fontChoiceFromStored(name: String?): FontChoice =
    FontChoice.entries.firstOrNull { it.name == name } ?: FontChoice.Inter

/** User's light/dark choice; [System] follows the device setting. */
enum class ThemeMode { Light, Dark, System }

/** Maps a persisted enum name back to a [ThemeMode]; unknown or missing values fall back to System. */
fun themeModeFromStored(name: String?): ThemeMode =
    ThemeMode.entries.firstOrNull { it.name == name } ?: ThemeMode.System

@Immutable
data class LogoEntry(
    val id: String,
    val name: String,
    val source: String,
    val sourceFile: String = "",
    val frameTime: String = "",
    val created: Long = 0L,
    val appliedCount: Int = 0,
    val locked: Boolean = false,
    val hidden: Boolean = false,
    val imageSha: String = "",
    val current: Boolean = false,
    val slots: List<String> = emptyList()
) {
    val isMine: Boolean
        get() = source == "zip" || source == "img" || source == "image" || source == "video"

    val sourceLabel: String
        get() = when (source) {
            "original" -> "Original"
            "pack" -> "Built-in"
            "zip" -> "Splash zip"
            "img" -> "logo.img"
            "image" -> "Picture"
            "video" -> "Video frame"
            "detected" -> "Detected"
            else -> source
        }
}

@Immutable
data class BootAnimEntry(
    val id: String,
    val name: String,
    val frames: Int,
    val fps: Int,
    val mode: String,
    val size: Long,
    val created: Long,
    val sourceFile: String = "",
    val logoEntry: String = "",
    val sha256: String = "",
    val active: Boolean = false
) {
    val durationSec: Float
        get() = if (fps > 0) frames.toFloat() / fps else 0f
}

@Immutable
data class DeviceInfo(
    val deviceDetected: String = "sweet",
    val deviceSelected: String = "auto",
    val node: String = "/dev/block/sde47",
    val nodeSize: Long = 67108864L,
    val partitionSha: String = "",
    val currentEntry: String = "original",
    val backupOk: Boolean = false,
    val backupSha: String = "",
    val backupSdPath: String = "/sdcard/SweetLogoStudio/backup/logo_original.img",
    val slot13Default: Slot13Default = Slot13Default.Entry,
    val dryRun: Boolean = false,
    val purgeOnUninstall: Boolean = false,
    val rootAvailable: Boolean = false,
    val rootProvider: String = "Checking…",
    val demoMode: Boolean = false
) {
    val effectiveDevice: String
        get() = if (deviceSelected == "auto") deviceDetected else deviceSelected
}

@Immutable
data class FirmwarePart(
    val part: String,
    val version: String,
    val sha256: String
)

@Immutable
data class ImportFolderFile(
    val name: String,
    val path: String,
    val type: String,
    val size: Long
)

@Immutable
data class StepItem(
    val key: String,
    val label: String,
    val status: StepStatus = StepStatus.Pending,
    val note: String = ""
)

@Immutable
data class ApplyProgress(
    val running: Boolean = false,
    val progress: Float = 0f,
    val steps: List<StepItem> = emptyList(),
    val resultMessage: String? = null,
    val resultSha: String? = null,
    val isSuccess: Boolean = false,
    val rebootRecommended: Boolean = false
)

@Immutable
data class ConversionProgress(
    val running: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val previewBitmap: Bitmap? = null,
    val steps: List<StepItem> = emptyList(),
    val resultMessage: String? = null,
    val isSuccess: Boolean = false,
    val createdLogoId: String? = null,
    val rebootRecommended: Boolean = false
)

@Immutable
data class PillMessage(
    val id: Long,
    val text: String,
    val kind: PillKind = PillKind.Info
)

@Immutable
data class StudioEditorState(
    val sourceUri: Uri? = null,
    val sourceName: String = "",
    val isAnimated: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val frameTimeMs: Long = 0L,
    val animStartMs: Long = 0L,
    val fit: FitMode = FitMode.Contain,
    val scale: Float = 100f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val backgroundColor: Int = 0xFF000000.toInt(),
    val showGuides: Boolean = true,
    val showFooter: Boolean = false,
    val logoName: String = "My logo",
    val makeBootAnim: Boolean = true,
    val animDurationSec: Float = 6f,
    val animFps: Int = 30,
    val animEndMode: AnimEndMode = AnimEndMode.Loop,
    val setAsBootAnim: Boolean = true,
    val applyAsMiLogo: Boolean = true,
    val previewFrame: Bitmap? = null
) {
    val animMinSec: Float get() = ANIM_MIN_SEC
    val animMaxSec: Float get() = animMaxSec(durationMs, animStartMs)
}

@Immutable
data class MainUiState(
    val loading: Boolean = true,
    val deviceInfo: DeviceInfo = DeviceInfo(),
    val entries: List<LogoEntry> = emptyList(),
    val anims: List<BootAnimEntry> = emptyList(),
    val activeAnimId: String = "",
    val lastBootStatus: String = "",
    val animTarget: String = "/product/media/bootanimation.zip",
    val importFiles: List<ImportFolderFile> = emptyList(),
    val studioLog: String = "",
    val applyProgress: ApplyProgress? = null,
    val conversionProgress: ConversionProgress? = null,
    val busy: Boolean = false
)
