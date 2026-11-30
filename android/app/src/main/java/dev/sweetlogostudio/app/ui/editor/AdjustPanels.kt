package dev.sweetlogostudio.app.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Brightness7
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Details
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.InvertColors
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Vignette
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

private val Adjustment.icon: ImageVector
    get() = when (this) {
        Adjustment.Exposure -> Icons.Rounded.Exposure
        Adjustment.Brilliance -> Icons.Rounded.AutoAwesome
        Adjustment.Highlights -> Icons.Rounded.Brightness7
        Adjustment.Shadows -> Icons.Rounded.Brightness4
        Adjustment.Contrast -> Icons.Rounded.Contrast
        Adjustment.Brightness -> Icons.Rounded.Brightness6
        Adjustment.BlackPoint -> Icons.Rounded.DarkMode
        Adjustment.Saturation -> Icons.Rounded.InvertColors
        Adjustment.Vibrance -> Icons.Rounded.Palette
        Adjustment.Warmth -> Icons.Rounded.Thermostat
        Adjustment.Tint -> Icons.Rounded.WaterDrop
        Adjustment.Sharpness -> Icons.Rounded.Details
        Adjustment.Vignette -> Icons.Rounded.Vignette
    }

private val ChipSize = 52.dp

/** "Name  value" line above a dial. Recomposes only when the whole number changes. */
@Composable
internal fun DialHeader(name: String, value: () -> Float) {
    val palette = LocalAppPalette.current
    val shown by remember(name, value) { derivedStateOf { value().roundToInt() } }
    Text(
        text = "$name  $shown",
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary,
        maxLines = 1,
    )
}

/** One circle per control with its value as a ring, over the dial of the chosen one. */
@Composable
internal fun AdjustPanel(session: EditorSession) {
    val chosen = session.adjustment
    val list = rememberLazyListState(initialFirstVisibleItemIndex = chosen.ordinal)
    LaunchedEffect(chosen) { list.animateScrollToItem(chosen.ordinal) }
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val read = remember(chosen) { { session.doc.adjust[chosen] * 100f } }
        DialHeader(chosen.label, read)
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // The chosen circle rests in the middle.
            val side = ((maxWidth - ChipSize) / 2).coerceAtLeast(0.dp)
            LazyRow(
                state = list,
                contentPadding = PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(Adjustment.entries.toList()) { _, item ->
                    AdjustChip(item, session, item == chosen)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        key(chosen) {
            EditDial(
                label = chosen.label,
                value = read,
                min = chosen.min * 100f,
                max = chosen.max * 100f,
                tickStep = 5f,
                majorEvery = 5,
                perUnit = 3.dp,
                zeroCatch = 4f,
                onStart = { session.begin() },
                onChange = { token, v ->
                    session.amend(token) { it.copy(adjust = it.adjust.with(chosen, v / 100f)) }
                },
                onEnd = { session.end(it) },
            )
        }
    }
}

@Composable
private fun AdjustChip(item: Adjustment, session: EditorSession, isSelected: Boolean) {
    val palette = LocalAppPalette.current
    val number by remember(item) { derivedStateOf { (session.doc.adjust[item] * 100f).roundToInt() } }
    Box(
        Modifier
            .size(ChipSize)
            .semantics { selected = isSelected }
            .pressable { session.adjustment = item },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 2.dp.toPx()
            val inset = stroke / 2f
            val ring = Size(size.width - stroke, size.height - stroke)
            drawCircle(
                color = if (isSelected) palette.textPrimary.copy(alpha = 0.55f) else palette.hairline,
                radius = (size.width - stroke) / 2f,
                style = DrawStroke(stroke),
            )
            val value = session.doc.adjust[item]
            if (value != 0f) {
                drawArc(
                    color = if (value > 0f) palette.textPrimary else palette.textSecondary,
                    startAngle = -90f,
                    sweepAngle = 360f * (value / max(abs(item.min), item.max)),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = ring,
                    style = DrawStroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        if (isSelected && number != 0) {
            Text(text = number.toString(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
        } else {
            Icon(
                item.icon,
                contentDescription = item.label,
                tint = if (isSelected) palette.textPrimary else palette.textSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** Live thumbnails of the iOS filter set, then the intensity dial. */
@Composable
internal fun FiltersPanel(session: EditorSession, source: Bitmap?, typefaces: EditorTypefaces) {
    val palette = LocalAppPalette.current
    // A small copy of our own for the thumbnails.
    val small = remember(source) {
        source?.takeIf { !it.isRecycled }?.let {
            val width = 216
            Bitmap.createScaledBitmap(it, width, (width * it.height / it.width).coerceAtLeast(1), true)
        }
    }
    val chosen by remember { derivedStateOf { session.doc.filter } }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (session.doc.filter.ordinal - 2).coerceAtLeast(0))
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LazyRow(
            state = list,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(FilterPreset.entries.toList()) { _, filter ->
                val isSelected = filter == chosen
                Column(
                    Modifier
                        .width(60.dp)
                        .semantics { selected = isSelected }
                        .pressable {
                            if (filter != session.doc.filter) {
                                session.edit { it.copy(filter = filter, filterIntensity = 1f) }
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    val shape = RoundedCornerShape(10.dp)
                    Box(
                        Modifier
                            .size(60.dp, 76.dp)
                            .border(
                                if (isSelected) 2.dp else 0.5.dp,
                                if (isSelected) palette.textPrimary else palette.hairline,
                                shape,
                            )
                            .padding(3.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    ) {
                        if (small != null) FilterThumb(session, small, typefaces, filter)
                    }
                    Text(
                        text = filter.label,
                        fontSize = 10.sp,
                        color = if (isSelected) palette.textPrimary else palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().height(66.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (chosen != FilterPreset.Original) {
                val read = remember { { session.doc.filterIntensity * 100f } }
                DialHeader("Intensity", read)
                Spacer(Modifier.height(4.dp))
                EditDial(
                    label = "Filter intensity",
                    value = read,
                    min = 0f,
                    max = 100f,
                    tickStep = 5f,
                    majorEvery = 5,
                    perUnit = 3.dp,
                    zeroCatch = 0f,
                    onStart = { session.begin() },
                    onChange = { token, v -> session.amend(token) { it.copy(filterIntensity = v / 100f) } },
                    onEnd = { session.end(it) },
                )
            }
        }
    }
}

/** The cropped picture with [filter], drawn by the same renderer as the preview. */
@Composable
private fun FilterThumb(session: EditorSession, small: Bitmap, typefaces: EditorTypefaces, filter: FilterPreset) {
    val renderer = remember(small, filter) { EditRenderer(small, typefaces) }
    Canvas(Modifier.fillMaxSize()) {
        val doc = session.doc.copy(filter = filter, filterIntensity = 1f)
        val geometry = renderer.geometry(doc.crop, OUTPUT_W, OUTPUT_H)
        val frame = geometry.imageRect
        val cover = max(size.width / frame.width, size.height / frame.height)
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val save = native.save()
            native.clipRect(0f, 0f, size.width, size.height)
            native.translate(size.width / 2f - frame.centerX * cover, size.height / 2f - frame.centerY * cover)
            native.scale(cover, cover)
            renderer.draw(native, doc, geometry, DrawOptions(markup = false))
            native.restoreToCount(save)
        }
    }
}
