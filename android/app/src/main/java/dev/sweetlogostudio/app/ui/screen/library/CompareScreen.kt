package dev.sweetlogostudio.app.ui.screen.library

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.ui.component.kit.BackdropHost
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel

private val SlotLabels = listOf("Boot", "Fastboot", "Unlocked", "Destroyed")

/** Loads one slot of [entry]; slots 0/2 fall back to the entry preview like the old detail page. */
private suspend fun loadSlot(viewModel: MainViewModel, entry: LogoEntry?, slot: Int): Bitmap? {
    if (entry == null) return null
    val hash = entry.slots.getOrNull(slot).orEmpty()
    return (if (hash.isNotBlank()) viewModel.loadSlotBitmap(hash) else null)
        ?: if (slot == 0 || slot == 2) viewModel.loadPreviewBitmap(entry) else null
}

/** Route.Compare: this logo next to what is on the phone, per slot (pill segmented chooser). */
@Composable
fun CompareScreen(
    entry: LogoEntry,
    currentEntry: LogoEntry?,
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var slot by rememberSaveable { mutableIntStateOf(0) }

    val mine by produceState<Bitmap?>(null, entry.id, slot) { value = loadSlot(viewModel, entry, slot) }
    val phone by produceState<Bitmap?>(null, currentEntry?.id, slot) { value = loadSlot(viewModel, currentEntry, slot) }

    BackdropHost(
        modifier = Modifier.fillMaxSize().background(palette.page),
        background = {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = statusTop + 64.dp, bottom = navBottom + 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = AppDimens.PageMargin),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SlotLabels.forEachIndexed { i, label -> SlotChip(label, i == slot) { slot = i } }
                }
                Spacer(Modifier.height(24.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageMargin),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
                ) {
                    CompareColumn("This logo", mine, Modifier.weight(1f))
                    CompareColumn(if (currentEntry != null) "On your phone" else "On your phone (unknown)", phone, Modifier.weight(1f))
                }
            }
        },
        overlay = { PageTopBar(title = "Compare", onBack = onBack) },
    )
}

@Composable
private fun CompareColumn(label: String, bitmap: Bitmap?, modifier: Modifier) {
    val palette = LocalAppPalette.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        PreviewFrame(Modifier.fillMaxWidth()) { BitmapFill(bitmap, ContentScale.Fit) }
        Spacer(Modifier.height(8.dp))
        Text(label, fontSize = 13.sp, color = palette.textSecondary, maxLines = 1)
    }
}

@Composable
private fun SlotChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalAppPalette.current
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .height(AppDimens.ChipHeight)
            .clip(shape)
            .background(if (selected) palette.ink else palette.card, shape)
            .then(if (selected) Modifier else Modifier.border(AppDimens.Hairline, palette.hairline, shape))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) palette.onInk else palette.textPrimary,
            maxLines = 1,
        )
    }
}
