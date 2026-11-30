package dev.sweetlogostudio.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.core.codec.LogoFormat
import kotlin.math.abs
import kotlin.math.max

/** The saved picture is always a full boot-logo frame. */
internal val OUTPUT_W = LogoFormat.BMP_WIDTH.toFloat()
internal val OUTPUT_H = LogoFormat.BMP_HEIGHT.toFloat()

private const val OUTSIDE_ALPHA = 0.35f
private const val HOLD_TO_COMPARE_MS = 180L

private fun Offset.pt() = Pt(x, y)
private fun Pt.offset() = Offset(x, y)

/** Selection box of one item in editor pixels. */
private class ItemFrame(
    val item: MarkItem,
    val center: Pt,
    val halfW: Float,
    val halfH: Float,
    val angle: Float,
    val handle: Pt,
)

private fun itemFrame(renderer: EditRenderer, geometry: EditGeometry, map: ViewMap, item: MarkItem, pad: Float): ItemFrame {
    val pose = geometry.poseOf(item)
    val center = map.map(pose.center)
    val half = renderer.halfSize(item.content)
    val k = pose.scale * map.scale
    val halfW = half.x * k + pad
    val halfH = half.y * k + pad
    val content = item.content
    val open = content is ItemContent.Shape && (content.kind == ShapeKind.Line || content.kind == ShapeKind.Arrow)
    // Lines are resized by their tip, everything else by the bottom right corner.
    val local = if (open) {
        Pt(if (geometry.mirrored) -halfW else halfW, 0f)
    } else {
        Pt(halfW, halfH)
    }
    val handle = rotateAround(Pt(center.x + local.x, center.y + local.y), center, pose.angle)
    return ItemFrame(item, center, halfW, halfH, pose.angle, handle)
}

private fun hitItem(
    renderer: EditRenderer,
    doc: EditDoc,
    geometry: EditGeometry,
    map: ViewMap,
    at: Pt,
    minHalf: Float,
): MarkItem? = doc.items.asReversed().firstOrNull { item ->
    val frame = itemFrame(renderer, geometry, map, item, 0f)
    insideRotatedBox(at, frame.center, max(frame.halfW, minHalf), max(frame.halfH, minHalf), frame.angle)
}

/**
 * The full-screen picture layer: the shared renderer plus on-screen chrome (crop box, selection,
 * snap guides). Everything that moves is read in the draw phase only.
 */
@Composable
internal fun EditorPicture(
    renderer: EditRenderer?,
    session: EditorSession,
    stage: EditorStage,
    hiddenItem: () -> Long?,
) {
    Canvas(
        Modifier
            .fillMaxSize()
            .onSizeChanged { stage.root = Rect(0f, 0f, it.width.toFloat(), it.height.toFloat()) },
    ) {
        if (renderer == null || stage.root.isEmpty || stage.area.isEmpty) return@Canvas
        val original = stage.showOriginal
        val doc = if (original) EditDoc() else session.doc
        val geometry = renderer.geometry(doc.crop, OUTPUT_W, OUTPUT_H, if (original) null else stage.zoom)
        val margin = CROP_MARGIN_DP.dp.toPx()
        val map = stage.outputMap(geometry, margin)
        val cropT = stage.crop.value.coerceIn(0f, 1f)
        val pivot = stage.area.center

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val save = native.save()
            if (cropT > 0f) {
                // The cropped-away picture must not run under the controls.
                val clip = lerpRect(RectN(0f, 0f, size.width, size.height), stage.areaRectN(), cropT)
                native.clipRect(clip.left, clip.top, clip.right, clip.bottom)
            }
            native.rotate(stage.turn.value, pivot.x, pivot.y)
            native.scale(stage.turnScale.value * stage.mirror.value, stage.turnScale.value, pivot.x, pivot.y)
            native.translate(map.tx, map.ty)
            native.scale(map.scale, map.scale)
            renderer.draw(
                native,
                doc,
                geometry,
                DrawOptions(
                    liveStroke = if (original) null else stage.liveStroke,
                    outsideAlpha = cropT * OUTSIDE_ALPHA,
                    clipMarkup = cropT < 0.01f,
                    hiddenItem = hiddenItem(),
                ),
            )
            native.restoreToCount(save)
        }

        if (cropT > 0.01f && !original) {
            val settled = 1f - (abs(stage.turn.value) / 90f).coerceIn(0f, 1f)
            drawCropChrome(map.map(geometry.imageRect), cropT * settled, stage.cropDragging)
        }

        val interactive = !original && !stage.closing && stage.enter.value > 0.98f
        if (interactive && session.mode == EditorMode.Markup) {
            val center = map.map(Pt(OUTPUT_W / 2f, OUTPUT_H / 2f))
            val frame = map.map(RectN(0f, 0f, OUTPUT_W, OUTPUT_H))
            if (stage.guideX) {
                drawGuide(Offset(center.x, frame.top), Offset(center.x, frame.bottom))
            }
            if (stage.guideY) {
                drawGuide(Offset(frame.left, center.y), Offset(frame.right, center.y))
            }
            val selected = doc.item(session.selectedId)
            if (selected != null && selected.id != hiddenItem()) {
                drawSelection(itemFrame(renderer, geometry, map, selected, 8.dp.toPx()))
            }
        }
    }
}

