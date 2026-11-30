package dev.sweetlogostudio.app.ui.screen

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Link
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.BuildConfig
import dev.sweetlogostudio.app.R
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.component.kit.AppRowMetrics
import dev.sweetlogostudio.app.ui.component.kit.LargeTitleScaffold
import dev.sweetlogostudio.app.ui.motion.iosEaseInOut
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette

private data class CreditPerson(
    val displayName: String,
    val role: String,
    val telegram: String,
    val github: String,
    @DrawableRes val avatarRes: Int,
)

private val CreditPeople = listOf(
    CreditPerson(
        displayName = "Starlight",
        role = "Original idea & KernelSU module",
        telegram = "starlightmii",
        github = "Starlightmii",
        avatarRes = R.drawable.avatar_starlightmii,
    ),
    CreditPerson(
        displayName = "Behruz Erkinov",
        role = "Android app & custom UI",
        telegram = "erkinovbehruz",
        github = "behruzerkinov",
        avatarRes = R.drawable.avatar_behruzerkinov,
    ),
)

private val References = listOf(
    "BakaSU" to "Baka-SU/BakaSU",
    "Miuix" to "compose-miuix-ui/miuix",
    "libsu" to "topjohnwu/libsu",
)

/** Credits page: the project, its two creators (each row opens a person sheet) and references. */
@Composable
fun CreditsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalAppPalette.current
    var selectedPerson by remember { mutableStateOf<CreditPerson?>(null) }
    // Keep the last person while the sheet animates out so it doesn't blank mid-dismiss.
    var shownPerson by remember { mutableStateOf(CreditPeople[0]) }
    selectedPerson?.let { shownPerson = it }

    Box(Modifier.fillMaxSize()) {
        LargeTitleScaffold(title = "Credits", onBack = onBack) {
            GroupHeader("Project")
            GroupCard {
                SettingsRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Sweet Logo Studio",
                    subtitle = "Boot logo & animation studio",
                    trailing = { ValueTrailing(BuildConfig.VERSION_NAME) },
                )
            }
            GroupFooter("For Redmi Note 10 Pro and Pro Max (sweet / sweetin).")

            GroupHeader("Creators")
            GroupCard {
                CreditPeople.forEachIndexed { i, person ->
                    if (i > 0) RowSeparator()
                    SettingsRow(
                        leading = { Avatar(person, AppRowMetrics.LeadingTile) },
                        title = person.displayName,
                        subtitle = person.role,
                        onClick = { selectedPerson = person },
                        trailing = { ChevronTrailing() },
                    )
                }
            }
            GroupFooter(
                "Huge thanks to Starlight, whose idea and KernelSU module made custom boot logos and " +
                    "animations possible on the Redmi Note 10 Pro. Behruz built this app on that work.",
            )

            GroupHeader("References")
            GroupCard {
                References.forEachIndexed { i, (name, repo) ->
                    if (i > 0) RowSeparator()
                    SettingsRow(
                        icon = Icons.Rounded.Link,
                        title = name,
                        subtitle = repo,
                        onClick = { openUrl(context, "https://github.com/$repo") },
                        // Leaves the app, so an outward arrow rather than a push chevron.
                        trailing = {
                            Icon(
                                Icons.Rounded.ArrowOutward,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }
        }

        AppSheet(
            visible = selectedPerson != null,
            onDismiss = { selectedPerson = null },
        ) {
            PersonContent(
                person = shownPerson,
                onTelegram = { openUrl(context, "https://t.me/${shownPerson.telegram}") },
                onGitHub = { openUrl(context, "https://github.com/${shownPerson.github}") },
            )
        }
    }
}

/** Small grey explanatory text under an inset-grouped card, aligned with the section headers. */
@Composable
internal fun GroupFooter(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = LocalAppPalette.current.textSecondary,
        modifier = Modifier.padding(horizontal = AppDimens.PageMargin + AppDimens.CardPadding).padding(top = 6.dp),
    )
}

@Composable
private fun Avatar(person: CreditPerson, size: Dp) {
    Image(
        painter = painterResource(person.avatarRes),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .border(AppDimens.Hairline, LocalAppPalette.current.hairline, CircleShape),
    )
}

@Composable
private fun PersonContent(person: CreditPerson, onTelegram: () -> Unit, onGitHub: () -> Unit) {
    val palette = LocalAppPalette.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageMargin, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Avatar(person, 76.dp)
        Spacer(Modifier.height(12.dp))
        Text(
            text = person.displayName,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = person.role,
            fontSize = 15.sp,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "@${person.telegram} · ${person.github}",
            fontSize = 13.sp,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
        ) {
            CreditDualButton(
                label = "Telegram",
                primary = true,
                icon = Icons.AutoMirrored.Rounded.Send,
                onClick = onTelegram,
                modifier = Modifier.weight(1f),
            )
            CreditDualButton(
                label = "GitHub",
                primary = false,
                icon = Icons.Rounded.Code,
                onClick = onGitHub,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Solid pill button: ink when [primary], otherwise the elevated grey. */
@Composable
private fun CreditDualButton(
    label: String,
    primary: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = iosEaseInOut(150),
        label = "credit-btn-scale",
    )
    val content = if (primary) palette.onInk else palette.textPrimary
    Row(
        modifier = modifier
            .height(AppDimens.PrimaryButtonHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(percent = 50))
            .background(if (primary) palette.ink else palette.elevated)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
