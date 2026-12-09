package com.droidnova.notificationhistory.presentation.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.droidnova.notificationhistory.R

// Nunito everywhere, like Clipboard History: round and friendly; titles heavy, body text medium.
// Bundled in res/font as one variable font (every weight in one file), not downloaded, so it works
// without Google Play services. Scripts Nunito lacks (Arabic, Hindi, ...) fall back to the platform font.
@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: FontWeight) = Font(
    resId = R.font.nunito,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val DisplayFontFamily = FontFamily(
    nunito(FontWeight.Normal),
    nunito(FontWeight.Medium),
    nunito(FontWeight.SemiBold),
    nunito(FontWeight.Bold),
    nunito(FontWeight.ExtraBold),
    nunito(FontWeight.Black),
)

/** Big headings (History's title and day headings): the same Nunito, kept as its own name for callers. */
val SerifFontFamily = DisplayFontFamily

private val base = Typography()

private fun TextStyle.nunito(weight: FontWeight) = copy(fontFamily = DisplayFontFamily, fontWeight = weight)

val AppTypography = Typography(
    displayLarge = base.displayLarge.nunito(FontWeight.ExtraBold),
    displayMedium = base.displayMedium.nunito(FontWeight.ExtraBold),
    displaySmall = base.displaySmall.nunito(FontWeight.ExtraBold),
    headlineLarge = base.headlineLarge.nunito(FontWeight.Black),
    headlineMedium = base.headlineMedium.nunito(FontWeight.Black),
    headlineSmall = base.headlineSmall.nunito(FontWeight.ExtraBold),
    titleLarge = base.titleLarge.nunito(FontWeight.ExtraBold),
    titleMedium = base.titleMedium.nunito(FontWeight.ExtraBold),
    titleSmall = base.titleSmall.nunito(FontWeight.Bold),
    bodyLarge = base.bodyLarge.nunito(FontWeight.Medium),
    bodyMedium = base.bodyMedium.nunito(FontWeight.Medium),
    bodySmall = base.bodySmall.nunito(FontWeight.Medium),
    labelLarge = base.labelLarge.nunito(FontWeight.ExtraBold),
    labelMedium = base.labelMedium.nunito(FontWeight.Bold),
    labelSmall = base.labelSmall.nunito(FontWeight.Bold),
)