private fun DrawScope.drawGuide(from: Offset, to: Offset) {
    drawLine(Color.Black.copy(alpha = 0.5f), from, to, strokeWidth = 3.dp.toPx())
    drawLine(Color(0xFFFFD60A), from, to, strokeWidth = 1.dp.toPx())
}

private fun DrawScope.drawSelection(frame: ItemFrame) {
    rotate(frame.angle, frame.center.offset()) {
        val topLeft = Offset(frame.center.x - frame.halfW, frame.center.y - frame.halfH)
        val box = Size(frame.halfW * 2f, frame.halfH * 2f)
        drawRect(Color.Black.copy(alpha = 0.45f), topLeft, box, style = DrawStroke(3.dp.toPx()))
        drawRect(Color.White, topLeft, box, style = DrawStroke(1.dp.toPx()))
    }
    drawCircle(Color.Black.copy(alpha = 0.45f), 9.dp.toPx(), frame.handle.offset())
    drawCircle(Color.White, 7.dp.toPx(), frame.handle.offset())
}

private fun DrawScope.drawCropChrome(box: RectN, alpha: Float, grid: Boolean) {
    val topLeft = Offset(box.left, box.top)
    val size = Size(box.width, box.height)
    drawRect(Color.White.copy(alpha = alpha), topLeft, size, style = DrawStroke(1.dp.toPx()))
    if (grid) {
        for (i in 1..2) {
            val x = box.left + box.width * i / 3f
            val y = box.top + box.height * i / 3f
            val line = Color.White.copy(alpha = alpha * 0.5f)
            drawLine(line, Offset(x, box.top), Offset(x, box.bottom), 0.5.dp.toPx())
            drawLine(line, Offset(box.left, y), Offset(box.right, y), 0.5.dp.toPx())
        }
    }
    // Heavy corner brackets and edge bars, sitting just outside the box.
    val thick = 3.dp.toPx()
    val arm = minOf(20.dp.toPx(), box.width / 3f, box.height / 3f)
    val white = Color.White.copy(alpha = alpha)
    fun bar(x: Float, y: Float, w: Float, h: Float) = drawRect(white, Offset(x, y), Size(w, h))
    val l = box.left - thick
    val t = box.top - thick
    val r = box.right
    val b = box.bottom
    bar(l, t, arm + thick, thick)
    bar(l, t, thick, arm + thick)
    bar(r - arm, t, arm + thick, thick)
    bar(r, t, thick, arm + thick)
    bar(l, b, arm + thick, thick)
    bar(l, b - arm, thick, arm + thick)
    bar(r - arm, b, arm + thick, thick)
    bar(r, b - arm, thick, arm + thick)
    bar(box.centerX - arm / 2f, t, arm, thick)
    bar(box.centerX - arm / 2f, b, arm, thick)
    bar(l, box.centerY - arm / 2f, thick, arm)
    bar(r, box.centerY - arm / 2f, thick, arm)
}

