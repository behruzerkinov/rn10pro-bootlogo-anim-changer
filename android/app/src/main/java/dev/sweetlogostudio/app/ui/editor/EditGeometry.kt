package dev.sweetlogostudio.app.ui.editor

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/* Pure geometry of the editor: transforms, crop, snapping and hit tests. No Android imports. */

private val DEG = (Math.PI / 180.0).toFloat()

/** 2D affine map: x' = a·x + c·y + e, y' = b·x + d·y + f. */
data class Affine(val a: Float, val b: Float, val c: Float, val d: Float, val e: Float, val f: Float) {
    fun map(p: Pt): Pt = Pt(a * p.x + c * p.y + e, b * p.x + d * p.y + f)

    /** `(this * other)` applies [other] first. */
    operator fun times(o: Affine): Affine = Affine(
        a = a * o.a + c * o.b,
        b = b * o.a + d * o.b,
        c = a * o.c + c * o.d,
        d = b * o.c + d * o.d,
        e = a * o.e + c * o.f + e,
        f = b * o.e + d * o.f + f,
    )

    fun inverse(): Affine {
        val det = a * d - b * c
        require(abs(det) > 1e-12f) { "Singular transform" }
        val ia = d / det
        val ib = -b / det
        val ic = -c / det
        val id = a / det
        return Affine(ia, ib, ic, id, -(ia * e + ic * f), -(ib * e + id * f))
    }

    companion object {
        val Identity = Affine(1f, 0f, 0f, 1f, 0f, 0f)
        fun translate(x: Float, y: Float) = Affine(1f, 0f, 0f, 1f, x, y)
        fun scale(sx: Float, sy: Float = sx) = Affine(sx, 0f, 0f, sy, 0f, 0f)
        fun rotate(degrees: Float): Affine {
            // Quarter turns stay exact, so an uncropped rotate never resamples by a fraction.
            val norm = ((degrees % 360f) + 360f) % 360f
            val (co, si) = when (norm) {
                0f -> 1f to 0f
                90f -> 0f to 1f
                180f -> -1f to 0f
                270f -> 0f to -1f
                else -> cos(degrees * DEG) to sin(degrees * DEG)
            }
            return Affine(co, si, -si, co, 0f, 0f)
        }
    }
}

/** A uniform scale then a move: how the editor places a picture frame on screen. */
data class ViewMap(val scale: Float, val tx: Float, val ty: Float) {
    fun map(p: Pt): Pt = Pt(p.x * scale + tx, p.y * scale + ty)
    fun unmap(p: Pt): Pt = Pt((p.x - tx) / scale, (p.y - ty) / scale)
    fun map(r: RectN): RectN = RectN(r.left * scale + tx, r.top * scale + ty, r.right * scale + tx, r.bottom * scale + ty)
    fun affine(): Affine = Affine(scale, 0f, 0f, scale, tx, ty)

    /** `(this * other)` applies [other] first. */
    operator fun times(o: ViewMap): ViewMap = ViewMap(scale * o.scale, scale * o.tx + tx, scale * o.ty + ty)

    fun inverse(): ViewMap = ViewMap(1f / scale, -tx / scale, -ty / scale)
}

/** Fits a [w] x [h] frame whole and centred inside [area]. */
fun fitMap(w: Float, h: Float, area: RectN): ViewMap {
    val s = min(area.width / w, area.height / h).coerceAtLeast(1e-4f)
    return ViewMap(s, area.centerX - w * s / 2f, area.centerY - h * s / 2f)
}

fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

fun lerpMap(a: ViewMap, b: ViewMap, t: Float): ViewMap =
    ViewMap(lerpFloat(a.scale, b.scale, t), lerpFloat(a.tx, b.tx, t), lerpFloat(a.ty, b.ty, t))

fun lerpRect(a: RectN, b: RectN, t: Float): RectN = RectN(
    lerpFloat(a.left, b.left, t),
    lerpFloat(a.top, b.top, t),
    lerpFloat(a.right, b.right, t),
    lerpFloat(a.bottom, b.bottom, t),
)

