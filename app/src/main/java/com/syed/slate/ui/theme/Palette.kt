package com.syed.slate.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Where in the app we are: each scope paints with its own colours. */
enum class Scope { SHELL, GENERAL, ICT }

/**
 * One scope's full set of colours, light and dark. The Material scheme is derived from it, and the semantic
 * colours (ok/bad/warn/info/imp) are exposed separately for the Nailed / Important / Weak markers.
 */
@Immutable
class Palette(
    val bg: Color, val surface: Color, val elevated: Color,
    val text: Color, val text2: Color, val text3: Color,
    val primary: Color, val onPrimary: Color, val primaryContainer: Color, val onPrimaryContainer: Color,
    val outline: Color,
    val ok: Color, val bad: Color, val warn: Color, val info: Color, val imp: Color,
    /** The Nailed marker. Green (= ok) everywhere except General, whose Mint Pine theme is itself green (gold there). */
    val nail: Color = ok,
    /** Calmer topic colours in dark mode (General's Mint Pine: the user found the greens loud at night). */
    val softTopics: Boolean = false,
)

/** True for the dark variants (their backgrounds are near-black). */
val Palette.isDark: Boolean get() = bg.luminance() < .5f

private fun c(hex: Long) = Color(0xFF000000 or hex)

object Palettes {
    // Text colours are pushed toward the extremes (near-black on light, near-white on dark) so letters stand out as they do on the
    // web; the secondary/tertiary steps keep their order but are one notch stronger.
    // ── Slate shell: rust ────────────────────────────────────────────────
    val shellLight = Palette(
        bg = c(0xF5EFE8), surface = c(0xFDFAF6), elevated = c(0xEFE6DC),
        text = c(0x150E0A), text2 = c(0x3A2D24), text3 = c(0x65564A),
        primary = c(0xB7410E), onPrimary = c(0xFFF4EC), primaryContainer = c(0xF6DDD0), onPrimaryContainer = c(0x5A1F05),
        outline = c(0xD9CCBF),
        ok = c(0x4F8A5B), bad = c(0xC1553F), warn = c(0xB8691E), info = c(0x3F7A8C), imp = c(0x7657A6),
    )
    val shellDark = Palette(
        bg = c(0x17120F), surface = c(0x221B16), elevated = c(0x2C241E),
        text = c(0xFFFBF5), text2 = c(0xE8DFD3), text3 = c(0xBFB09F),
        primary = c(0xE27D4F), onPrimary = c(0x2A1005), primaryContainer = c(0x6E2A0A), onPrimaryContainer = c(0xFFDCC8),
        outline = c(0x3D332B),
        ok = c(0x86C08F), bad = c(0xE38C74), warn = c(0xEDA15C), info = c(0x7FB6C6), imp = c(0xB39DE6),
    )

    // ── General module: Mint Pine (2026-12-10), from general-quiz ──────────
    // The theme is green, so Nailed is gold here (nail) to stay apart from it; correct answers keep the green ok.
    val generalLight = Palette(
        bg = c(0xDDE6E1), surface = c(0xFAFCFB), elevated = c(0xE7EEEA),
        text = c(0x050D09), text2 = c(0x23332B), text3 = c(0x4B5E54),
        primary = c(0x2C7B5A), onPrimary = c(0xFFFFFF), primaryContainer = c(0xCFE6DA), onPrimaryContainer = c(0x123828),
        outline = c(0xC6D4CC),
        ok = c(0x4F8A5B), bad = c(0xC1553F), warn = c(0xB8691E), info = c(0x3F7A8C), imp = c(0x7657A6), nail = c(0xB07D12),
    )
    val generalDark = Palette(
        bg = c(0x0A100D), surface = c(0x121A16), elevated = c(0x1B2520),
        text = c(0xFFFFFF), text2 = c(0xE6EDE9), text3 = c(0xB4C4BB),
        primary = c(0x86BBA1), onPrimary = c(0x0C2419), primaryContainer = c(0x1F4B37), onPrimaryContainer = c(0xCFEFDF),
        outline = c(0x26332C),
        ok = c(0x86C08F), bad = c(0xE38C74), warn = c(0xEDA15C), info = c(0x7FB6C6), imp = c(0xB39DE6), nail = c(0xE6B54A),
        softTopics = true,
    )

    // ── ICT module: blue, from ict-quiz ──────────────────────────────────
    val ictLight = Palette(
        bg = c(0xDCE4EA), surface = c(0xFBFCFD), elevated = c(0xE6EDF1),
        text = c(0x050B10), text2 = c(0x22323C), text3 = c(0x4B5E6C),
        primary = c(0x2E7599), onPrimary = c(0xF4FAFD), primaryContainer = c(0xCFE3EE), onPrimaryContainer = c(0x123448),
        outline = c(0xC3CFD7),
        ok = c(0x3B8A67), bad = c(0xC0564A), warn = c(0xB7802A), info = c(0x2E7599), imp = c(0x7657A6),
    )
    val ictDark = Palette(
        bg = c(0x0A0F13), surface = c(0x121A21), elevated = c(0x1B252E),
        text = c(0xFFFFFF), text2 = c(0xE6EDF1), text3 = c(0xB4C2CC),
        primary = c(0x82C3E0), onPrimary = c(0x0F2A38), primaryContainer = c(0x1F4B63), onPrimaryContainer = c(0xD2EAF5),
        outline = c(0x26333D),
        ok = c(0x6CBF96), bad = c(0xE08576), warn = c(0xE3B566), info = c(0x6FB3D2), imp = c(0xB39DE6),
    )

    fun of(scope: Scope, dark: Boolean) = when (scope) {
        Scope.SHELL -> if (dark) shellDark else shellLight
        Scope.GENERAL -> if (dark) generalDark else generalLight
        Scope.ICT -> if (dark) ictDark else ictLight
    }
}

/** The active palette, for colours Material has no slot for (Nailed green, Important purple, Weak amber…). */
val LocalPalette = staticCompositionLocalOf { Palettes.shellLight }

/** Highlight marker colours, shared by both modules (they match the web apps). */
@Immutable
/** [ink]: the text colour on the fill (dark mode only: solid fills take dark ink, like a real highlighter). */
class HighlightColors(val fill: Color, val edge: Color, val ink: Color? = null)

object Highlights {
    private fun rgba(hex: Long, a: Float) = Color(0xFF000000 or hex).copy(alpha = a)
    fun light(name: String) = when (name) {
        "mint" -> HighlightColors(rgba(0x3BA078, .34f), c(0x3B8A67))
        "amber" -> HighlightColors(rgba(0xE8AA32, .46f), c(0xB7802A))
        "rose" -> HighlightColors(rgba(0xD65C80, .30f), c(0xB8506E))
        else -> HighlightColors(rgba(0x805EBE, .28f), c(0x7657A6))
    }
    // Dark mode (2026-12-10): solid, bright-ish fills with dark ink, like a highlighter pen — a translucent pastel under
    // near-white text came out muddy and blurred on the dark ground. Same colours as the web's dark --hl-*.
    fun dark(name: String) = when (name) {
        "mint" -> HighlightColors(c(0x8FD0AA), c(0x2E7A52), c(0x101411))
        "amber" -> HighlightColors(c(0xF0C76A), c(0xA8760F), c(0x101411))
        "rose" -> HighlightColors(c(0xEFA3B6), c(0xB14A66), c(0x101411))
        else -> HighlightColors(c(0xC2B0F0), c(0x6A4FB0), c(0x101411))
    }
}