/**
 * Touches on the editing area (the node this is on must cover exactly [EditorStage.area]). Every
 * change is consumed, so nothing underneath ever sees a drag.
 */
internal fun Modifier.editorGestures(
    renderer: EditRenderer?,
    session: EditorSession,
    stage: EditorStage,
    onEditText: (MarkItem) -> Unit,
): Modifier = pointerInput(renderer, session, stage) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        if (renderer == null || stage.closing || stage.enter.value < 0.98f || session.saving != null) {
            consumeUntilUp()
            return@awaitEachGesture
        }
        when (session.mode) {
            EditorMode.Adjust, EditorMode.Filters -> compareGesture(down, stage)
            EditorMode.Crop -> cropGesture(down, renderer, session, stage)
            EditorMode.Markup -> markupGesture(down, renderer, session, stage, onEditText)
        }
    }
}

private suspend fun AwaitPointerEventScope.consumeUntilUp() {
    while (true) {
        val event = awaitPointerEvent()
        event.changes.forEach { it.consume() }
        if (event.changes.none { it.pressed }) return
    }
}

/** Press and hold shows the original. */
private suspend fun AwaitPointerEventScope.compareGesture(down: PointerInputChange, stage: EditorStage) {
    var released = false
    val early = withTimeoutOrNull(HOLD_TO_COMPARE_MS) {
        while (true) {
            val event = awaitPointerEvent()
            event.changes.forEach { it.consume() }
            if (event.changes.none { it.pressed }) {
                released = true
                break
            }
            val moved = event.changes.any { (it.position - down.position).getDistance() > viewConfiguration.touchSlop }
            if (moved) break
        }
        true
    }
    if (released) return
    if (early != null) {
        consumeUntilUp()
        return
    }
    stage.showOriginal = true
    try {
        consumeUntilUp()
    } finally {
        stage.showOriginal = false
    }
}

private suspend fun AwaitPointerEventScope.cropGesture(
    down: PointerInputChange,
    renderer: EditRenderer,
    session: EditorSession,
    stage: EditorStage,
) {
    val origin = stage.area.topLeft
    val margin = CROP_MARGIN_DP.dp.toPx()
    val geometry = renderer.geometry(session.doc.crop, OUTPUT_W, OUTPUT_H, stage.zoom)
    val view = stage.viewMap(geometry, margin)
    val handle = cropHandleAt((down.position + origin).pt(), view.map(geometry.cropPx), 30.dp.toPx())
    if (handle == null) {
        consumeUntilUp()
        return
    }
    val start = session.doc.crop
    val startZoom = geometry.zoom
    val ow = geometry.orientedW
    val oh = geometry.orientedH
    val ratio = start.lockedRatio(ow, oh)?.let { it * oh / ow }
    val minSide = 64.dp.toPx() / view.scale
    val gesture = session.begin()
    stage.holdZoom(startZoom)
    stage.cropDragging = true
    try {
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id }
            event.changes.forEach { it.consume() }
            if (change == null || !change.pressed) break
            val delta = change.position - down.position
            val rect = dragCrop(
                start.rect,
                handle,
                delta.x / view.scale / ow,
                delta.y / view.scale / oh,
                ratio,
                minSide / ow,
                minSide / oh,
            )
            if (session.amend(gesture) { it.copy(crop = it.crop.copy(rect = rect)) }) {
                // The picture never shrinks under the finger; it grows only to stay covering.
                stage.holdZoom(max(startZoom, requiredZoom(rect, start.straighten, ow, oh)))
            }
        }
        consumeUntilUp()
    } finally {
        stage.cropDragging = false
        session.end(gesture)
        val crop = session.doc.crop
        val settled = renderer.geometry(crop, OUTPUT_W, OUTPUT_H)
        stage.settleZoom(settled.zoom)
    }
}

