package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Text

/** Row metrics shared by [AppRow] and list separators so insets always line up with the title. */
object AppRowMetrics {
    val LeadingTile = 36.dp
    val LeadingGap = 12.dp

    /** Space [BasicComponent] itself leaves after its start slot; [AppRow] pads up to [LeadingGap]. */
    internal val BuiltInGap = 8.dp

    /** Start inset of a hairline that should begin under the title of a row with a leading tile. */
    val SeparatorInsetWithLeading = AppDimens.CardPadding + LeadingTile + LeadingGap
}

/**
 * List row built on Miuix [BasicComponent] (press feedback and click handling come from Miuix):
 * 16 sp title (optional small grey [subtitle]), optional [leading] slot and trailing slot.
 */
@Composable
fun AppRow(
    title: String,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    subtitle: String? = null,
    titleColor: Color = Color.Unspecified,
    titleFontFamily: FontFamily? = null,
) {
    val palette = LocalAppPalette.current
    BasicComponent(
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
        startAction = leading?.let { slot ->
            { Box(Modifier.padding(end = AppRowMetrics.LeadingGap - AppRowMetrics.BuiltInGap)) { slot() } }
        },
        endActions = trailing?.let { slot -> { slot() } },
        insideMargin = PaddingValues(horizontal = AppDimens.CardPadding, vertical = 8.dp),
        onClick = onClick,
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontFamily = titleFontFamily,
            color = if (titleColor == Color.Unspecified) palette.textPrimary else titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
