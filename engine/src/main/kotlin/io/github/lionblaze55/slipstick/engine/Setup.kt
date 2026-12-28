package io.github.lionblaze55.slipstick.engine

/** The calculation modes, in MODE menu order. */
enum class Mode(val label: String) {
    COMP("COMP"), CMPLX("CMPLX"), STAT("STAT"), BASE_N("BASE-N"),
    EQN("EQN"), MATRIX("MATRIX"), TABLE("TABLE"), VECTOR("VECTOR"),
}

enum class Base(val label: String, val radix: Int) {
    DEC("Dec", 10), HEX("Hex", 16), BIN("Bin", 2), OCT("Oct", 8);

    companion object {
        fun ofPrefix(t: Tok): Base? = when (t) {
            Tok.BD -> DEC
            Tok.BH -> HEX
            Tok.BB -> BIN
            Tok.BO -> OCT
            else -> null
        }
    }
}

enum class NumberStyle { FIX, SCI, NORM }

/** Everything the SETUP menu controls. */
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
    val frequency: Boolean = false,
    val decimalComma: Boolean = false,
    /** How dark the display ink is, 0 to 10. */
    val contrast: Int = 7,
)
