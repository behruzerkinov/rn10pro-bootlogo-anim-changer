package dev.sweetlogostudio.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.DeviceInfo
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.component.kit.BackdropHost
import dev.sweetlogostudio.app.ui.component.kit.LargeTitleScaffold
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette

/** The four recovery actions; each opens a confirm sheet before touching the device. */
private enum class RecoveryAction(
    val rowTitle: String,
    val rowSubtitle: String,
    val icon: ImageVector,
    val sheetTitle: String,
    val confirmLabel: String,
    val destructive: Boolean,
) {
    RestoreLogo(
        "Restore original logo",
        "Flash the stock backup back to the logo partition",
        Icons.Rounded.Restore,
        "Restore original logo?",
        "Restore",
        destructive = false,
    ),
    RestoreAndDisable(
        "Restore and disable module",
        "Restore the stock logo, then turn the module off",
        Icons.Rounded.RestoreFromTrash,
        "Restore and disable module?",
        "Restore and disable",
        destructive = true,
    ),
    Verify(
        "Verify partition",
        "Re-check partition and backup hashes",
        Icons.Rounded.FactCheck,
        "Verify partition?",
        "Verify",
        destructive = false,
    ),
    Reboot(
        "Reboot device",
        "Restart Android to see the logo and boot animation",
        Icons.Rounded.PowerSettingsNew,
        "Reboot device now?",
        "Reboot",
        destructive = true,
    ),
}

private fun RecoveryAction.sheetMessage(node: String): String = when (this) {
    RecoveryAction.RestoreLogo -> "Flashes your stock logo backup back to $node with readback SHA-256 verification."
    RecoveryAction.RestoreAndDisable ->
        "Restores the stock logo to $node and disables the Sweet Logo Studio module, so nothing is replaced on the next boot."
    RecoveryAction.Verify -> "Reads the logo partition and compares it against the stored stock backup."
    RecoveryAction.Reboot -> "Reboots Android immediately so you can see the bootloader logo and boot animation."
}

/** Backup & Restore page (pushed from Settings): backup status plus the recovery actions. */
@Composable
fun BackupRestoreScreen(
    deviceInfo: DeviceInfo,
    onBack: () -> Unit,
    onRestoreOriginal: () -> Unit,
    onRestoreAndDisableModule: () -> Unit,
    onVerifyPartition: () -> Unit,
    onReboot: () -> Unit,
) {
    var pending by remember { mutableStateOf<RecoveryAction?>(null) }
    // Keep the last action while the sheet animates out so its text doesn't blank mid-dismiss.
    var shown by remember { mutableStateOf(RecoveryAction.RestoreLogo) }
    pending?.let { shown = it }

    BackdropHost(
        background = {
            LargeTitleScaffold(title = "Backup & Restore", onBack = onBack) {
                item(key = "h-status") { GroupHeader("Stock backup") }
                item(key = "g-status") {
                    GroupCard {
                        SettingsRow(
                            icon = Icons.Rounded.Shield,
                            title = "Status",
                            trailing = { ValueTrailing(if (deviceInfo.backupOk) "Verified and protected" else "Not found") },
                        )
                        if (deviceInfo.backupSha.isNotBlank()) {
                            RowSeparator()
                            SettingsRow(
                                icon = Icons.Rounded.Memory,
                                title = "SHA-256",
                                trailing = { ValueTrailing(deviceInfo.backupSha.take(12) + "…") },
                            )
                        }
                        RowSeparator()
                        SettingsRow(
                            icon = Icons.Rounded.Save,
                            title = "SD backup copy",
                            subtitle = deviceInfo.backupSdPath,
                        )
                    }
                }

                item(key = "h-actions") { GroupHeader("Recovery") }
                item(key = "g-actions") {
                    GroupCard {
                        RecoveryAction.entries.forEachIndexed { i, action ->
                            if (i > 0) RowSeparator()
                            SettingsRow(
                                icon = action.icon,
                                title = action.rowTitle,
                                subtitle = action.rowSubtitle,
                                destructive = action.destructive,
                                onClick = { pending = action },
                                trailing = { ChevronTrailing() },
                            )
                        }
                    }
                }
            }
        },
        overlay = {
            AppSheet(visible = pending != null, onDismiss = { pending = null }) {
                ConfirmContent(
                    action = shown,
                    message = shown.sheetMessage(deviceInfo.node),
                    onConfirm = {
                        val action = shown
                        pending = null
                        when (action) {
                            RecoveryAction.RestoreLogo -> onRestoreOriginal()
                            RecoveryAction.RestoreAndDisable -> onRestoreAndDisableModule()
                            RecoveryAction.Verify -> onVerifyPartition()
                            RecoveryAction.Reboot -> onReboot()
                        }
                    },
                    onCancel = { pending = null },
                )
            }
        },
    )
}

@Composable
private fun ConfirmContent(action: RecoveryAction, message: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val palette = LocalAppPalette.current
    Column(Modifier.padding(horizontal = AppDimens.PageMargin, vertical = 4.dp)) {
        Text(
            text = action.sheetTitle,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = message,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            color = palette.textSecondary,
            modifier = Modifier.padding(top = 6.dp, bottom = 20.dp),
        )
        SheetButton(
            label = action.confirmLabel,
            fill = if (action.destructive) palette.destructive else palette.ink,
            textColor = if (action.destructive) Color.White else palette.onInk,
            onClick = onConfirm,
        )
        SheetButton(
            label = "Cancel",
            fill = Color.Transparent,
            textColor = palette.textPrimary,
            onClick = onCancel,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Full-width single-line button, 52 dp tall. */
@Composable
private fun SheetButton(
    label: String,
    fill: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(AppDimens.PrimaryButtonHeight)
            .clip(RoundedCornerShape(AppDimens.PrimaryButtonHeight / 2))
            .background(fill)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
