package dev.sweetlogostudio.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Rotate90DegreesCcw
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** Flip, rotate, shape and reset over the straighten dial (or the shape choices). */
@Composable
internal fun CropPanel(session: EditorSession, stage: EditorStage, renderer: EditRenderer?) {
    var shapes by rememberSaveable { mutableStateOf(false) }
    val aspect by remember { derivedStateOf { session.doc.crop.aspect } }
    val landscape by remember { derivedStateOf { session.doc.crop.aspectLandscape } }
    val changed by remember { derivedStateOf { session.doc.crop != CropState() } }
    val margin = with(LocalDensity.current) { CROP_MARGIN_DP.dp.toPx() }

    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            LabeledTool(Icons.Rounded.Flip, "Flip", onClick = {
                stage.releaseZoom()
                session.edit { it.copy(crop = it.crop.flippedHorizontally()) }
                stage.flip()
            })
            LabeledTool(Icons.Rounded.Rotate90DegreesCcw, "Rotate", onClick = {
                val source = renderer ?: return@LabeledTool
                stage.releaseZoom()
                val before = source.geometry(session.doc.crop, OUTPUT_W, OUTPUT_H)
                session.edit { it.copy(crop = it.crop.rotatedLeft()) }
                val frame = stage.cropArea(margin)
                val old = fitMap(before.orientedW, before.orientedH, frame).scale
                val new = fitMap(before.orientedH, before.orientedW, frame).scale
                stage.spin(old / new)
            })
            LabeledTool(Icons.Rounded.AspectRatio, "Aspect", onClick = { shapes = !shapes }, active = shapes)
            LabeledTool(
                Icons.Rounded.Restore,
                "Reset",
                onClick = {
                    stage.releaseZoom()
                    session.edit { it.copy(crop = CropState()) }
                },
                enabled = changed,
            )
        }
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth().height(66.dp), contentAlignment = Alignment.Center) {
            if (shapes) {
                fun choose(next: CropAspect, wide: Boolean) {
                    val source = renderer ?: return
                    stage.releaseZoom()
                    session.edit {
                        it.copy(crop = it.crop.withAspect(next, wide, source.sourceWidth, source.sourceHeight))
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (aspect.flippable) {
                        item {
                            EditorIconButton(
                                Icons.Rounded.ScreenRotation,
                                if (landscape) "Use portrait" else "Use landscape",
                                onClick = { choose(aspect, !landscape) },
                            )
                        }
                    }
                    items(CropAspect.entries.toList()) { option ->
                        val label = if (landscape && option.flippable) flippedLabel(option) else option.label
                        EditorPill(label, onClick = { choose(option, landscape) }, filled = option == aspect)
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val read = remember { { session.doc.crop.straighten } }
                    DialHeader("Straighten", read)
                    Spacer(Modifier.height(4.dp))
                    EditDial(
                        label = "Straighten",
                        value = read,
                        min = -45f,
                        max = 45f,
                        tickStep = 1f,
                        majorEvery = 5,
                        perUnit = 8.dp,
                        zeroCatch = 1f,
                        onStart = {
                            stage.releaseZoom()
                            session.begin()
                        },
                        onChange = { token, v ->
                            session.amend(token) { it.copy(crop = it.crop.copy(straighten = v)) }
                        },
                        onEnd = { session.end(it) },
                    )
                }
            }
        }
    }
}

private fun flippedLabel(aspect: CropAspect): String = when (aspect) {
    CropAspect.Screen -> "Screen wide"
    else -> aspect.label.split(':').reversed().joinToString(":")
}
