package io.github.lionblaze55.slipstick.engine

/**
 * The physical keys, named after what is printed on them.
 *
 * They are in the order they have on the calculator, and that order is used: everything from N7 on is one
 * of the big number keys. So a new key goes where it belongs, not simply at the end.
 */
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

/** Whether a key was pressed by itself, after SHIFT or after ALPHA. */
enum class Layer { PLAIN, SHIFT, ALPHA }

/**
 * What each key types, for the keys that put something into the expression.
 *
 * To change what a key types, change its line in the right table below. Keys that do something instead,
 * such as = or MODE, are in [Calculator.command], which looks first.
 */
internal object Typing {
    /** What a key types: a single symbol, or a template with boxes to fill in. */
    sealed interface Entry
    class SymbolEntry(val token: Token) : Entry
    class TemplateEntry(val shape: Shape) : Entry

    /** The keys with a letter that holds a value. Also used after STO and RCL, where ALPHA is not needed. */
    val VARIABLE_KEYS = mapOf(
        Key.NEGATE to Token.A, Key.DMS to Token.B, Key.HYP to Token.C, Key.SIN to Token.D,
        Key.CLOSE to Token.X, Key.S_D to Token.Y, Key.M_PLUS to Token.M,
    )

    /** In BASE-N mode these type a hex digit without ALPHA. */
    private val HEX = mapOf(
        Key.NEGATE to Token.HA, Key.DMS to Token.HB, Key.HYP to Token.HC, Key.SIN to Token.HD, Key.COS to Token.HE, Key.TAN to Token.HF,
    )

    /** Keys that work the same way in every mode. */
    private val COMMON = mapOf(
        Key.OPEN to Token.LP, Key.CLOSE to Token.RP, Key.PLUS to Token.ADD, Key.MINUS to Token.SUB,
        Key.TIMES to Token.MUL, Key.DIVIDE to Token.DIV, Key.ANS to Token.ANS,
    )

    /** Pressed by themselves. */
    private val PLAIN = mapOf(
        Key.POINT to Token.DOT, Key.EXP to Token.EXP, Key.INVERSE to Token.INV, Key.SQUARE to Token.SQ,
        Key.LOG to Token.LOG, Key.LN to Token.LN,
        Key.NEGATE to Token.NEG, Key.DMS to Token.DMS, Key.SIN to Token.SIN, Key.COS to Token.COS, Key.TAN to Token.TAN,
    )

    /** After SHIFT. */
    private val SHIFTED = mapOf(
        Key.INVERSE to Token.FACT, Key.SQUARE to Token.CUBE, Key.NEGATE to Token.ANGLE,
        Key.SIN to Token.ASIN, Key.COS to Token.ACOS, Key.TAN to Token.ATAN, Key.OPEN to Token.PCT, Key.CLOSE to Token.COMMA,
        Key.TIMES to Token.NPR, Key.DIVIDE to Token.NCR, Key.PLUS to Token.POL, Key.MINUS to Token.REC,
        Key.N0 to Token.RND, Key.POINT to Token.RAN, Key.EXP to Token.PI,
    )

    /** After ALPHA. */
    private val ALPHA = mapOf(Key.CALC to Token.EQ, Key.INTEGRAL to Token.COLON, Key.ENG to Token.I, Key.EXP to Token.E) + VARIABLE_KEYS

    /**
     * Keys that differ between the two input formats: the template is for textbook format, the function
     * for line format.
     */
    private val TEMPLATES = mapOf(
        Key.INTEGRAL to (Shape.INT to Token.INTF), Key.LOG_BASE to (Shape.LOGB to Token.LOG), Key.FRACTION to (Shape.FRAC to Token.FRACBAR),
        Key.ROOT to (Shape.SQRT to Token.SQRTF), Key.POWER to (Shape.POW to Token.POWF),
    )
    /** The same, after SHIFT. */
    private val SHIFTED_TEMPLATES = mapOf(
        Key.INTEGRAL to (Shape.DER to Token.DERF), Key.LOG_BASE to (Shape.SUM to Token.SUMF),
        Key.FRACTION to (Shape.MIXED to Token.FRACBAR),
        Key.ROOT to (Shape.CBRT to Token.CBRTF), Key.POWER to (Shape.ROOT to Token.ROOTF), Key.LOG to (Shape.TENPOW to Token.TENF),
        Key.LN to (Shape.EPOW to Token.EPOWF), Key.HYP to (Shape.ABS to Token.ABSF),
    )

    /** What [key] types right now, or null if it types nothing in this mode. */
    fun lookup(key: Key, layer: Layer, mode: Mode, textbook: Boolean): Entry? {
        key.digit?.let { if (layer == Layer.PLAIN) return SymbolEntry(Token.digit(it)) }
        if (layer == Layer.PLAIN) COMMON[key]?.let { return SymbolEntry(it) }
        if (mode == Mode.BASE_N) {
            if (layer == Layer.PLAIN) HEX[key]?.let { return SymbolEntry(it) }
            if (layer == Layer.ALPHA) VARIABLE_KEYS[key]?.let { return SymbolEntry(it) }
            return null
        }
        if (layer != Layer.ALPHA) {
            (if (layer == Layer.PLAIN) TEMPLATES else SHIFTED_TEMPLATES)[key]?.let { (shape, tok) ->
                return if (textbook) TemplateEntry(shape) else SymbolEntry(tok)
            }
        }
        val t = when (layer) {
            Layer.PLAIN -> PLAIN[key]
            Layer.SHIFT -> SHIFTED[key]
            Layer.ALPHA -> ALPHA[key]
        } ?: return null
        if (mode != Mode.CMPLX && (t == Token.I || t == Token.ANGLE)) return null
        return SymbolEntry(t)
    }

    /** Pressing one of these right after a result carries on from Ans. */
    fun continues(e: Entry): Boolean = when (e) {
        is TemplateEntry -> e.shape == Shape.POW
        is SymbolEntry -> continues(e.token)
    }

    fun continues(t: Token) = t.kind == Kind.OP || t.kind == Kind.POSTFIX && t != Token.FRACBAR && t != Token.ROOTF
}
