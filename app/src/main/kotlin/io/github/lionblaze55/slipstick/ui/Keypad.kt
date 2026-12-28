package io.github.lionblaze55.slipstick.ui

import androidx.compose.ui.graphics.Color
import io.github.lionblaze55.slipstick.engine.Key

/** Where a key sits and how big it is, in the units of [Keypad]. */
class Spot(val key: Key, val x: Float, val y: Float, val w: Float, val h: Float)

enum class KeyStyle { ROUND, FUNCTION, NUMBER, CLEAR }

/** Which printed colour a legend uses. */
enum class Tint { SHIFT, ALPHA, BASE, COMPLEX, PLAIN }

/** One label printed above a key. [bracket] draws the little corner marks that tie it to a mode. */
class Mark(val tint: Tint, val bracket: Tint? = null, val art: Typesetter.(Float) -> Box)

/**
 * The key layout, measured from a photo of an fx-115ES.
 *
 * Positions are key centres on a sheet [WIDTH] by [HEIGHT] units. Function keys sit in six columns and number
 * keys in five wider ones; the top four keys curve around the direction pad.
 */
object Keypad {
    const val WIDTH = 734f
    const val HEIGHT = 1112f

    /** Centre and radius of the direction pad. */
    const val PAD_X = 367f
    const val PAD_Y = 126f
    const val PAD_R = 107f

    private val FUNCTION_X = floatArrayOf(60f, 183f, 305f, 428f, 551f, 674f)
    private val NUMBER_X = floatArrayOf(64f, 215.5f, 367f, 518.5f, 670f)

    val spots: List<Spot> = buildList {
        fun round(k: Key, x: Float, y: Float) = add(Spot(k, x, y, 100f, 66f))
        round(Key.SHIFT, 54f, 72f)
        round(Key.ALPHA, 175f, 86f)
        round(Key.MODE, 559f, 86f)
        round(Key.ON, 680f, 72f)

        fun functions(y: Float, vararg keys: Key?) = keys.forEachIndexed { i, k -> if (k != null) add(Spot(k, FUNCTION_X[i], y, 101f, 61f)) }
        functions(207f, Key.CALC, Key.INTEGRAL, null, null, Key.INVERSE, Key.LOG_BASE)
        functions(311f, Key.FRACTION, Key.ROOT, Key.SQUARE, Key.POWER, Key.LOG, Key.LN)
        functions(415f, Key.NEGATE, Key.DMS, Key.HYP, Key.SIN, Key.COS, Key.TAN)
        functions(519f, Key.RCL, Key.ENG, Key.OPEN, Key.CLOSE, Key.S_D, Key.M_PLUS)

        fun numbers(y: Float, vararg keys: Key) = keys.forEachIndexed { i, k -> add(Spot(k, NUMBER_X[i], y, 128f, 87f)) }
        numbers(645f, Key.N7, Key.N8, Key.N9, Key.DEL, Key.AC)
        numbers(785f, Key.N4, Key.N5, Key.N6, Key.TIMES, Key.DIVIDE)
        numbers(925f, Key.N1, Key.N2, Key.N3, Key.PLUS, Key.MINUS)
        numbers(1065f, Key.N0, Key.POINT, Key.EXP, Key.ANS, Key.EQUALS)
    }

    fun style(k: Key) = when (k) {
        Key.SHIFT, Key.ALPHA, Key.MODE, Key.ON -> KeyStyle.ROUND
        Key.DEL, Key.AC -> KeyStyle.CLEAR
        else -> if (k >= Key.N7) KeyStyle.NUMBER else KeyStyle.FUNCTION
    }