private enum class Grab { Handle, Move, Draw, Nothing }

/** The live pose of a dragged object before snapping, in output space. */
private class DragPose(var pose: ItemPose)

private suspend fun AwaitPointerEventScope.markupGesture(
    down: PointerInputChange,
    renderer: EditRenderer,
    session: EditorSession,
    stage: EditorStage,
    onEditText: (MarkItem) -> Unit,
) {
    val origin = stage.area.topLeft
    val geometry = renderer.geometry(session.doc.crop, OUTPUT_W, OUTPUT_H)
    val map = stage.outputMap(geometry, CROP_MARGIN_DP.dp.toPx())
    val start = (down.position + origin).pt()
    val minHalf = 22.dp.toPx()
    val snapPx = 8.dp.toPx() / map.scale
    val slop = viewConfiguration.touchSlop

    val selected = session.doc.item(session.selectedId)
    val selectedFrame = selected?.let { itemFrame(renderer, geometry, map, it, 8.dp.toPx()) }
    val hit = hitItem(renderer, session.doc, geometry, map, start, minHalf)
    val tool = session.tool
    val grab = when {
        selectedFrame != null && distance(start, selectedFrame.handle) <= 26.dp.toPx() -> Grab.Handle
        hit != null && (tool == null || hit.id == session.selectedId) -> Grab.Move
        tool != null -> Grab.Draw
        else -> Grab.Nothing
    }
    var target: MarkItem? = when (grab) {
        Grab.Handle -> selected
        Grab.Move -> hit
        else -> null
    }

    // Brush size is chosen as seen on screen, whatever the crop.
    val strokeColor = session.brushColor
    val strokeWidth = session.brushWidth * OUTPUT_W / (geometry.outScale * renderer.sourceWidth)
    fun normalised(view: Pt) = geometry.toNormalised(map.unmap(view))
    val points = ArrayList<Pt>()
    var lastPoint = start

    var gesture: Int? = null
    var moved = false
    var transforming = false
    var drag: DragPose? = null
    var finished = false

    fun applyPose(id: Long, token: Int, raw: ItemPose) {
        val x = snapTo(raw.center.x, OUTPUT_W / 2f, snapPx)
        val y = snapTo(raw.center.y, OUTPUT_H / 2f, snapPx)
        val angle = snapAngle(raw.angle)
        stage.guideX = x.snapped
        stage.guideY = y.snapped
        val snapped = raw.copy(center = Pt(x.value, y.value), angle = angle.value)
        session.amend(token) { doc ->
            val item = doc.item(id) ?: return@amend doc
            doc.replaceItem(geometry.withPose(item, snapped))
        }
    }

    try {
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) {
                event.changes.forEach { it.consume() }
                finished = true
                break
            }
            if (pressed.size >= 2) {
                if (!transforming) {
                    // A second finger turns any gesture into pinch / rotate; a half-drawn line goes.
                    transforming = true
                    stage.liveStroke = null
                    val middle = event.calculateCentroid(useCurrent = true) + origin
                    val chosen = target
                        ?: session.doc.item(session.selectedId)
                        ?: hitItem(renderer, session.doc, geometry, map, middle.pt(), minHalf)
                    val current = session.doc.item(chosen?.id)
                    target = current
                    if (current != null) {
                        session.selectedId = current.id
                        if (gesture == null) gesture = session.begin()
                        drag = DragPose(drag?.pose ?: geometry.poseOf(current))
                    }
                }
                val id = target?.id
                val token = gesture
                val live = drag
                if (id != null && token != null && live != null) {
                    val pan = event.calculatePan()
                    live.pose = ItemPose(
                        center = Pt(live.pose.center.x + pan.x / map.scale, live.pose.center.y + pan.y / map.scale),
                        angle = live.pose.angle + event.calculateRotation(),
                        scale = live.pose.scale * event.calculateZoom(),
                    )
                    applyPose(id, token, live.pose)
                }
            } else if (!transforming) {
                val change = pressed.first()
                val at = (change.position + origin).pt()
                if (!moved && change.id == down.id && distance(start, at) > slop) {
                    moved = true
                    val current = target
                    if (grab == Grab.Draw) {
                        session.selectedId = null
                        points.add(normalised(start))
                    } else if (current != null) {
                        session.selectedId = current.id
                        gesture = session.begin()
                        drag = DragPose(geometry.poseOf(current))
                    }
                }
                if (moved) {
                    val current = target
                    val token = gesture
                    val live = drag
                    when {
                        grab == Grab.Draw && tool != null -> {
                            if (distance(lastPoint, at) > 1.5f) {
                                lastPoint = at
                                points.add(normalised(at))
                                stage.liveStroke = Stroke(tool, strokeColor, strokeWidth, points.toList())
                            }
                        }
                        grab == Grab.Move && current != null && token != null && live != null -> {
                            val dx = (at.x - start.x) / map.scale
                            val dy = (at.y - start.y) / map.scale
                            val from = live.pose.center
                            applyPose(current.id, token, live.pose.copy(center = Pt(from.x + dx, from.y + dy)))
                        }
                        grab == Grab.Handle && current != null && token != null && selectedFrame != null -> {
                            // Keep the offset between the finger and the handle it grabbed.
                            val finger = Pt(
                                at.x + selectedFrame.handle.x - start.x,
                                at.y + selectedFrame.handle.y - start.y,
                            )
                            val pose = geometry.poseOf(current)
                            val content = current.content
                            session.amend(token) { doc ->
                                val item = doc.item(current.id) ?: return@amend doc
                                val resized = if (content is ItemContent.Shape) {
                                    val (shape, angle) = dragShapeHandle(
                                        shape = content,
                                        center = selectedFrame.center,
                                        angle = pose.angle,
                                        unit = pose.scale * map.scale * renderer.sourceWidth,
                                        mirrored = geometry.mirrored,
                                        // The handle sits this far outside the shape's own box.
                                        pad = 8.dp.toPx(),
                                        now = finger,
                                    )
                                    item.copy(content = shape, rotation = geometry.sourceAngle(angle))
                                } else {
                                    val next = handleScaleRotate(
                                        pose.copy(center = selectedFrame.center),
                                        selectedFrame.handle,
                                        finger,
                                    )
                                    val angle = snapAngle(next.angle).value
                                    geometry.withPose(item, next.copy(center = pose.center, angle = angle))
                                }
                                doc.replaceItem(resized)
                            }
                        }
                    }
                }
            }
            event.changes.forEach { it.consume() }
        }
    } finally {
        stage.guideX = false
        stage.guideY = false
        stage.liveStroke = null
        gesture?.let { session.end(it) }
    }
    if (!finished || transforming) return

    if (grab == Grab.Draw && moved && tool != null) {
        val stroke = Stroke(tool, strokeColor, strokeWidth, points.toList())
        session.edit { it.copy(strokes = it.strokes + stroke) }
    } else if (!moved && grab != Grab.Handle) {
        // A tap: select, edit, deselect, or leave a dot.
        when {
            hit != null -> {
                if (hit.id == session.selectedId && hit.content is ItemContent.Text) {
                    onEditText(hit)
                } else {
                    session.selectedId = hit.id
                }
            }
            session.selectedId != null -> session.selectedId = null
            tool == BrushKind.Pen || tool == BrushKind.Marker -> {
                val dot = Stroke(tool, strokeColor, strokeWidth, listOf(normalised(start)))
                session.edit { it.copy(strokes = it.strokes + dot) }
            }
        }
    } else if (grab == Grab.Handle && !moved && hit?.content is ItemContent.Text && hit.id == session.selectedId) {
        onEditText(hit)
    }
}
