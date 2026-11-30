package dev.sweetlogostudio.app.ui.editor

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/*
 * Colour maths of the editor. The picture is graded on the GPU by [EDIT_SHADER]; the functions here
 * are the same steps in the same order in plain Kotlin, so they can be unit tested. Change the two
 * together. No Android imports.
 */

/** One iOS-style dial. Values run from [min] to [max]; 0 changes nothing. */
enum class Adjustment(val label: String, val min: Float = -1f, val max: Float = 1f) {
    Exposure("Exposure"),
    Brilliance("Brilliance"),
    Highlights("Highlights"),
    Shadows("Shadows"),
    Contrast("Contrast"),
    Brightness("Brightness"),
    BlackPoint("Black Point"),
    Saturation("Saturation"),
    Vibrance("Vibrance"),
    Warmth("Warmth"),
    Tint("Tint"),
    Sharpness("Sharpness", min = 0f),
    Vignette("Vignette", min = 0f),
}

/** The dial values; a missing entry is 0, and zeros are never stored (so equality is exact). */
data class Adjustments(private val values: Map<Adjustment, Float> = emptyMap()) {
    operator fun get(a: Adjustment): Float = values[a] ?: 0f

    fun with(a: Adjustment, value: Float): Adjustments {
        val v = value.coerceIn(a.min, a.max)
        return Adjustments(if (v == 0f) values - a else values + (a to v))
    }

    val isNeutral: Boolean get() = values.isEmpty()

    fun toGrade(): Grade = Grade(
        exposure = this[Adjustment.Exposure],
        brilliance = this[Adjustment.Brilliance],
        highlights = this[Adjustment.Highlights],
        shadows = this[Adjustment.Shadows],
        contrast = this[Adjustment.Contrast],
        brightness = this[Adjustment.Brightness],
        blackPoint = this[Adjustment.BlackPoint],
        saturation = this[Adjustment.Saturation],
        vibrance = this[Adjustment.Vibrance],
        warmth = this[Adjustment.Warmth],
        tint = this[Adjustment.Tint],
    )
}

/** One pass of per-pixel grading; used for the dials and again for a filter's look. */
data class Grade(
    val exposure: Float = 0f,
    val brilliance: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val contrast: Float = 0f,
    val brightness: Float = 0f,
    val blackPoint: Float = 0f,
    val saturation: Float = 0f,
    val vibrance: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val mono: Boolean = false,
    /** Channel mix of the grey when [mono]; sums to 1. */
    val monoRed: Float = LUMA_R,
    val monoGreen: Float = LUMA_G,
    val monoBlue: Float = LUMA_B,
) {
    /** Shader uniform "…A". */
    fun packA() = floatArrayOf(exposure, brilliance, highlights, shadows)

    /** Shader uniform "…B". */
    fun packB() = floatArrayOf(contrast, brightness, blackPoint, saturation)

    /** Shader uniform "…C". */
    fun packC() = floatArrayOf(vibrance, warmth, tint, 0f)

    /** Shader uniform "…M". */
    fun packMono() = floatArrayOf(monoRed, monoGreen, monoBlue, if (mono) 1f else 0f)
}

/** The iOS Photos filter set. */
enum class FilterPreset(val label: String, val grade: Grade) {
    Original("Original", Grade()),
    Vivid("Vivid", Grade(contrast = 0.16f, saturation = 0.30f, blackPoint = 0.12f)),
    VividWarm("Vivid Warm", Grade(contrast = 0.16f, saturation = 0.28f, blackPoint = 0.12f, warmth = 0.45f)),
    VividCool("Vivid Cool", Grade(contrast = 0.16f, saturation = 0.28f, blackPoint = 0.12f, warmth = -0.45f)),
    Dramatic("Dramatic", Grade(contrast = 0.26f, saturation = -0.18f, shadows = -0.55f, highlights = -0.4f, blackPoint = 0.14f)),
    DramaticWarm(
        "Dramatic Warm",
        Grade(contrast = 0.26f, saturation = -0.18f, shadows = -0.55f, highlights = -0.4f, blackPoint = 0.14f, warmth = 0.5f),
    ),
    DramaticCool(
        "Dramatic Cool",
        Grade(contrast = 0.26f, saturation = -0.18f, shadows = -0.55f, highlights = -0.4f, blackPoint = 0.14f, warmth = -0.5f),
    ),
    Mono("Mono", Grade(contrast = 0.06f, mono = true)),
    Silvertone(
        "Silvertone",
        Grade(contrast = 0.14f, brightness = 0.22f, highlights = 0.35f, mono = true, monoRed = 0.35f, monoGreen = 0.55f, monoBlue = 0.10f),
    ),
    Noir(
        "Noir",
        Grade(contrast = 0.42f, brightness = -0.14f, blackPoint = 0.22f, mono = true, monoRed = 0.30f, monoGreen = 0.60f, monoBlue = 0.10f),
    ),
}

const val LUMA_R = 0.2126f
const val LUMA_G = 0.7152f
const val LUMA_B = 0.0722f

