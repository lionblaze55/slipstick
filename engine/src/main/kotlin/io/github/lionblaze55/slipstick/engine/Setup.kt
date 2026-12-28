package io.github.lionblaze55.slipstick.engine

/** The calculation modes, in MODE menu order. */
enum class Mode(val label: String) {
    COMP("COMP"), CMPLX("CMPLX"), STAT("STAT"), BASE_N("BASE-N"),
    EQN("EQN"), MATRIX("MATRIX"), TABLE("TABLE"), VECTOR("VECTOR"),
}

/** Number bases of BASE-N mode. */
enum class Base(val label: String, val radix: Int) {
    DEC("Dec", 10), HEX("Hex", 16), BIN("Bin", 2), OCT("Oct", 8);

    companion object {
        /** The base that a d, h, b or o in front of a number stands for. */
        fun ofPrefix(t: Token): Base? = when (t) {
            Token.BD -> DEC
            Token.BH -> HEX
            Token.BB -> BIN
            Token.BO -> OCT
            else -> null
        }
    }
}

/** Fixed decimal places, scientific notation, or as many digits as needed. */
enum class NumberStyle { FIX, SCI, NORM }

/**
 * Everything the SETUP menu controls. It never changes: a menu entry makes a copy with one thing different.
 *
 * A new setting needs four things: a line here with a default, an entry in setupMenu() in Menus.kt, a place
 * in saveState() and restoreState() in Saving.kt, and something that uses it.
 */
data class Setup(
    /** Textbook format (MthIO) when true, line format (LineIO) when false. */
    val textbook: Boolean = true,
    val angle: Angle = Angle.DEG,
    val style: NumberStyle = NumberStyle.NORM,
    /** Decimal places for FIX, significant digits for SCI (0 means 10), 1 or 2 for NORM. */
    val digits: Int = 1,
    /** Show fractions above 1 as mixed numbers (a b/c) instead of d/c. */
    val mixedFractions: Boolean = false,
    /** Show complex results as r∠θ instead of a+bi. */
    val polar: Boolean = false,
    /** Show the FREQ column in STAT. */
    val frequency: Boolean = false,
    /** Write 1,5 instead of 1.5. */
    val decimalComma: Boolean = false,
    /** How dark the display ink is, 0 to 10. */
    val contrast: Int = 7,
)
