package dev.sweetlogostudio.app.ui.gallery

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.screen.library.InsetHairline
import dev.sweetlogostudio.app.ui.screen.library.OptionsCard
import dev.sweetlogostudio.app.ui.screen.library.PrimaryPillButton
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text

/** The iOS "Info" panel of the current picture or video. */
@Composable
internal fun ViewerInfoSheet(visible: Boolean, current: GalleryItem, viewModel: MainViewModel, onDismiss: () -> Unit) {
    val palette = LocalAppPalette.current
    AppSheet(visible = visible, onDismiss = onDismiss) {
        val dimensions by produceState<Pair<Int, Int>?>(null, current.stamp) {
            value = null
            value = pictureSize(current, viewModel)
        }
        Column(
            Modifier.padding(horizontal = AppDimens.PageMargin).padding(bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
        ) {
            Text("Info", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            OptionsCard {
                Column {
                    infoRows(current, dimensions, ZoneId.systemDefault()).forEachIndexed { index, (label, value) ->
                        if (index > 0) InsetHairline()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .padding(horizontal = AppDimens.CardPadding, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text(label, fontSize = 15.sp, color = palette.textSecondary, maxLines = 1)
                            Text(
                                value,
                                fontSize = 15.sp,
                                color = palette.textPrimary,
                                textAlign = TextAlign.End,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            PrimaryPillButton("Done", onClick = onDismiss)
        }
    }
}

/** Pixel size of the full picture: a logo's first slot, or an animation's first frame. */
private suspend fun pictureSize(item: GalleryItem, viewModel: MainViewModel): Pair<Int, Int>? {
    item.logo?.let { logo ->
        val hash = logo.slots.firstOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return viewModel.loadSlotBitmap(hash)?.let { it.width to it.height }
    }
    val first = item.anim?.let { viewModel.loadAnimFrames(it).firstOrNull() } ?: return null
    return withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(first.absolutePath, bounds)
        if (bounds.outWidth > 0) bounds.outWidth to bounds.outHeight else null
    }
}