    /** What is printed on the key itself. */
    fun face(k: Key): (Typesetter.(Float) -> Box)? = when (k) {
        Key.SHIFT, Key.ALPHA, Key.MODE, Key.ON, Key.UP, Key.DOWN, Key.LEFT, Key.RIGHT -> null
        Key.CALC -> { s -> text("CALC", s * 0.9f) }
        Key.INTEGRAL -> { s ->
            integral(square(s * 0.52f, false), square(s * 0.52f, false), square(s * 0.8f, true, 0.7f, 0.38f), s * 0.7f)
        }
        Key.INVERSE -> { s -> beside(italic("x", s * 1.15f), shifted(text("−1", s * 0.68f), -s * 0.42f)) }
        Key.LOG_BASE -> { s -> beside(text("log", s * 0.92f), shifted(square(s * 0.62f, true, 0.5f, 0.5f), s * 0.06f), square(s, false, 0.36f, 0.66f)) }
        Key.FRACTION -> { s -> fraction(square(s * 0.8f, true, 0.66f, 0.42f), square(s * 0.8f, false, 0.66f, 0.46f), s) }
        Key.ROOT -> { s -> root(square(s, true, 0.42f, 0.46f), s) }
        Key.SQUARE -> { s -> beside(italic("x", s * 1.15f), shifted(text("2", s * 0.7f), -s * 0.4f)) }
        Key.POWER -> { s -> beside(italic("x", s * 1.15f), shifted(square(s * 0.72f, false, 0.56f, 0.56f), -s * 0.4f)) }
        Key.LOG -> { s -> text("log", s) }
        Key.LN -> { s -> text("ln", s) }
        Key.NEGATE -> { s -> text("(−)", s) }
        Key.DMS -> { s -> text("° ′ ″", s * 1.1f).let { shifted(it, s * 0.1f) } }
        Key.HYP -> { s -> text("hyp", s) }
        Key.SIN -> { s -> text("sin", s) }
        Key.COS -> { s -> text("cos", s) }
        Key.TAN -> { s -> text("tan", s) }
        Key.RCL -> { s -> text("RCL", s * 0.92f) }
        Key.ENG -> { s -> text("ENG", s * 0.92f) }
        Key.OPEN -> { s -> text("(", s * 1.05f) }
        Key.CLOSE -> { s -> text(")", s * 1.05f) }
        Key.S_D -> { s -> text("S⇔D", s * 0.88f) }
        Key.M_PLUS -> { s -> text("M+", s) }
        Key.DEL -> { s -> text("DEL", s * 0.8f) }
        Key.AC -> { s -> text("AC", s * 0.84f) }
        Key.TIMES -> { s -> text("×", s * 1.2f) }
        Key.DIVIDE -> { s -> text("÷", s * 1.2f) }
        Key.PLUS -> { s -> text("+", s * 1.2f) }
        Key.MINUS -> { s -> text("−", s * 1.2f) }
        Key.POINT -> { s -> text("•", s * 0.9f) }
        Key.EXP -> { s -> beside(text("×10", s * 0.76f), shifted(italic("x", s * 0.6f), -s * 0.38f)) }
        Key.ANS -> { s -> text("Ans", s * 0.8f) }
        Key.EQUALS -> { s -> text("=", s * 1.2f) }
        else -> { s -> text(k.digit.toString(), s * 1.08f) }
    }

    private fun shift(art: Typesetter.(Float) -> Box) = Mark(Tint.SHIFT, null, art)
    private fun shift(s: String) = Mark(Tint.SHIFT) { text(s, it) }
    private fun alpha(s: String) = Mark(Tint.ALPHA) { text(s, it) }
    /** A letter that is also a hex digit: red like the other variables, inside green corner marks. */
    private fun hexLetter(s: String) = Mark(Tint.ALPHA, Tint.BASE) { text(s, it) }
    private fun base(s: String) = Mark(Tint.BASE) { text(s, it) }
    private fun menu(s: String, bracket: Tint = Tint.PLAIN) = Mark(Tint.SHIFT, bracket) { text(s, it) }

