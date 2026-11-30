package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.LocalSurfaceMode
import dev.sweetlogostudio.app.ui.theme.SurfaceMode
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet

/** Space between the sheet content and the navigation bar. Content adds no bottom margin of its own. */
private val SheetBottomSpacing = 12.dp

/**
 * Miuix bottom sheet. It is drawn by the popup host of the app-root Miuix `Scaffold`, so it covers
 * the dock and the gallery viewer no matter where it is called from. Back press, scrim tap or drag
 * dismiss call [onDismiss]; the caller then sets [visible] = false.
 *
 * The sheet is opaque. Miuix dims what is behind it; with "Blur effects" on, the app below the popup
 * host (and any sheet underneath this one) is also blurred in step with the sheet (see [PopupBlurState]).
 * Content supplies its own side margins ([AppDimens.PageMargin]).
 */
@Composable
fun AppSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    allowDismiss: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val blurState = LocalPopupBlur.current.takeIf { LocalSurfaceMode.current == SurfaceMode.Blur }
    // Remembered here, alongside Miuix's own z-order for this sheet.
    val blurSource = remember { PopupBlurSource() }
    OverlayBottomSheet(
        show = visible,
        onDismissRequest = onDismiss,
        allowDismiss = allowDismiss,
        backgroundColor = LocalAppPalette.current.card,
        cornerRadius = AppDimens.SheetRadius,
        insideMargin = DpSize(0.dp, 0.dp),
        defaultWindowInsetsPadding = false,
    ) {
        // Composed only while the sheet is open or animating out, so hidden sheets never count.
        Column(
            Modifier
                .fillMaxWidth()
                .popupBlurSource(blurState, blurSource)
                .popupBlur(enabled = blurState != null) { blurState?.progressAbove(blurSource) ?: 0f }
                .navigationBarsPadding()
                .padding(bottom = SheetBottomSpacing),
        ) { content() }
    }
}
