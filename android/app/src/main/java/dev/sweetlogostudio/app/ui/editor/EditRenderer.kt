package dev.sweetlogostudio.app.ui.editor

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.hardware.HardwareBuffer
import android.media.Image
import android.media.ImageReader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.util.IdentityHashMap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Text and sticker base sizes, and the text wrap width, as fractions of the source width. */
private const val TEXT_BASE = 0.085f
private const val EMOJI_BASE = 0.22f
private const val TEXT_WRAP = 0.92f
private const val MARKER_ALPHA = 0x6E

/** The app font for text objects, loaded from assets like the UI font (see AppFonts.kt). */
class EditorTypefaces(assets: AssetManager) {
    val regular: Typeface = load(assets, 400, Typeface.DEFAULT)
    val bold: Typeface = load(assets, 700, Typeface.DEFAULT_BOLD)

    private fun load(assets: AssetManager, weight: Int, fallback: Typeface): Typeface = runCatching {
        Typeface.Builder(assets, "fonts/inter.ttf").setFontVariationSettings("'wght' $weight").build()
    }.getOrNull() ?: fallback
}

/** Black or white, whichever reads on [color]. */
fun contrastOn(color: Int): Int {
    val l = (Color.red(color) * LUMA_R + Color.green(color) * LUMA_G + Color.blue(color) * LUMA_B) / 255f
    return if (l > 0.55f) Color.BLACK else Color.WHITE
}

data class DrawOptions(
    /** The stroke under the finger, not yet part of the document. */
    val liveStroke: Stroke? = null,
    /** How visible the cropped-away picture is (crop mode only). */
    val outsideAlpha: Float = 0f,
    /** Keep markup inside the saved picture's frame. */
    val clipMarkup: Boolean = true,
    val markup: Boolean = true,
    /** An item being edited in the text overlay. */
    val hiddenItem: Long? = null,
)

/**
 * The one renderer of the editor: the live preview, the filter thumbnails and the saved picture all
 * go through [draw]. It works in output coordinates on any hardware canvas; [export] gives it an
 * off-screen one. Never recycles [source]. Not thread safe: use one instance per thread.
 */
class EditRenderer(private val source: Bitmap, private val typefaces: EditorTypefaces) {
    val sourceWidth: Float = source.width.toFloat()
    val sourceHeight: Float = source.height.toFloat()

