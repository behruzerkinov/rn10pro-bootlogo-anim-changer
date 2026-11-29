package dev.sweetlogostudio.app.ui.screen

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Link
import androidx.compose.runtime.Composable
import dev.sweetlogostudio.app.BuildConfig
import dev.sweetlogostudio.app.ui.component.kit.LargeTitleScaffold

private val References = listOf(
    "BakaSU" to "Baka-SU/BakaSU",
    "AndroidLiquidGlass" to "Kyant0/AndroidLiquidGlass",
    "Miuix Blur" to "compose-miuix-ui/miuix",
    "libsu" to "topjohnwu/libsu",
)

/** Credits page (pushed): project, special credits and reference inspiration. */
@Composable
fun CreditsScreen(onBack: () -> Unit) {
    LargeTitleScaffold(title = "Credits", onBack = onBack) {
        item(key = "h-project") { GroupHeader("Project") }
        item(key = "g-project") {
            GroupCard {
                SettingsRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Sweet Logo Studio",
                    subtitle = "Redmi Note 10 Pro / Pro Max (sweet / sweetin) native logo and boot animation studio",
                    trailing = { ValueTrailing(BuildConfig.VERSION_NAME) },
                )
            }
        }

        item(key = "h-special") { GroupHeader("Special credits") }
        item(key = "g-special") {
            GroupCard {
                SettingsRow(icon = Icons.Rounded.Favorite, title = "erkinovbehruz & starlightmii")
            }
        }

        item(key = "h-refs") { GroupHeader("Reference inspiration") }
        item(key = "g-refs") {
            GroupCard {
                References.forEachIndexed { i, (name, repo) ->
                    if (i > 0) RowSeparator()
                    SettingsRow(icon = Icons.Rounded.Link, title = name, subtitle = repo)
                }
            }
        }
    }
}
