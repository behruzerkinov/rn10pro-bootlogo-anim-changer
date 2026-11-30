package dev.sweetlogostudio.app.ui.theme

import android.content.res.AssetManager
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

private val AllWeights = listOf(
    FontWeight.W100,
    FontWeight.W200,
    FontWeight.W300,
    FontWeight.W400,
    FontWeight.W500,
    FontWeight.W600,
    FontWeight.W700,
    FontWeight.W800,
    FontWeight.W900,
)

/**
 * Loaded from assets on purpose: for `Font(resId, variationSettings)` Compose applies the axes with
 * `Paint.fontVariationSettings`, which on HyperOS returns the regular system font for every weight.
 * Asset fonts are built with `Typeface.Builder`, which honours them.
 */
@OptIn(ExperimentalTextApi::class)
private fun variableFamily(assets: AssetManager, path: String): FontFamily =
    FontFamily(
        AllWeights.map { w ->
            Font(
                path = path,
                assetManager = assets,
                weight = w,
                variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)),
            )
        }
    )

/** Primary 9-grade Inter UI font family. */
fun interFontFamily(assets: AssetManager): FontFamily = variableFamily(assets, "fonts/inter.ttf")

/** Monospace Ubuntu Mono font family for terminal and log UIs. */
fun ubuntuMonoFontFamily(assets: AssetManager): FontFamily =
    variableFamily(assets, "fonts/ubuntu_mono.ttf")
