package dev.sweetlogostudio.app.ui.theme

import androidx.annotation.FontRes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.sweetlogostudio.app.R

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

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(@FontRes resId: Int): FontFamily =
    FontFamily(
        AllWeights.map { w ->
            Font(
                resId = resId,
                weight = w,
                variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)),
            )
        }
    )

/** Primary 9-grade Inter UI font family. */
val InterFontFamily: FontFamily by lazy { variableFamily(R.font.inter) }

/** Monospace Ubuntu Mono font family for terminal and log UIs. */
val UbuntuMonoFontFamily: FontFamily by lazy { variableFamily(R.font.ubuntu_mono) }