/**
 * The smallest zoom (never under 1) at which a picture of [orientedW] x [orientedH], straightened
 * by [degrees] about its centre, still covers every corner of [rect] (normalised).
 */
fun requiredZoom(rect: RectN, degrees: Float, orientedW: Float, orientedH: Float): Float {
    if (degrees == 0f) return 1f
    val co = cos(degrees * DEG)
    val si = sin(degrees * DEG)
    var zoom = 1f
    for (nx in floatArrayOf(rect.left, rect.right)) {
        for (ny in floatArrayOf(rect.top, rect.bottom)) {
            val x = (nx - 0.5f) * orientedW
            val y = (ny - 0.5f) * orientedH
            // The corner seen from the un-straightened picture.
            val rx = x * co + y * si
            val ry = -x * si + y * co
            zoom = max(zoom, max(abs(rx) / (orientedW / 2f), abs(ry) / (orientedH / 2f)))
        }
    }
    return zoom
}

/**
 * How a source picture of [srcW] x [srcH] pixels lands in the saved [outW] x [outH] picture: the
 * crop is fitted whole and centred, with black bars where its shape differs.
 */
class EditGeometry(
    val srcW: Float,
    val srcH: Float,
    val crop: CropState,
    val outW: Float,
    val outH: Float,
    /** Holds the straighten zoom still while a crop handle is dragged. */
    zoomOverride: Float? = null,
) {
    private val odd = Math.floorMod(crop.quarterTurns, 2) == 1

    /** Size of the picture after the quarter turns, in source pixels. */
    val orientedW: Float = if (odd) srcH else srcW
    val orientedH: Float = if (odd) srcW else srcH

    val zoom: Float = zoomOverride ?: requiredZoom(crop.rect, crop.straighten, orientedW, orientedH)

    /** Rotation the source has on screen, degrees. */
    val rotation: Float = Math.floorMod(crop.quarterTurns, 4) * 90f + crop.straighten
    val mirrored: Boolean = crop.flip

    val sourceToOriented: Affine =
        Affine.translate(orientedW / 2f, orientedH / 2f) *
            Affine.scale(zoom) *
            Affine.rotate(rotation) *
            Affine.scale(if (mirrored) -1f else 1f, 1f) *
            Affine.translate(-srcW / 2f, -srcH / 2f)

    /** The crop in oriented pixels. */
    val cropPx: RectN = RectN(
        crop.rect.left * orientedW,
        crop.rect.top * orientedH,
        crop.rect.right * orientedW,
        crop.rect.bottom * orientedH,
    )

    val orientedToOutput: ViewMap = run {
        val cw = cropPx.width.coerceAtLeast(1f)
        val ch = cropPx.height.coerceAtLeast(1f)
        val k = min(outW / cw, outH / ch)
        ViewMap(k, (outW - cw * k) / 2f - cropPx.left * k, (outH - ch * k) / 2f - cropPx.top * k)
    }

    /** Where the picture shows in the output; the rest is black. */
    val imageRect: RectN = orientedToOutput.map(cropPx)

    val sourceToOutput: Affine = orientedToOutput.affine() * sourceToOriented

    private val outputToSource: Affine = sourceToOutput.inverse()

    /** Output pixels per source pixel. */
    val outScale: Float = orientedToOutput.scale * zoom

    fun toOutput(normalised: Pt): Pt = sourceToOutput.map(Pt(normalised.x * srcW, normalised.y * srcH))

    fun toNormalised(output: Pt): Pt {
        val p = outputToSource.map(output)
        return Pt(p.x / srcW, p.y / srcH)
    }

    /** On-screen angle of an item. A flip mirrors its tilt but never its glyphs. */
    fun outputAngle(sourceRotation: Float): Float =
        rotation + if (mirrored) -sourceRotation else sourceRotation

    fun sourceAngle(outputAngle: Float): Float =
        (outputAngle - rotation).let { if (mirrored) -it else it }

    /** Output pixels per unit of an item's base size (which is in source pixels). */
    fun itemScale(item: MarkItem): Float = item.scale * outScale

    /** A new item: upright, centred at [at] (output px), looking the same size under any crop. */
    fun placeItem(id: Long, content: ItemContent, at: Pt, outputScale: Float = outW / srcW): MarkItem {
        val c = toNormalised(at)
        return MarkItem(id, c.x, c.y, outputScale / outScale, sourceAngle(0f), content)
    }
}

