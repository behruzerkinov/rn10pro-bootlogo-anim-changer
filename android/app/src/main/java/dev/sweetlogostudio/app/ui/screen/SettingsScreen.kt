package dev.sweetlogostudio.app.ui.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurLinear
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.BuildConfig
import dev.sweetlogostudio.app.data.model.AppSettings
import dev.sweetlogostudio.app.data.model.FontChoice
import dev.sweetlogostudio.app.data.model.ThemeMode
import dev.sweetlogostudio.app.ui.component.kit.AppRow
import dev.sweetlogostudio.app.ui.component.kit.AppSwitch
import dev.sweetlogostudio.app.ui.component.kit.LargeTitleScaffold
import dev.sweetlogostudio.app.ui.component.kit.LocalRootSheets
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.fontFamilyFor
import dev.sweetlogostudio.app.ui.theme.nativeBlurSwitchEnabled

private val ThemeOptions = listOf(
    ThemeMode.Light to "Light",
    ThemeMode.Dark to "Dark",
    ThemeMode.System to "System",
)

/** Settings root tab: One UI big header over iOS inset-grouped lists. */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onThemeMode: (ThemeMode) -> Unit,
    onFontChoice: (FontChoice) -> Unit,
    onLiquidGlass: (Boolean) -> Unit,
    onNativeBlur: (Boolean) -> Unit,
    onOpenBackupRestore: () -> Unit,
    onOpenCredits: () -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 120.dp,
) {
    val sheets = LocalRootSheets.current
    val palette = LocalAppPalette.current
    LargeTitleScaffold(title = "Settings", onBack = null, modifier = modifier, bottomPadding = bottomPadding) {
        item(key = "h-appearance") { GroupHeader("Appearance") }
        item(key = "g-appearance") {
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
                    icon = Icons.Rounded.TextFields,
                    title = "Font",
                    onClick = {
                        sheets.show("font-picker") { dismiss ->
                            Text(
                                text = "Font",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            )
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 380.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                FontChoice.entries.forEach { choice ->
                                    val selected = choice == settings.fontChoice
                                    AppRow(
                                        title = choice.label,
                                        titleFontFamily = fontFamilyFor(choice),
                                        trailing = if (selected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Selected",
                                                    tint = palette.accent,
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            onFontChoice(choice)
                                            dismiss()
                                        },
                                    )
                                }
                            }
                        }
                    },
                    trailing = { ValueTrailing(settings.fontChoice.label) },
                )
                RowSeparator()
                SettingsRow(
                    icon = Icons.Rounded.BlurOn,
                    title = "Liquid glass",
                    trailing = { AppSwitch(checked = settings.liquidGlass, onCheckedChange = onLiquidGlass) },
                )
                RowSeparator()
                val blurEnabled = nativeBlurSwitchEnabled(settings)
                SettingsRow(
                    icon = Icons.Rounded.BlurLinear,
                    title = "Native blur",
                    subtitle = if (blurEnabled) null else "Off while Liquid glass is on",
                    trailing = {
                        AppSwitch(checked = settings.nativeBlur, onCheckedChange = onNativeBlur, enabled = blurEnabled)
                    },
                )
            }
        }

        item(key = "h-device") { GroupHeader("Device") }
        item(key = "g-device") {
            GroupCard {
                SettingsRow(
                    icon = Icons.Rounded.Restore,
                    title = "Backup & Restore",
                    onClick = onOpenBackupRestore,
                    trailing = { ChevronTrailing() },
                )
            }
        }

        item(key = "h-about") { GroupHeader("About") }
        item(key = "g-about") {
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
            }
        }
    }
}
