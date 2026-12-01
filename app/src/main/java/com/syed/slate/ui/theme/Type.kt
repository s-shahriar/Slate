package com.syed.slate.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.syed.slate.R

/**
 * Noto Sans for every Latin letter, titles and reading text alike (the user's pick, 2026-12-01, after bit2exabyte.com).
 * It is the Latin half of the Noto family, so the system's Noto Sans Bengali — Android's Bangla fallback — matches it in
 * height, stroke and weight, and mixed Bangla/English lines read as one font. Bundled subset (Latin, Greek, symbols) so
 * the app looks the same offline.
 */
val NotoSans = FontFamily(
    Font(R.font.noto_sans_regular, FontWeight.Normal),
    Font(R.font.noto_sans_medium, FontWeight.Medium),
    Font(R.font.noto_sans_semibold, FontWeight.SemiBold),
    Font(R.font.noto_sans_bold, FontWeight.Bold),
)

/** Code and ASCII diagrams. Covers box-drawing and block characters; Bangla falls back to the system font. */
val Mono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
)

private fun s(weight: FontWeight, size: Number, line: Int, tracking: Double = 0.0, family: FontFamily = NotoSans) = TextStyle(
    fontFamily = family, fontWeight = weight, fontSize = size.toFloat().sp, lineHeight = line.sp, letterSpacing = tracking.sp,
)

val SlateType = Typography(
    displaySmall = s(FontWeight.Bold, 34, 40, -0.6),
    headlineLarge = s(FontWeight.Bold, 28, 34, -0.4),
    headlineMedium = s(FontWeight.Bold, 24, 30, -0.3),
    headlineSmall = s(FontWeight.SemiBold, 20, 26, -0.2),
    titleLarge = s(FontWeight.SemiBold, 18, 24, -0.1),
    titleMedium = s(FontWeight.SemiBold, 16, 22),
    titleSmall = s(FontWeight.Medium, 14, 20),
    // Reading text: Noto Sans with normal tracking, like the web's --font-body: question ~1.06rem/1.7,
    // points ~0.98rem/1.85. Never negative letter-spacing on body copy. Medium weight: Regular reads thin on a phone
    // next to the web (especially the system's Bangla fallback), and legibility beats lightness here.
    bodyLarge = s(FontWeight.Medium, 17, 30, 0.0, NotoSans),
    bodyMedium = s(FontWeight.Medium, 16, 29, 0.0, NotoSans),
    bodySmall = s(FontWeight.Normal, 13, 21, 0.0, NotoSans),
    labelLarge = s(FontWeight.SemiBold, 14, 18, 0.0, NotoSans),
    labelMedium = s(FontWeight.Medium, 12, 16, 0.2, NotoSans),
    labelSmall = s(FontWeight.Medium, 11, 14, 0.3, NotoSans),
)