// ---- Item manipulation, all in output space ----

data class ItemPose(val center: Pt, val angle: Float, val scale: Float)

fun EditGeometry.poseOf(item: MarkItem): ItemPose =
    ItemPose(toOutput(Pt(item.cx, item.cy)), outputAngle(item.rotation), itemScale(item))

fun EditGeometry.withPose(item: MarkItem, pose: ItemPose): MarkItem {
    val c = toNormalised(pose.center)
    return item.copy(
        cx = c.x,
        cy = c.y,
        rotation = sourceAngle(pose.angle),
        scale = (pose.scale / outScale).coerceIn(ITEM_MIN_SCALE, ITEM_MAX_SCALE),
    )
}

const val ITEM_MIN_SCALE = 0.05f
const val ITEM_MAX_SCALE = 40f

/** [angle] wrapped into (-180, 180]. */
fun normaliseAngle(angle: Float): Float {
    var a = angle % 360f
    if (a > 180f) a -= 360f
    if (a <= -180f) a += 360f
    return a
}

data class Snap(val value: Float, val snapped: Boolean)

fun snapTo(value: Float, target: Float, threshold: Float): Snap =
    if (abs(value - target) <= threshold) Snap(target, true) else Snap(value, false)

/** Snaps to the nearest multiple of [step] degrees. */
fun snapAngle(angle: Float, step: Float = 90f, threshold: Float = 4f): Snap {
    val nearest = (angle / step).roundToInt() * step
    return snapTo(angle, nearest, threshold)
}

fun rotateAround(p: Pt, center: Pt, degrees: Float): Pt {
    val co = cos(degrees * DEG)
    val si = sin(degrees * DEG)
    val x = p.x - center.x
    val y = p.y - center.y
    return Pt(center.x + x * co - y * si, center.y + x * si + y * co)
}

/** [p] in the unrotated frame of a box centred on [center]. */
fun toBoxLocal(p: Pt, center: Pt, degrees: Float): Pt {
    val r = rotateAround(p, center, -degrees)
    return Pt(r.x - center.x, r.y - center.y)
}

fun insideRotatedBox(p: Pt, center: Pt, halfW: Float, halfH: Float, degrees: Float): Boolean {
    val local = toBoxLocal(p, center, degrees)
    return abs(local.x) <= halfW && abs(local.y) <= halfH
}

fun distance(a: Pt, b: Pt): Float = hypot(a.x - b.x, a.y - b.y)

fun angleOf(from: Pt, to: Pt): Float = atan2(to.y - from.y, to.x - from.x) / DEG

/**
 * One-finger resize of text and stickers: the handle is dragged from [start] to [now] around the
 * item's centre, which scales and turns it together.
 */
fun handleScaleRotate(pose: ItemPose, start: Pt, now: Pt): ItemPose {
    val before = distance(pose.center, start).coerceAtLeast(1f)
    val after = distance(pose.center, now)
    return pose.copy(
        scale = pose.scale * (after / before),
        angle = pose.angle + normaliseAngle(angleOf(pose.center, now) - angleOf(pose.center, start)),
    )
}

const val SHAPE_MIN_SIZE = 0.03f