    private val shader = RuntimeShader(EDIT_SHADER).apply {
        setInputShader(
            "image",
            BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
            },
        )
    }
    private val imagePaint = Paint().apply { shader = this@EditRenderer.shader }
    private val matrix = Matrix()
    private val matrixValues = FloatArray(9)

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val eraseMode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    private val strokePaths = IdentityHashMap<Stroke, Path>()

    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private class TextBlock(
        val layout: StaticLayout,
        val paint: TextPaint,
        val width: Float,
        val height: Float,
        val padX: Float,
        val padY: Float,
    )

    private val textBlocks = HashMap<ItemContent, TextBlock>()

    fun geometry(crop: CropState, outW: Float, outH: Float, zoom: Float? = null): EditGeometry =
        EditGeometry(sourceWidth, sourceHeight, crop, outW, outH, zoom)

    /** Draws [doc] onto [canvas], whose current space is the output picture of [geometry]. */
    fun draw(canvas: Canvas, doc: EditDoc, geometry: EditGeometry, options: DrawOptions = DrawOptions()) {
        bindUniforms(doc, geometry)
        if (options.outsideAlpha > 0.004f) {
            drawPicture(canvas, geometry, (options.outsideAlpha * 255f).toInt().coerceIn(0, 255))
        }
        val frame = geometry.imageRect
        val save = canvas.save()
        canvas.clipRect(frame.left, frame.top, frame.right, frame.bottom)
        drawPicture(canvas, geometry, 255)
        canvas.restoreToCount(save)

        if (!options.markup) return
        val markupSave = canvas.save()
        if (options.clipMarkup) canvas.clipRect(0f, 0f, geometry.outW, geometry.outH)
        drawStrokes(canvas, doc.strokes, options.liveStroke, geometry)
        doc.items.forEach { if (it.id != options.hiddenItem) drawItem(canvas, it, geometry) }
        canvas.restoreToCount(markupSave)
    }

    /**
     * Renders the document at [outW] x [outH] with the same GPU pipeline as the preview, into a
     * new software bitmap that the caller owns. Call off the main thread.
     */
    fun export(doc: EditDoc, outW: Int, outH: Int): Bitmap {
        val reader = ImageReader.newInstance(
            outW,
            outH,
            PixelFormat.RGBA_8888,
            1,
            HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT,
        )
        val node = RenderNode("photo-editor-export")
        val renderer = HardwareRenderer()
        try {
            node.setPosition(0, 0, outW, outH)
            renderer.setSurface(reader.surface)
            renderer.setContentRoot(node)
            val canvas = node.beginRecording()
            try {
                canvas.drawColor(Color.BLACK)
                draw(canvas, doc, geometry(doc.crop, outW.toFloat(), outH.toFloat()))
            } finally {
                node.endRecording()
            }
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            val image = reader.acquireNextImage() ?: error("The picture could not be rendered")
            return try {
                readBack(image)
            } finally {
                image.close()
            }
        } finally {
            renderer.destroy()
            node.discardDisplayList()
            reader.close()
        }
    }

    private fun readBack(image: Image): Bitmap {
        val buffer: HardwareBuffer = image.hardwareBuffer ?: error("The picture could not be rendered")
        try {
            val hardware = Bitmap.wrapHardwareBuffer(buffer, ColorSpace.get(ColorSpace.Named.SRGB))
                ?: error("The picture could not be read back")
            val copy: Bitmap? = hardware.copy(Bitmap.Config.ARGB_8888, false)
            hardware.recycle() // our own wrapper
            return copy ?: error("The picture could not be read back")
        } finally {
            buffer.close()
        }
    }

    /** Half width and half height of [content] at item scale 1, in source pixels. */
    fun halfSize(content: ItemContent): Pt = when (content) {
        is ItemContent.Shape -> {
            val stroke = content.stroke * sourceWidth
            val halfW = content.width * sourceWidth / 2f + stroke / 2f
            val halfH = if (content.kind == ShapeKind.Line || content.kind == ShapeKind.Arrow) {
                stroke * 2.5f
            } else {
                content.height * sourceWidth / 2f + stroke / 2f
            }
            Pt(halfW, halfH)
        }
        else -> textBlock(content).let { Pt(it.width / 2f + it.padX, it.height / 2f + it.padY) }
    }

    // ---- Picture ----

    private fun bindUniforms(doc: EditDoc, geometry: EditGeometry) {
        val adjust = doc.adjust.toGrade()
        val look = doc.filter.grade
        val (axisU, axisV) = vignetteAxes(geometry)
        shader.setFloatUniform("sharpness", doc.adjust[Adjustment.Sharpness])
        shader.setFloatUniform("adjA", adjust.packA())
        shader.setFloatUniform("adjB", adjust.packB())
        shader.setFloatUniform("adjC", adjust.packC())
        shader.setFloatUniform("adjM", adjust.packMono())
        shader.setFloatUniform("lookA", look.packA())
        shader.setFloatUniform("lookB", look.packB())
        shader.setFloatUniform("lookC", look.packC())
        shader.setFloatUniform("lookM", look.packMono())
        shader.setFloatUniform(
            "lookAmount",
            if (doc.filter == FilterPreset.Original) 0f else doc.filterIntensity.coerceIn(0f, 1f),
        )
        shader.setFloatUniform("vignette", doc.adjust[Adjustment.Vignette])
        shader.setFloatUniform("vignetteU", axisU)
        shader.setFloatUniform("vignetteV", axisV)
    }

    private fun concat(canvas: Canvas, m: Affine) {
        matrixValues[0] = m.a
        matrixValues[1] = m.c
        matrixValues[2] = m.e
        matrixValues[3] = m.b
        matrixValues[4] = m.d
        matrixValues[5] = m.f
        matrixValues[6] = 0f
        matrixValues[7] = 0f
        matrixValues[8] = 1f
        matrix.setValues(matrixValues)
        canvas.concat(matrix)
    }

    private fun drawPicture(canvas: Canvas, geometry: EditGeometry, alpha: Int) {
        val save = canvas.save()
        concat(canvas, geometry.sourceToOutput)
        imagePaint.alpha = alpha
        canvas.drawRect(0f, 0f, sourceWidth, sourceHeight, imagePaint)
        canvas.restoreToCount(save)
    }

    // ---- Drawing layer ----

    private fun drawStrokes(canvas: Canvas, strokes: List<Stroke>, live: Stroke?, geometry: EditGeometry) {
        if (strokes.isEmpty() && live == null) return
        val erases = live?.kind == BrushKind.Eraser || strokes.any { it.kind == BrushKind.Eraser }
        // The eraser needs the drawing on its own layer, so it never cuts into the picture.
        val save = if (erases) canvas.saveLayer(null, null) else canvas.save()
        concat(canvas, geometry.sourceToOutput)
        if (strokePaths.size > 600) strokePaths.clear()
        strokes.forEach { drawStroke(canvas, it, strokePaths.getOrPut(it) { pathOf(it) }) }
        if (live != null) drawStroke(canvas, live, pathOf(live))
        canvas.restoreToCount(save)
    }

    private fun pathOf(stroke: Stroke): Path {
        val path = Path()
        val points = stroke.points
        if (points.isEmpty()) return path
        fun x(i: Int) = points[i].x * sourceWidth
        fun y(i: Int) = points[i].y * sourceHeight
        path.moveTo(x(0), y(0))
        if (points.size < 3) {
            // A tap still leaves a round dot.
            val last = points.lastIndex
            path.lineTo(x(last) + 0.01f, y(last))
            return path
        }
        for (i in 1 until points.lastIndex) {
            path.quadTo(x(i), y(i), (x(i) + x(i + 1)) / 2f, (y(i) + y(i + 1)) / 2f)
        }
        path.lineTo(x(points.lastIndex), y(points.lastIndex))
        return path
    }

    private fun drawStroke(canvas: Canvas, stroke: Stroke, path: Path) {
        strokePaint.strokeWidth = stroke.width * sourceWidth
        when (stroke.kind) {
            BrushKind.Pen -> {
                strokePaint.xfermode = null
                strokePaint.color = stroke.color
            }
            BrushKind.Marker -> {
                strokePaint.xfermode = null
                strokePaint.color = (stroke.color and 0x00FFFFFF) or (MARKER_ALPHA shl 24)
            }
            BrushKind.Eraser -> {
                strokePaint.color = Color.BLACK
                strokePaint.xfermode = eraseMode
            }
        }
        canvas.drawPath(path, strokePaint)
    }

    // ---- Objects ----

    private fun drawItem(canvas: Canvas, item: MarkItem, geometry: EditGeometry) {
        val pose = geometry.poseOf(item)
        val save = canvas.save()
        canvas.translate(pose.center.x, pose.center.y)
        canvas.rotate(pose.angle)
        canvas.scale(pose.scale, pose.scale)
        when (val content = item.content) {
            is ItemContent.Shape -> {
                // Shapes mirror with the picture; letters and emoji never do.
                if (geometry.mirrored) canvas.scale(-1f, 1f)
                drawShape(canvas, content)
            }
            is ItemContent.Text -> drawText(canvas, content, textBlock(content))
            is ItemContent.Emoji -> {
                val block = textBlock(content)
                canvas.translate(-block.width / 2f, -block.height / 2f)
                block.layout.draw(canvas)
            }
        }
        canvas.restoreToCount(save)
    }

    private fun drawShape(canvas: Canvas, shape: ItemContent.Shape) {
        val hw = shape.width * sourceWidth / 2f
        val hh = shape.height * sourceWidth / 2f
        val stroke = shape.stroke * sourceWidth
        val open = shape.kind == ShapeKind.Line || shape.kind == ShapeKind.Arrow
        shapePaint.color = shape.color
        shapePaint.strokeWidth = stroke
        shapePaint.style = if (shape.filled && !open) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        when (shape.kind) {
            ShapeKind.Line -> canvas.drawLine(-hw, 0f, hw, 0f, shapePaint)
            ShapeKind.Arrow -> {
                canvas.drawLine(-hw, 0f, hw, 0f, shapePaint)
                val head = min(max(stroke * 3.5f, hw * 0.18f), hw * 1.2f)
                val tip = Path().apply {
                    moveTo(hw - head, -head * 0.7f)
                    lineTo(hw, 0f)
                    lineTo(hw - head, head * 0.7f)
                }
                canvas.drawPath(tip, shapePaint)
            }
            ShapeKind.Rectangle -> {
                canvas.drawRoundRect(RectF(-hw, -hh, hw, hh), stroke, stroke, shapePaint)
            }
            ShapeKind.Ellipse -> canvas.drawOval(RectF(-hw, -hh, hw, hh), shapePaint)
            ShapeKind.Bubble -> canvas.drawPath(bubblePath(hw, hh), shapePaint)
        }
    }

    /** Rounded body over the top 80 % of the box, with a tail down to the bottom left. */
    private fun bubblePath(hw: Float, hh: Float): Path {
        val bottom = hh * 0.6f
        val radius = min(hw, (bottom + hh) / 2f) * 0.55f
        val body = Path().apply { addRoundRect(RectF(-hw, -hh, hw, bottom), radius, radius, Path.Direction.CW) }
        val tail = Path().apply {
            moveTo(-hw * 0.48f, bottom - 1f)
            lineTo(-hw * 0.62f, hh)
            lineTo(-hw * 0.14f, bottom - 1f)
            close()
        }
        body.op(tail, Path.Op.UNION)
        return body
    }

    private fun textBlock(content: ItemContent): TextBlock {
        textBlocks[content]?.let { return it }
        if (textBlocks.size > 64) textBlocks.clear()
        val text: String
        val size: Float
        val face: Typeface
        var align = Layout.Alignment.ALIGN_CENTER
        when (content) {
            is ItemContent.Text -> {
                text = content.text
                size = TEXT_BASE * sourceWidth
                face = if (content.bold) typefaces.bold else typefaces.regular
                align = when (content.align) {
                    TextAlignKind.Left -> Layout.Alignment.ALIGN_NORMAL
                    TextAlignKind.Center -> Layout.Alignment.ALIGN_CENTER
                    TextAlignKind.Right -> Layout.Alignment.ALIGN_OPPOSITE
                }
            }
            is ItemContent.Emoji -> {
                text = content.emoji
                size = EMOJI_BASE * sourceWidth
                face = Typeface.DEFAULT
            }
            is ItemContent.Shape -> error("Shapes have no text")
        }
        // Linear, subpixel text lays out the same at every picture size.
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            textSize = size
            typeface = face
            color = Color.WHITE
        }
        val wrap = if (content is ItemContent.Emoji) sourceWidth * 2f else sourceWidth * TEXT_WRAP
        val width = ceil(min(Layout.getDesiredWidth(text, paint), wrap)).toInt().coerceAtLeast(1)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(align)
            .setIncludePad(false)
            .build()
        val padded = content is ItemContent.Text
        val block = TextBlock(
            layout = layout,
            paint = paint,
            width = width.toFloat(),
            height = layout.height.toFloat(),
            padX = if (padded) size * 0.35f else 0f,
            padY = if (padded) size * 0.18f else 0f,
        )
        textBlocks[content] = block
        return block
    }

    private fun drawText(canvas: Canvas, content: ItemContent.Text, block: TextBlock) {
        val halfW = block.width / 2f
        val halfH = block.height / 2f
        val contrast = contrastOn(content.color)
        if (content.background == TextBackground.Filled || content.background == TextBackground.Tint) {
            boxPaint.color = if (content.background == TextBackground.Filled) {
                content.color
            } else {
                (contrast and 0x00FFFFFF) or (0x8C shl 24)
            }
            val radius = block.paint.textSize * 0.28f
            canvas.drawRoundRect(
                RectF(-halfW - block.padX, -halfH - block.padY, halfW + block.padX, halfH + block.padY),
                radius,
                radius,
                boxPaint,
            )
        }
        canvas.translate(-halfW, -halfH)
        val paint = block.paint
        if (content.background == TextBackground.Outline) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = paint.textSize * 0.14f
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = contrast
            block.layout.draw(canvas)
        }
        paint.style = Paint.Style.FILL
        paint.color = if (content.background == TextBackground.Filled) contrast else content.color
        block.layout.draw(canvas)
    }
}
