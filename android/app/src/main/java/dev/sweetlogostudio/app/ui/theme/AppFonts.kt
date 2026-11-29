package dev.sweetlogostudio.app.ui.theme

import androidx.annotation.FontRes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.sweetlogostudio.app.R
import dev.sweetlogostudio.app.data.model.FontChoice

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

private val InterFamily: FontFamily by lazy { variableFamily(R.font.inter) }
private val JetBrainsSansFamily: FontFamily by lazy { variableFamily(R.font.jetbrains_sans) }
private val OpenSansFamily: FontFamily by lazy { variableFamily(R.font.open_sans) }
private val GoogleSansFamily: FontFamily by lazy { variableFamily(R.font.google_sans) }
private val RobotoFamily: FontFamily by lazy { variableFamily(R.font.roboto) }
private val RobotoCondensedFamily: FontFamily by lazy { variableFamily(R.font.roboto_condensed) }
private val UbuntuSansFamily: FontFamily by lazy { variableFamily(R.font.ubuntu_sans) }

private val PoppinsFamily: FontFamily by lazy {
    FontFamily(
        Font(R.font.poppins_thin, FontWeight.W100),
        Font(R.font.poppins_extralight, FontWeight.W200),
        Font(R.font.poppins_light, FontWeight.W300),
        Font(R.font.poppins_regular, FontWeight.W400),
        Font(R.font.poppins_medium, FontWeight.W500),
        Font(R.font.poppins_semibold, FontWeight.W600),
        Font(R.font.poppins_bold, FontWeight.W700),
        Font(R.font.poppins_extrabold, FontWeight.W800),
        Font(R.font.poppins_black, FontWeight.W900),
    )
}

private val HarmonyOsSansFamily: FontFamily by lazy {
    FontFamily(
        Font(R.font.harmonyos_sans_thin, FontWeight.W100),
        Font(R.font.harmonyos_sans_light, FontWeight.W200),
        Font(R.font.harmonyos_sans_light, FontWeight.W300),
        Font(R.font.harmonyos_sans_regular, FontWeight.W400),
        Font(R.font.harmonyos_sans_medium, FontWeight.W500),
        Font(R.font.harmonyos_sans_bold, FontWeight.W600),
        Font(R.font.harmonyos_sans_bold, FontWeight.W700),
        Font(R.font.harmonyos_sans_black, FontWeight.W800),
        Font(R.font.harmonyos_sans_black, FontWeight.W900),
    )
}

/** Monospace font used across log and terminal UIs. */
val UbuntuMonoFontFamily: FontFamily by lazy { variableFamily(R.font.ubuntu_mono) }

/** Resolves the 9-grade [FontFamily] for [choice]. */
fun fontFamilyFor(choice: FontChoice): FontFamily = when (choice) {
    FontChoice.Inter -> InterFamily
    FontChoice.JetBrainsSans -> JetBrainsSansFamily
    FontChoice.OpenSans -> OpenSansFamily
    FontChoice.HarmonyOsSans -> HarmonyOsSansFamily
    FontChoice.GoogleSans -> GoogleSansFamily
    FontChoice.Poppins -> PoppinsFamily
    FontChoice.Roboto -> RobotoFamily
    FontChoice.RobotoCondensed -> RobotoCondensedFamily
    FontChoice.UbuntuSans -> UbuntuSansFamily
}