/**
 * Dragging a shape's handle to [now]. A line or arrow follows with its tip (length and direction);
 * a box changes width and height about its centre. [unit] is how many pixels of the space [now] is
 * in make one source-width fraction at the item's scale; the handle sits [pad] pixels outside the
 * shape. Returns the shape and its on-screen angle.
 */
fun dragShapeHandle(
    shape: ItemContent.Shape,
    center: Pt,
    angle: Float,
    unit: Float,
    mirrored: Boolean,
    pad: Float,
    now: Pt,
): Pair<ItemContent.Shape, Float> {
    fun size(half: Float) = (2f * (half - pad) / unit - shape.stroke).coerceAtLeast(SHAPE_MIN_SIZE)
    if (shape.kind == ShapeKind.Line || shape.kind == ShapeKind.Arrow) {
        // A mirrored arrow's tip is on the local left.
        val toward = angleOf(center, now) + if (mirrored) 180f else 0f
        return shape.copy(width = size(distance(center, now))) to
            snapAngle(normaliseAngle(toward), step = 45f, threshold = 4f).value
    }
    val local = toBoxLocal(now, center, angle)
    return shape.copy(width = size(abs(local.x)), height = size(abs(local.y))) to angle
}

// ---- Crop ----

enum class CropHandle { TopLeft, Top, TopRight, Right, BottomRight, Bottom, BottomLeft, Left, Move }

private val CropHandle.dirX: Int
    get() = when (this) {
        CropHandle.TopLeft, CropHandle.Left, CropHandle.BottomLeft -> -1
        CropHandle.TopRight, CropHandle.Right, CropHandle.BottomRight -> 1
        else -> 0
    }

private val CropHandle.dirY: Int
    get() = when (this) {
        CropHandle.TopLeft, CropHandle.Top, CropHandle.TopRight -> -1
        CropHandle.BottomLeft, CropHandle.Bottom, CropHandle.BottomRight -> 1
        else -> 0
    }

/** The handle under [p]; [box] and [p] in the same pixel space, [reach] = touch radius. */
fun cropHandleAt(p: Pt, box: RectN, reach: Float): CropHandle? {
    val nearL = abs(p.x - box.left) <= reach
    val nearR = abs(p.x - box.right) <= reach
    val nearT = abs(p.y - box.top) <= reach
    val nearB = abs(p.y - box.bottom) <= reach
    val inX = p.x >= box.left - reach && p.x <= box.right + reach
    val inY = p.y >= box.top - reach && p.y <= box.bottom + reach
    // Of two opposite edges both within reach (a tiny box), the closer one wins.
    val left = nearL && (!nearR || p.x < box.centerX)
    val right = nearR && !left
    val top = nearT && (!nearB || p.y < box.centerY)
    val bottom = nearB && !top
    return when {
        left && top -> CropHandle.TopLeft
        right && top -> CropHandle.TopRight
        left && bottom -> CropHandle.BottomLeft
        right && bottom -> CropHandle.BottomRight
        left && inY -> CropHandle.Left
        right && inY -> CropHandle.Right
        top && inX -> CropHandle.Top
        bottom && inX -> CropHandle.Bottom
        box.contains(p) -> CropHandle.Move
        else -> null
    }
}

/**
 * [start] after dragging [handle] by ([dx], [dy]) in normalised units. [ratio], when locked, is
 * normalised width / normalised height. The result stays inside the picture and at least
 * [minW] x [minH] where the picture allows it.
 */
