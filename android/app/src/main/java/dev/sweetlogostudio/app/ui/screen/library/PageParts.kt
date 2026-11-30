package dev.sweetlogostudio.app.ui.screen.library

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.component.kit.AppSurface
import dev.sweetlogostudio.app.ui.component.motion.DrawCheck
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LightPalette
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

/**
 * Destructive confirm sheet for the selection bar. Shown by the app-root popup host, above the dock.
 */
@Composable
internal fun DeleteConfirmSheet(
    visible: Boolean,
    count: Int,
    noun: (Int) -> String,
    note: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalAppPalette.current
    AppSheet(visible = visible, onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.PageMargin)
                .padding(top = 8.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
        ) {
            Text(
                text = "Delete $count ${noun(count)}?",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
            )
            Text(note, fontSize = 13.sp, color = palette.textSecondary)
            Spacer(Modifier.height(4.dp))
            SecondaryPillButton(text = "Delete $count ${noun(count)}", textColor = palette.destructive, onClick = onConfirm)
            SecondaryPillButton(text = "Cancel", onClick = onDismiss)
        }
    }
}

/** Round 24 dp checkmark: white ring over content; ink fill with a drawn check when selected. */
@Composable
internal fun SelectionCheck(selected: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    val ring = LightPalette.page // always white over user content, like iOS Photos
    Box(
        modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) palette.ink else LightPalette.ink.copy(alpha = 0.18f), CircleShape)
            .border(1.5.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        DrawCheck(visible = selected, color = palette.onInk, modifier = Modifier.size(14.dp))
    }
}

/** 40 dp round icon button (glass/blur/solid per surface setting). Press: scale 0.97 + dim. */
@Composable
internal fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    iconModifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    AppSurface(
        shape = CircleShape,
        modifier = modifier
            .size(AppDimens.IconButton)
            .graphicsLayer {
                val s = if (pressed) 0.97f else 1f
                scaleX = s
                scaleY = s
                alpha = if (pressed) 0.85f else 1f
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = palette.textPrimary,
            modifier = Modifier.align(Alignment.Center).then(iconModifier),
        )
    }
}

/** 40 dp pill text button for top bars ("Select" / "Cancel"). */
@Composable
internal fun PillTextButton(text: String, onClick: () -> Unit) {
    val palette = LocalAppPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    AppSurface(
        shape = RoundedCornerShape(50),
        modifier = Modifier
            .height(AppDimens.IconButton)
            .graphicsLayer { alpha = if (pressed) 0.85f else 1f }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
        )
    }
}

/** Full-width 52 dp ink pill (Miuix button). */
@Composable
internal fun PrimaryPillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val palette = LocalAppPalette.current
    TextButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        cornerRadius = AppDimens.PrimaryButtonHeight / 2,
        minHeight = AppDimens.PrimaryButtonHeight,
        colors = ButtonDefaults.textButtonColors(
            color = palette.ink,
            textColor = palette.onInk,
            disabledColor = palette.elevated,
            disabledTextColor = palette.textSecondary,
        ),
    )
}

/** Full-width 52 dp grey pill (Miuix button). */
@Composable
internal fun SecondaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color? = null,
) {
    val palette = LocalAppPalette.current
    TextButton(
        text = text,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        cornerRadius = AppDimens.PrimaryButtonHeight / 2,
        minHeight = AppDimens.PrimaryButtonHeight,
        colors = ButtonDefaults.textButtonColors(color = palette.elevated, textColor = textColor ?: palette.textPrimary),
    )
}

/** Centre-cropped bitmap filling its parent (placeholder colour shows until it loads). */
@Composable
internal fun BoxScope.BitmapFill(bitmap: Bitmap?, contentScale: ContentScale = ContentScale.Crop) {
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    if (image != null) {
        Image(bitmap = image, contentDescription = null, contentScale = contentScale, modifier = Modifier.matchParentSize())
    }
}

/** 9:20 phone-screen frame for previews: 22 dp radius, hairline, elevated placeholder. */
@Composable
internal fun PreviewFrame(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val palette = LocalAppPalette.current
    val shape = RoundedCornerShape(AppDimens.CardRadius)
    Box(
        modifier
            .aspectRatio(9f / 20f)
            .clip(shape)
            .background(palette.elevated, shape)
            .border(AppDimens.Hairline, palette.hairline, shape),
        content = content,
    )
}

/** Detail top bar: round back button left, centred 17 sp title. */
@Composable
internal fun PageTopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    Box(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = AppDimens.PageMargin, vertical = 8.dp),
    ) {
        Box(Modifier.align(Alignment.CenterStart)) {
            CircleIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Back", onClick = onBack)
        }
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
        )
    }
}