/** Scales x·(1-x)³ so its peak is 1. */
private const val BUMP_NORM = 9.481481f

private fun unit(v: Float): Float = v.coerceIn(0f, 1f)

private fun luma(r: Float, g: Float, b: Float) = r * LUMA_R + g * LUMA_G + b * LUMA_B

/** The tone curve's change at lightness [l]; zero at pure black and pure white. */
fun toneDelta(l: Float, shadows: Float, highlights: Float, brilliance: Float): Float {
    val inv = 1f - l
    val low = BUMP_NORM * l * inv * inv * inv
    val high = BUMP_NORM * l * l * l * inv
    return (shadows * 0.1f + brilliance * 0.08f) * low + (highlights * 0.1f - brilliance * 0.05f) * high
}

/** Grades one sRGB colour (components 0..1) in place. Mirrors `grade()` in the shader. */
fun gradeColor(rgb: FloatArray, grade: Grade): FloatArray {
    var r = rgb[0]
    var g = rgb[1]
    var b = rgb[2]
    if (grade.exposure != 0f) {
        // In approximately linear light, like a camera's exposure.
        val gain = 2f.pow(grade.exposure * 1.5f)
        r = unit(r.pow(2.2f) * gain).pow(1f / 2.2f)
        g = unit(g.pow(2.2f) * gain).pow(1f / 2.2f)
        b = unit(b.pow(2.2f) * gain).pow(1f / 2.2f)
    }
    // White balance multiplies, so black stays black.
    val w = grade.warmth
    val t = grade.tint
    r = unit(r * (1f + 0.18f * w) * (1f + 0.05f * t))
    g = unit(g * (1f - 0.14f * t))
    b = unit(b * (1f - 0.18f * w) * (1f + 0.05f * t))

    val bp = grade.blackPoint * 0.2f
    r = unit((r - bp) / (1f - bp))
    g = unit((g - bp) / (1f - bp))
    b = unit((b - bp) / (1f - bp))

    if (grade.brightness != 0f) {
        val gamma = 2f.pow(-grade.brightness * 0.7f)
        r = r.pow(gamma)
        g = g.pow(gamma)
        b = b.pow(gamma)
    }

    val delta = toneDelta(luma(r, g, b), grade.shadows, grade.highlights, grade.brilliance)
    r = unit(r + delta)
    g = unit(g + delta)
    b = unit(b + delta)

    val k = 1f + 0.5f * grade.contrast
    r = unit((r - 0.5f) * k + 0.5f)
    g = unit((g - 0.5f) * k + 0.5f)
    b = unit((b - 0.5f) * k + 0.5f)

    var l = luma(r, g, b)
    // Brilliance also brings back a little colour.
    val s = (1f + grade.saturation) * (1f + 0.08f * grade.brilliance)
    r = unit(l + (r - l) * s)
    g = unit(l + (g - l) * s)
    b = unit(l + (b - l) * s)

    // Vibrance moves muted colours most.
    l = luma(r, g, b)
    val chroma = max(r, max(g, b)) - min(r, min(g, b))
    val v = 1f + grade.vibrance * (1f - chroma) * 0.9f
    r = unit(l + (r - l) * v)
    g = unit(l + (g - l) * v)
    b = unit(l + (b - l) * v)

    if (grade.mono) {
        val grey = unit(r * grade.monoRed + g * grade.monoGreen + b * grade.monoBlue)
        r = grey
        g = grey
        b = grey
    }
    rgb[0] = r
    rgb[1] = g
    rgb[2] = b
    return rgb
}

/** The dials, then the filter blended in by its intensity. */
fun applyLook(rgb: FloatArray, adjust: Grade, filter: Grade, intensity: Float): FloatArray {
    val base = gradeColor(rgb.copyOf(), adjust)
    val looked = gradeColor(base.copyOf(), filter)
    val t = unit(intensity)
    return FloatArray(3) { base[it] + (looked[it] - base[it]) * t }
}

/**
 * Brightness multiplier of the vignette at ([u], [v]), each -1..1 across the cropped picture.
 */
fun vignetteGain(u: Float, v: Float, amount: Float): Float {
    val d = sqrt((u * u + v * v) / 2f)
    val x = unit((d - 0.3f) / 0.7f)
    return 1f - unit(amount) * 0.8f * (x * x * (3f - 2f * x))
}

/**
 * The shader's two "vignette axes": dot(axis, (x, y, 1)) of a source pixel gives its u (or v)
 * across the crop, so the vignette follows the crop through any rotate or flip.
 */
fun vignetteAxes(geometry: EditGeometry): Pair<FloatArray, FloatArray> {
    val m = geometry.sourceToOutput
    val rect = geometry.imageRect
    val hw = (rect.width / 2f).coerceAtLeast(1f)
    val hh = (rect.height / 2f).coerceAtLeast(1f)
    return floatArrayOf(m.a / hw, m.c / hw, (m.e - rect.centerX) / hw) to
        floatArrayOf(m.b / hh, m.d / hh, (m.f - rect.centerY) / hh)
}