fun dragCrop(
    start: RectN,
    handle: CropHandle,
    dx: Float,
    dy: Float,
    ratio: Float?,
    minW: Float,
    minH: Float,
): RectN {
    if (handle == CropHandle.Move) {
        val mx = dx.coerceIn(-start.left, 1f - start.right)
        val my = dy.coerceIn(-start.top, 1f - start.bottom)
        return RectN(start.left + mx, start.top + my, start.right + mx, start.bottom + my)
    }
    val hx = handle.dirX
    val hy = handle.dirY
    if (ratio == null) {
        var l = start.left
        var t = start.top
        var r = start.right
        var b = start.bottom
        if (hx < 0) l = (l + dx).coerceIn(0f, max(0f, r - minW))
        if (hx > 0) r = (r + dx).coerceIn(min(1f, l + minW), 1f)
        if (hy < 0) t = (t + dy).coerceIn(0f, max(0f, b - minH))
        if (hy > 0) b = (b + dy).coerceIn(min(1f, t + minH), 1f)
        return RectN(l, t, r, b)
    }
    // Locked: one size (the width) drives both; the opposite corner or edge stays put.
    val widthFromX = start.width + hx * dx
    val widthFromY = (start.height + hy * dy) * ratio
    val wanted = when {
        hx == 0 -> widthFromY
        hy == 0 -> widthFromX
        abs(widthFromX - start.width) >= abs(widthFromY - start.width) -> widthFromX
        else -> widthFromY
    }
    val roomX = when {
        hx < 0 -> start.right
        hx > 0 -> 1f - start.left
        else -> 2f * min(start.centerX, 1f - start.centerX)
    }
    val roomY = when {
        hy < 0 -> start.bottom
        hy > 0 -> 1f - start.top
        else -> 2f * min(start.centerY, 1f - start.centerY)
    }
    val largest = min(roomX, roomY * ratio)
    val smallest = min(max(minW, minH * ratio), largest)
    val w = wanted.coerceIn(smallest, largest)
    val h = w / ratio
    val left = when {
        hx < 0 -> start.right - w
        hx > 0 -> start.left
        else -> start.centerX - w / 2f
    }
    val top = when {
        hy < 0 -> start.bottom - h
        hy > 0 -> start.top
        else -> start.centerY - h / 2f
    }
    return RectN(left, top, left + w, top + h)
}

/** Width / height in pixels of the locked shape, or null for freeform. */
fun CropState.lockedRatio(orientedW: Float, orientedH: Float): Float? {
    if (aspect == CropAspect.Original) return orientedW / orientedH
    val base = aspect.ratio ?: return null
    return if (aspectLandscape && aspect.flippable) 1f / base else base
}

/** The largest crop of pixel shape [ratio], centred as near the old crop's centre as fits. */
fun largestCrop(around: RectN, ratio: Float, orientedW: Float, orientedH: Float): RectN {
    val normalised = ratio * orientedH / orientedW
    var w = 1f
    var h = w / normalised
    if (h > 1f) {
        h = 1f
        w = normalised
    }
    val left = (around.centerX - w / 2f).coerceIn(0f, 1f - w)
    val top = (around.centerY - h / 2f).coerceIn(0f, 1f - h)
    return RectN(left, top, left + w, top + h)
}

fun CropState.withAspect(next: CropAspect, landscape: Boolean, srcW: Float, srcH: Float): CropState {
    val odd = Math.floorMod(quarterTurns, 2) == 1
    val ow = if (odd) srcH else srcW
    val oh = if (odd) srcW else srcH
    val state = copy(aspect = next, aspectLandscape = landscape && next.flippable)
    val ratio = state.lockedRatio(ow, oh) ?: return state
    return state.copy(rect = largestCrop(rect, ratio, ow, oh))
}

/** The rotate button: a quarter turn counter-clockwise of what is on screen. */
fun CropState.rotatedLeft(): CropState = copy(
    quarterTurns = Math.floorMod(quarterTurns - 1, 4),
    rect = RectN(rect.top, 1f - rect.right, rect.bottom, 1f - rect.left),
    aspectLandscape = if (aspect.flippable) !aspectLandscape else false,
)

/** The flip button: mirrors left-right what is on screen, whatever the rotation. */
fun CropState.flippedHorizontally(): CropState = copy(
    flip = !flip,
    quarterTurns = Math.floorMod(-quarterTurns, 4),
    straighten = if (straighten == 0f) 0f else -straighten,
    rect = RectN(1f - rect.right, rect.top, 1f - rect.left, rect.bottom),
)
