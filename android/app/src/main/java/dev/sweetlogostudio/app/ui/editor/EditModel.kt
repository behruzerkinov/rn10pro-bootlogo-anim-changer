package dev.sweetlogostudio.app.ui.editor

/*
 * The whole edit is plain data. Positions are normalised to the source picture (x / width,
 * y / height) and every length (stroke width, shape size, item scale) is relative to the source
 * width, so the same document renders identically at preview and export size. No Android imports.
 */

/** A point; normalised or pixel space depending on where it is used. */
data class Pt(val x: Float, val y: Float)

/** A rectangle; [left]/[top] are the smaller values. */
data class RectN(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun contains(p: Pt): Boolean = p.x in left..right && p.y in top..bottom

    companion object {
        val Full = RectN(0f, 0f, 1f, 1f)
    }
}

/** Aspect presets of the crop tool; [ratio] is width / height, null = free or the picture's own. */
enum class CropAspect(val label: String, val ratio: Float?, val flippable: Boolean) {
    Free("Freeform", null, false),
    Original("Original", null, false),
    Square("Square", 1f, false),
    Screen("Screen", 9f / 20f, true),
    NineSixteen("9:16", 9f / 16f, true),
    TwoThree("2:3", 2f / 3f, true),
    ThreeFour("3:4", 3f / 4f, true),
    FourFive("4:5", 4f / 5f, true),
}

/**
 * Applied in this order: horizontal [flip], [quarterTurns] clockwise, [straighten] degrees
 * (positive = clockwise) with just enough zoom to keep the crop filled, then [rect] (normalised to
 * the turned picture).
 */
data class CropState(
    val flip: Boolean = false,
    val quarterTurns: Int = 0,
    val straighten: Float = 0f,
    val rect: RectN = RectN.Full,
    val aspect: CropAspect = CropAspect.Free,
    /** Swaps a flippable preset between portrait and landscape. */
    val aspectLandscape: Boolean = false,
)

enum class BrushKind { Pen, Marker, Eraser }

/** One finger stroke. [width] is a fraction of the source width. */
data class Stroke(
    val kind: BrushKind,
    val color: Int,
    val width: Float,
    val points: List<Pt>,
)

enum class TextAlignKind { Left, Center, Right }

/** None: plain glyphs. Filled: solid box. Tint: translucent box. Outline: contrasting edge. */
enum class TextBackground { None, Filled, Tint, Outline }

enum class ShapeKind { Line, Arrow, Rectangle, Ellipse, Bubble }

sealed interface ItemContent {
    data class Text(
        val text: String,
        val color: Int,
        val align: TextAlignKind = TextAlignKind.Center,
        val background: TextBackground = TextBackground.None,
        val bold: Boolean = true,
    ) : ItemContent

    data class Emoji(val emoji: String) : ItemContent

    /** [width] / [height] / [stroke] are fractions of the source width at scale 1. */
    data class Shape(
        val kind: ShapeKind,
        val color: Int,
        val width: Float,
        val height: Float,
        val stroke: Float,
        val filled: Boolean = false,
    ) : ItemContent
}

/**
 * A movable object. [cx], [cy]: centre, normalised to the source picture. [rotation]: degrees in
 * the source frame. [scale]: multiplier over the content's base size.
 */
data class MarkItem(
    val id: Long,
    val cx: Float,
    val cy: Float,
    val scale: Float,
    val rotation: Float,
    val content: ItemContent,
)

private const val NAME_MAX = 40
private const val EDITED_SUFFIX = " (edited)"

/** The new logo's name: the source's, marked once, within the library's name length. */
fun editedLogoName(source: String): String {
    val stem = source.removeSuffix(EDITED_SUFFIX).trim()
    return stem.take(NAME_MAX - EDITED_SUFFIX.length).trim() + EDITED_SUFFIX
}

/** Everything one undo step can change. */
data class EditDoc(
    val adjust: Adjustments = Adjustments(),
    val filter: FilterPreset = FilterPreset.Original,
    val filterIntensity: Float = 1f,
    val crop: CropState = CropState(),
    /** Finger drawing, one layer: the eraser only removes from this. */
    val strokes: List<Stroke> = emptyList(),
    /** Text, stickers and shapes, bottom first; always above the drawing layer. */
    val items: List<MarkItem> = emptyList(),
) {
    /** True when saving would give back the source picture unchanged. */
    val isUntouched: Boolean
        get() = adjust.isNeutral &&
            (filter == FilterPreset.Original || filterIntensity <= 0f) &&
            crop.copy(aspect = CropAspect.Free, aspectLandscape = false) == CropState() &&
            strokes.isEmpty() && items.isEmpty()

    fun item(id: Long?): MarkItem? = if (id == null) null else items.firstOrNull { it.id == id }

    fun replaceItem(item: MarkItem): EditDoc = copy(items = items.map { if (it.id == item.id) item else it })

    fun removeItem(id: Long): EditDoc = copy(items = items.filterNot { it.id == id })

    fun nextItemId(): Long = (items.maxOfOrNull { it.id } ?: 0L) + 1L
}
