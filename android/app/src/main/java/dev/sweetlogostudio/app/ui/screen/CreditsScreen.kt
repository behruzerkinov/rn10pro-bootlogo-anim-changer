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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.BuildConfig
import dev.sweetlogostudio.app.R
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.component.kit.AppSurface
import dev.sweetlogostudio.app.ui.component.kit.LargeTitleScaffold
import dev.sweetlogostudio.app.ui.motion.iosEaseInOut
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette

private data class CreditPerson(
    val displayName: String,
    val shortName: String,
    val role: String,
    val telegram: String,
    val github: String,
    @DrawableRes val avatarRes: Int,
)

private val CreditPeople = listOf(
    CreditPerson(
        displayName = "Starlight",
        shortName = "Starlight",
        role = "Original idea & KernelSU module creator",
        telegram = "starlightmii",
        github = "Starlightmii",
        avatarRes = R.drawable.avatar_starlightmii,
    ),
    CreditPerson(
        displayName = "Behruz Erkinov",
        shortName = "Behruz",
        role = "Android app & custom UI",
        telegram = "erkinovbehruz",
        github = "behruzerkinov",
        avatarRes = R.drawable.avatar_behruzerkinov,
    ),
)

private val References = listOf(
    "BakaSU" to "Baka-SU/BakaSU",
    "AndroidLiquidGlass" to "Kyant0/AndroidLiquidGlass",
    "Miuix Blur" to "compose-miuix-ui/miuix",
    "libsu" to "topjohnwu/libsu",
)

/** Credits page: Starlight first, then Behruz, with iOS dual-button bottom bar & blurred person popups. */
@Composable
fun CreditsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalAppPalette.current
    var selectedPerson by remember { mutableStateOf<CreditPerson?>(null) }

    Box(Modifier.fillMaxSize()) {
        LargeTitleScaffold(title = "Credits", onBack = onBack, bottomPadding = 136.dp) {
            item(key = "h-project") { GroupHeader("Project") }
            item(key = "g-project") {
                GroupCard {
                    SettingsRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Sweet Logo Studio",
                        subtitle = "Redmi Note 10 Pro / Pro Max (sweet / sweetin) boot logo & animation studio",
                        trailing = { ValueTrailing(BuildConfig.VERSION_NAME) },
                    )
                }
            }

            item(key = "h-special") { GroupHeader("Special Thanks & Creators") }
            item(key = "g-story") {
                GroupCard {
                    Column(Modifier.padding(AppDimens.CardPadding)) {
                        Text(
                            text = "Built on Starlight's original idea",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Huge thanks to Starlight (@starlightmii), whose original idea and KernelSU module made Redmi Note 10 Pro logo and boot animation customization possible. Inspired by his work and GitHub repository, Behruz Erkinov (@erkinovbehruz) built this standalone native Android app with a custom-crafted UI.",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = palette.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            item(key = "g-special") {
                GroupCard {
                    CreditPeople.forEachIndexed { i, person ->
                        if (i > 0) RowSeparator()
                        SettingsRow(
                            leading = {
                                Image(
                                    painter = painterResource(person.avatarRes),
                                    contentDescription = person.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .border(AppDimens.Hairline, palette.hairline, CircleShape),
                                )
                            },
                            title = person.displayName,
                            subtitle = "@${person.telegram} · github.com/${person.github}",
                            onClick = { selectedPerson = person },
                            trailing = { ChevronTrailing() },
                        )
                    }
                }
            }

            item(key = "h-refs") { GroupHeader("Reference inspiration") }
            item(key = "g-refs") {
                GroupCard {
                    References.forEachIndexed { i, (name, repo) ->
                        if (i > 0) RowSeparator()
                        SettingsRow(
                            icon = Icons.Rounded.Link,
                            title = name,
                            subtitle = repo,
                            onClick = { openUrl(context, "https://github.com/$repo") },
                            trailing = { ChevronTrailing() },
                        )
                    }
                }
            }
        }

        // Dedicated iOS-style two-button bottom bar (Pool reference style)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppDimens.PageMargin, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CreditDualButton(
                label = CreditPeople[0].shortName,
                primary = true,
                onClick = { selectedPerson = CreditPeople[0] },
                modifier = Modifier.weight(1f),
            )
            CreditDualButton(
                label = CreditPeople[1].shortName,
                primary = false,
                onClick = { selectedPerson = CreditPeople[1] },
                modifier = Modifier.weight(1f),
            )
        }

        // Blurred popup for the selected person with Telegram & GitHub big dual buttons
        AppSheet(
            visible = selectedPerson != null,
            onDismiss = { selectedPerson = null },
        ) {
            selectedPerson?.let { person ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        painter = painterResource(person.avatarRes),
                        contentDescription = person.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(1.dp, palette.hairline, CircleShape),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = person.displayName,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = person.role,
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CreditDualButton(
                            label = "Telegram",
                            primary = true,
                            icon = {
                                Icon(
                                    Icons.Rounded.Send,
                                    contentDescription = null,
                                    tint = palette.onInk,
                                    modifier = Modifier.size(17.dp),
                                )
                            },
                            onClick = { openUrl(context, "https://t.me/${person.telegram}") },
                            modifier = Modifier.weight(1f),
                        )
                        CreditDualButton(
                            label = "GitHub",
                            primary = false,
                            icon = {
                                Icon(
                                    Icons.Rounded.Code,
                                    contentDescription = null,
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = { openUrl(context, "https://github.com/${person.github}") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun CreditDualButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
) {
    val palette = LocalAppPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = iosEaseInOut(150),
        label = "credit-btn-scale",
    )
    val shape = RoundedCornerShape(percent = 50)
    if (primary) {
        Box(
            modifier = modifier
                .height(52.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .background(palette.ink)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (icon != null) icon()
                Text(
                    text = label,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.onInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    } else {
        AppSurface(
            shape = shape,
            modifier = modifier
                .height(52.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        ) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (icon != null) icon()
                Text(
                    text = label,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
