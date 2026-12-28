package io.github.lionblaze55.slipstick.ui

import androidx.compose.ui.graphics.Color

/*
 * All colours of the keypad and the display. Change them here and nowhere else.
 *
 * To add a theme: add a Palette below, add an entry to Theme in Settings.kt, and choose between them in
 * MainActivity. The wiki page "Adding things" has the steps.
 */

/** Which colour a label above a key is printed in. */
enum class Tint {
    /** Needs SHIFT. */
    SHIFT,
    /** Needs ALPHA. */
    ALPHA,
    /** Only for BASE-N mode. */
    BASE,
    /** Only for CMPLX mode. */
    COMPLEX,
    /** The colour of MODE and ON. */
    PLAIN,
}

/**
 * Colours for one theme. A name starting with "on" is the text on top of that colour.
 *
 * @param body the calculator's body, shading into [bodyEdge] at the bottom
 * @param function the small dark keys in the upper half
 * @param number the big keys in the lower half
 * @param clear DEL and AC
 * @param round SHIFT, ALPHA, MODE, ON and the direction pad
 * @param shift the labels above the keys, one colour for each [Tint]
 * @param screen the background of the display
 * @param ink everything drawn on the display. The contrast setting makes it lighter
 * @param dark true if the theme is dark, for the shadows, the status bar and the settings
 */
class Palette(
    val body: Color, val bodyEdge: Color,
    val function: Color, val number: Color, val clear: Color, val round: Color,
    val onFunction: Color, val onNumber: Color, val onClear: Color,
    val shift: Color, val alpha: Color, val base: Color, val complex: Color, val plain: Color,
    val screen: Color, val ink: Color,
    val dark: Boolean,
) {
    fun of(t: Tint) = when (t) {
        Tint.SHIFT -> shift
        Tint.ALPHA -> alpha
        Tint.BASE -> base
        Tint.COMPLEX -> complex
        Tint.PLAIN -> plain
    }

    companion object {
        /** Warm silver body with dark keys, the default. */
        val Silver = Palette(
            body = Color(0xFFD3D1CC), bodyEdge = Color(0xFFBDBAB4), function = Color(0xFF4B4D50), number = Color(0xFF1D1E20),
            clear = Color(0xFF84202F), round = Color(0xFF2C2D31),
            onFunction = Color(0xFFF7F6F3), onNumber = Color(0xFFF7F6F3), onClear = Color(0xFFF7F6F3),
            shift = Color(0xFF6E4712), alpha = Color(0xFF9C1C30), base = Color(0xFF17574A), complex = Color(0xFF5A4392),
            plain = Color(0xFF232321),
            screen = Color(0xFFBEC4A6), ink = Color(0xFF15170F), dark = false,
        )

        /** The same keys on a charcoal body, with the display lit up instead of printed. */
        val Dark = Palette(
            body = Color(0xFF232426), bodyEdge = Color(0xFF17181A), function = Color(0xFF45474B), number = Color(0xFF333538),
            clear = Color(0xFF8E2737), round = Color(0xFF38393D),
            onFunction = Color(0xFFF2F1EE), onNumber = Color(0xFFFFFFFF), onClear = Color(0xFFFFFFFF),
            shift = Color(0xFFDDAE66), alpha = Color(0xFFF0808C), base = Color(0xFF6CC5AC), complex = Color(0xFFB7A2EA),
            plain = Color(0xFFC9C7C2),
            screen = Color(0xFF10120C), ink = Color(0xFFD9E0BE), dark = true,
        )
    }
}