    /** What is printed above the key, left to right. */
    fun marks(k: Key): List<Mark> = when (k) {
        Key.SHIFT -> listOf(shift("SHIFT"))
        Key.ALPHA -> listOf(alpha("ALPHA"))
        Key.MODE -> listOf(Mark(Tint.PLAIN) { text("MODE", it) }, shift("SETUP"))
        Key.ON -> listOf(Mark(Tint.PLAIN) { text("ON", it) })
        Key.CALC -> listOf(shift("SOLVE"), alpha("="))
        Key.INTEGRAL -> listOf(
            shift { s -> beside(fraction(text("d", s * 0.74f), beside(text("d", s * 0.74f), italic("x", s * 0.74f)), s * 0.9f), square(s * 0.9f, true, 0.5f, 0.4f)) },
            alpha(":"),
        )
        Key.INVERSE -> listOf(shift { s -> beside(italic("x", s * 1.1f), text("!", s * 1.1f)) })
        Key.LOG_BASE -> listOf(shift { s -> sigma(square(s * 0.64f, false, 0.7f, 0.36f), square(s * 0.64f, false, 0.7f, 0.36f), square(s, true, 0.56f, 0.42f), s * 0.8f) })
        Key.FRACTION -> listOf(shift { s -> beside(square(s, true, 0.5f, 0.44f), fraction(square(s * 0.74f, false, 0.8f, 0.4f), square(s * 0.74f, false, 0.8f, 0.4f), s * 0.86f)) })
        Key.ROOT -> listOf(shift { s -> root(square(s * 1.1f, true, 0.44f, 0.42f), s * 1.1f, text("3", s * 0.74f)) })
        Key.SQUARE -> listOf(shift { s -> beside(italic("x", s * 1.1f), shifted(text("3", s * 0.7f), -s * 0.4f)) }, base("DEC"))
        Key.POWER -> listOf(shift { s -> root(square(s * 1.08f, false, 0.42f, 0.44f), s * 1.08f, square(s * 0.68f, true, 0.6f, 0.6f)) }, base("HEX"))
        Key.LOG -> listOf(shift { s -> beside(text("10", s), shifted(square(s * 0.7f, true, 0.56f, 0.56f), -s * 0.4f)) }, base("BIN"))
        Key.LN -> listOf(shift { s -> beside(italic("e", s * 1.1f), shifted(square(s * 0.7f, true, 0.56f, 0.56f), -s * 0.4f)) }, base("OCT"))
        Key.NEGATE -> listOf(Mark(Tint.SHIFT, Tint.COMPLEX) { text("∠", it) }, hexLetter("A"))
        Key.DMS -> listOf(shift("←"), hexLetter("B"))
        Key.HYP -> listOf(shift("Abs"), hexLetter("C"))
        Key.SIN -> listOf(inverse("sin"), hexLetter("D"))
        Key.COS -> listOf(inverse("cos"), base("E"))
        Key.TAN -> listOf(inverse("tan"), base("F"))
        Key.RCL -> listOf(shift("STO"))
        Key.ENG -> listOf(shift("←"), Mark(Tint.COMPLEX) { italic("i", it * 1.1f) })
        Key.OPEN -> listOf(shift("%"))
        Key.CLOSE -> listOf(shift { s -> shifted(text(",", s * 1.5f), -s * 0.2f) }, alpha("X"))
        Key.S_D -> listOf(
            shift { s ->
                fun f(a: String, b: String) = fraction(text(a, s * 0.72f), text(b, s * 0.72f), s * 0.76f)
                beside(text("a", s * 0.9f), f("b", "c"), text("⇔", s * 0.8f), f("d", "c"))
            },
            alpha("Y"),
        )
        Key.M_PLUS -> listOf(shift("M−"), alpha("M"))
        Key.N7 -> listOf(shift("CONST"))
        Key.N8 -> listOf(shift("CONV"))
        Key.N9 -> listOf(shift("CLR"))
        Key.DEL -> listOf(shift("INS"))
        Key.AC -> listOf(shift("OFF"))
        Key.N4 -> listOf(menu("MATRIX"))
        Key.N5 -> listOf(menu("VECTOR"))
        Key.TIMES -> listOf(shift { s -> beside(italic("n", s), text("P", s), italic("r", s)) })
        Key.DIVIDE -> listOf(shift { s -> beside(italic("n", s), text("C", s), italic("r", s)) })
        Key.N1 -> listOf(menu("STAT"))
        Key.N2 -> listOf(menu("CMPLX", Tint.COMPLEX))
        Key.N3 -> listOf(menu("BASE", Tint.BASE))
        Key.PLUS -> listOf(shift("Pol"))
        Key.MINUS -> listOf(shift("Rec"))
        Key.N0 -> listOf(shift("Rnd"))
        Key.POINT -> listOf(shift("Ran#"))
        Key.EXP -> listOf(shift { s -> italic("π", s * 1.15f) }, Mark(Tint.ALPHA) { italic("e", it * 1.15f) })
        Key.ANS -> listOf(shift("DRG▸"))
        else -> emptyList()
    }

