package dev.sweetlogostudio.app.ui.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.BuildConfig
import dev.sweetlogostudio.app.data.model.AppSettings
import dev.sweetlogostudio.app.data.model.ThemeMode
import dev.sweetlogostudio.app.data.update.ReleaseCatalogItem
import dev.sweetlogostudio.app.data.update.SemverHelper
import dev.sweetlogostudio.app.data.update.UpdateState
import dev.sweetlogostudio.app.ui.component.kit.AppRowMetrics
import dev.sweetlogostudio.app.ui.component.kit.AppSwitch
import dev.sweetlogostudio.app.ui.component.kit.IosProgress
import dev.sweetlogostudio.app.ui.component.kit.LargeTitleScaffold
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.Text
import java.io.File

private val ThemeOptions = listOf(
    ThemeMode.Light to "Light",
    ThemeMode.Dark to "Dark",
    ThemeMode.System to "System",
)

/** Settings root tab: One UI big header over iOS inset-grouped lists. */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    updateState: UpdateState = UpdateState.Idle,
    onThemeMode: (ThemeMode) -> Unit,
    onBlurEffects: (Boolean) -> Unit,
    onOpenBackupRestore: () -> Unit,
    onOpenCredits: () -> Unit,
    onOpenDebug: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onStartDownload: (ReleaseCatalogItem) -> Unit = {},
    onInstallUpdate: (File) -> Unit = {},
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 120.dp,
) {
    var showUpdateSheet by rememberSaveable { mutableStateOf(false) }

    LargeTitleScaffold(title = "Settings", onBack = null, modifier = modifier, bottomPadding = bottomPadding) {
        GroupHeader("Appearance")
        GroupCard {
            SettingsRow(icon = Icons.Rounded.Brightness6, title = "Theme")
            Box(
                Modifier
                    .padding(PaddingValues(start = AppDimens.CardPadding, end = AppDimens.CardPadding, bottom = 12.dp))
                    .fillMaxWidth(),
            ) {
                SegmentedControl(
                    options = ThemeOptions,
                    selected = settings.themeMode,
                    onSelect = onThemeMode,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            RowSeparator()
            SettingsRow(
                icon = Icons.Rounded.BlurOn,
                title = "Blur effects",
                trailing = { AppSwitch(checked = settings.blurEffects, onCheckedChange = onBlurEffects) },
            )
        }

        GroupHeader("Device")
        GroupCard {
            SettingsRow(
                icon = Icons.Rounded.Restore,
                title = "Backup & Restore",
                onClick = onOpenBackupRestore,
                trailing = { ChevronTrailing() },
            )
            RowSeparator()
            SettingsRow(
                icon = Icons.Rounded.BugReport,
                title = "Debug & Logs",
                subtitle = "Timestamped log, diagnostics, debug bundle",
                onClick = onOpenDebug,
                trailing = { ChevronTrailing() },
            )
        }

        GroupHeader("About")
        GroupCard {
            SettingsRow(
                icon = Icons.Rounded.Favorite,
                title = "Credits",
                onClick = onOpenCredits,
                trailing = { ChevronTrailing() },
            )
            RowSeparator()
            SettingsRow(
                icon = Icons.Rounded.Tag,
                title = "Version",
                trailing = { ValueTrailing(BuildConfig.VERSION_NAME) },
            )
            RowSeparator()

            // Update entry with reactive status, action buttons, and background progress
            val updateSubtitle = when (updateState) {
                is UpdateState.Checking -> "Checking for updates..."
                is UpdateState.Available -> "v${updateState.item.tagName} available (${SemverHelper.formatBytes(updateState.item.apkSize)})"
                is UpdateState.Downloading -> "Downloading... ${(updateState.progress * 100).toInt()}%"
                is UpdateState.ReadyToInstall -> "v${updateState.item.tagName} downloaded • Tap to install"
                is UpdateState.UpToDate -> "Latest version installed"
                is UpdateState.Error -> updateState.message
                is UpdateState.Idle -> "Tap to check for updates"
            }

            SettingsRow(
                icon = Icons.Rounded.SystemUpdate,
                title = "Check for Updates",
                subtitle = updateSubtitle,
                onClick = {
                    when (updateState) {
                        is UpdateState.ReadyToInstall -> onInstallUpdate(updateState.file)
                        is UpdateState.Available -> showUpdateSheet = true
                        is UpdateState.Downloading -> showUpdateSheet = true
                        is UpdateState.Error -> {
                            if (updateState.item != null) showUpdateSheet = true else onCheckForUpdates()
                        }
                        else -> onCheckForUpdates()
                    }
                },
                trailing = {
                    when (updateState) {
                        is UpdateState.Checking -> {
                            Text(
                                "Checking",
                                fontSize = 14.sp,
                                color = LocalAppPalette.current.textSecondary,
                            )
                        }
                        is UpdateState.Available -> {
                            ActionPillTrailing("Update") { showUpdateSheet = true }
                        }
                        is UpdateState.Downloading -> {
                            Text(
                                "${(updateState.progress * 100).toInt()}%",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = LocalAppPalette.current.textSecondary,
                            )
                        }
                        is UpdateState.ReadyToInstall -> {
                            ActionPillTrailing("Install") { onInstallUpdate(updateState.file) }
                        }
                        else -> {
                            ChevronTrailing()
                        }
                    }
                },
            )

            // When downloading, display the native progress bar at this section of the version/update entry
            if (updateState is UpdateState.Downloading) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = AppRowMetrics.SeparatorInsetWithLeading,
                            end = AppDimens.CardPadding,
                            bottom = 12.dp,
                            top = 2.dp,
                        ),
                ) {
                    IosProgress(
                        progress = updateState.progress,
                        label = "${SemverHelper.formatBytes(updateState.downloadedBytes)} / ${SemverHelper.formatBytes(updateState.totalBytes)} (${(updateState.progress * 100).toInt()}%)",
                    )
                }
            }
        }
    }

    UpdateSheet(
        visible = showUpdateSheet,
        updateState = updateState,
        onDismiss = { showUpdateSheet = false },
        onStartDownload = onStartDownload,
        onInstall = onInstallUpdate,
    )
}

