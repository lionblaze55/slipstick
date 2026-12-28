package io.github.lionblaze55.slipstick.engine

/** The physical keys, named after what is printed on them. */
enum class Key {
    SHIFT, ALPHA, UP, DOWN, LEFT, RIGHT, MODE, ON,
    CALC, INTEGRAL, INVERSE, LOG_BASE,
    FRACTION, ROOT, SQUARE, POWER, LOG, LN,
    NEGATE, DMS, HYP, SIN, COS, TAN,
    RCL, ENG, OPEN, CLOSE, S_D, M_PLUS,
    N7, N8, N9, DEL, AC,
    N4, N5, N6, TIMES, DIVIDE,
    N1, N2, N3, PLUS, MINUS,
    N0, POINT, EXP, ANS, EQUALS;

    /** The digit on a number key, or null. */
    val digit: Int? get() = if (name.length == 2 && name[0] == 'N' && name[1].isDigit()) name[1] - '0' else null
}

enum class Layer { PLAIN, SHIFT, ALPHA }

/** What each key types, for the keys that put something into the expression. */
internal object Typing {
    sealed interface Entry
    class Symbol(val t: Tok) : Entry
    class Template(val shape: Shape) : Entry

    val VARIABLE_KEYS = mapOf(
        Key.NEGATE to Tok.A, Key.DMS to Tok.B, Key.HYP to Tok.C, Key.SIN to Tok.D,
        Key.CLOSE to Tok.X, Key.S_D to Tok.Y, Key.M_PLUS to Tok.M,
    )

    private val HEX = mapOf(
        Key.NEGATE to Tok.HA, Key.DMS to Tok.HB, Key.HYP to Tok.HC, Key.SIN to Tok.HD, Key.COS to Tok.HE, Key.TAN to Tok.HF,
    )

    /** Keys that work the same way in every mode. */
    private val COMMON = mapOf(
        Key.OPEN to Tok.LP, Key.CLOSE to Tok.RP, Key.PLUS to Tok.ADD, Key.MINUS to Tok.SUB,
        Key.TIMES to Tok.MUL, Key.DIVIDE to Tok.DIV, Key.ANS to Tok.ANS,
    )

    private val PLAIN = mapOf(
        Key.POINT to Tok.DOT, Key.EXP to Tok.EXP, Key.INVERSE to Tok.INV, Key.SQUARE to Tok.SQ, Key.LOG to Tok.LOG, Key.LN to Tok.LN,
        Key.NEGATE to Tok.NEG, Key.DMS to Tok.DMS, Key.SIN to Tok.SIN, Key.COS to Tok.COS, Key.TAN to Tok.TAN,
    )

    private val SHIFTED = mapOf(
        Key.INVERSE to Tok.FACT, Key.SQUARE to Tok.CUBE, Key.NEGATE to Tok.ANGLE,
        Key.SIN to Tok.ASIN, Key.COS to Tok.ACOS, Key.TAN to Tok.ATAN, Key.OPEN to Tok.PCT, Key.CLOSE to Tok.COMMA,
        Key.TIMES to Tok.NPR, Key.DIVIDE to Tok.NCR, Key.PLUS to Tok.POL, Key.MINUS to Tok.REC,
        Key.N0 to Tok.RND, Key.POINT to Tok.RAN, Key.EXP to Tok.PI,
    )

    private val ALPHA = mapOf(Key.CALC to Tok.EQ, Key.INTEGRAL to Tok.COLON, Key.ENG to Tok.I, Key.EXP to Tok.E) + VARIABLE_KEYS

    /** Keys that differ between textbook format (a template) and line format (a function). */
    private val TEMPLATES = mapOf(
        Key.INTEGRAL to (Shape.INT to Tok.INTF), Key.LOG_BASE to (Shape.LOGB to Tok.LOG), Key.FRACTION to (Shape.FRAC to Tok.FRACBAR),
        Key.ROOT to (Shape.SQRT to Tok.SQRTF), Key.POWER to (Shape.POW to Tok.POWF),
    )
    private val SHIFTED_TEMPLATES = mapOf(
        Key.INTEGRAL to (Shape.DER to Tok.DERF), Key.LOG_BASE to (Shape.SUM to Tok.SUMF), Key.FRACTION to (Shape.MIXED to Tok.FRACBAR),
        Key.ROOT to (Shape.CBRT to Tok.CBRTF), Key.POWER to (Shape.ROOT to Tok.ROOTF), Key.LOG to (Shape.TENPOW to Tok.TENF),
        Key.LN to (Shape.EPOW to Tok.EPOWF), Key.HYP to (Shape.ABS to Tok.ABSF),
    )

    fun lookup(key: Key, layer: Layer, mode: Mode, textbook: Boolean): Entry? {
        key.digit?.let { if (layer == Layer.PLAIN) return Symbol(Tok.digit(it)) }
        if (layer == Layer.PLAIN) COMMON[key]?.let { return Symbol(it) }
        if (mode == Mode.BASE_N) {
            if (layer == Layer.PLAIN) HEX[key]?.let { return Symbol(it) }
            if (layer == Layer.ALPHA) VARIABLE_KEYS[key]?.let { return Symbol(it) }
            return null
        }
        if (layer != Layer.ALPHA) {
            (if (layer == Layer.PLAIN) TEMPLATES else SHIFTED_TEMPLATES)[key]?.let { (shape, tok) ->
                return if (textbook) Template(shape) else Symbol(tok)
            }
        }
        val t = when (layer) {
            Layer.PLAIN -> PLAIN[key]
            Layer.SHIFT -> SHIFTED[key]
            Layer.ALPHA -> ALPHA[key]
        } ?: return null
        if (mode != Mode.CMPLX && (t == Tok.I || t == Tok.ANGLE)) return null
        return Symbol(t)
    }

    /** Pressing one of these right after a result carries on from Ans. */
    fun continues(e: Entry): Boolean = when (e) {
        is Template -> e.shape == Shape.POW
        is Symbol -> continues(e.t)
    }

    fun continues(t: Tok) = t.kind == Kind.OP || t.kind == Kind.POSTFIX && t != Tok.FRACBAR && t != Tok.ROOTF
}