    private fun inverse(name: String) = shift { s -> beside(text(name, s), shifted(text("−1", s * 0.66f), -s * 0.36f)) }

    /** Spoken names for screen readers. */
    fun spoken(k: Key): String = SPOKEN[k] ?: k.digit?.toString() ?: k.name.lowercase()

    private val SPOKEN = mapOf(
        Key.UP to "Up", Key.DOWN to "Down", Key.LEFT to "Left", Key.RIGHT to "Right", Key.CALC to "Calc, shift solve",
        Key.INTEGRAL to "Integral, shift derivative", Key.INVERSE to "Reciprocal, shift factorial", Key.LOG_BASE to "Log with base, shift sum",
        Key.FRACTION to "Fraction, shift mixed fraction", Key.ROOT to "Square root, shift cube root", Key.SQUARE to "Squared, shift cubed",
        Key.POWER to "Power, shift root", Key.LOG to "Log, shift ten to the power", Key.LN to "Natural log, shift e to the power",
        Key.NEGATE to "Negative, alpha A", Key.DMS to "Degrees minutes seconds, alpha B", Key.HYP to "Hyperbolic, shift absolute value, alpha C",
        Key.SIN to "Sine, shift inverse sine, alpha D", Key.COS to "Cosine, shift inverse cosine", Key.TAN to "Tangent, shift inverse tangent",
        Key.RCL to "Recall, shift store", Key.ENG to "Engineering notation, alpha i", Key.OPEN to "Open bracket, shift percent",
        Key.CLOSE to "Close bracket, shift comma, alpha X", Key.S_D to "Switch between fraction and decimal, alpha Y",
        Key.M_PLUS to "Memory plus, shift memory minus, alpha M", Key.TIMES to "Times, shift permutations", Key.DIVIDE to "Divide, shift combinations",
        Key.PLUS to "Plus, shift Pol", Key.MINUS to "Minus, shift Rec", Key.POINT to "Point, shift random number",
        Key.EXP to "Times ten to the power, shift pi, alpha e", Key.ANS to "Answer", Key.EQUALS to "Equals", Key.DEL to "Delete, shift insert",
        Key.AC to "All clear, shift off", Key.MODE to "Mode, shift setup",
    )
}

/** Colours for one theme. */
class Palette(
    val body: Color, val bodyEdge: Color, val function: Color, val number: Color, val clear: Color, val round: Color,
    val onFunction: Color, val onNumber: Color, val onClear: Color,
    val shift: Color, val alpha: Color, val base: Color, val complex: Color, val plain: Color,
    val screen: Color, val ink: Color, val dark: Boolean,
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
            shift = Color(0xFF6E4712), alpha = Color(0xFF9C1C30), base = Color(0xFF17574A), complex = Color(0xFF5A4392), plain = Color(0xFF232321),
            screen = Color(0xFFBEC4A6), ink = Color(0xFF15170F), dark = false,
        )

        /** The same keys on a charcoal body, with the display lit up instead of printed. */
        val Dark = Palette(
            body = Color(0xFF232426), bodyEdge = Color(0xFF17181A), function = Color(0xFF45474B), number = Color(0xFF333538),
            clear = Color(0xFF8E2737), round = Color(0xFF38393D),
            onFunction = Color(0xFFF2F1EE), onNumber = Color(0xFFFFFFFF), onClear = Color(0xFFFFFFFF),
            shift = Color(0xFFDDAE66), alpha = Color(0xFFF0808C), base = Color(0xFF6CC5AC), complex = Color(0xFFB7A2EA), plain = Color(0xFFC9C7C2),
            screen = Color(0xFF10120C), ink = Color(0xFFD9E0BE), dark = true,
        )
    }
}
