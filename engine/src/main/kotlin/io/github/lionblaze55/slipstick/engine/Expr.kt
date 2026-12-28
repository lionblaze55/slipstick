package io.github.lionblaze55.slipstick.engine

/*
 * What an expression is made of.
 *
 * A Row is a list of items. An item is a Symbol, such as 7 or sin(, or a Template, such as a fraction.
 * A template has slots, and each slot is a Row again. So 1 + the fraction 2/3 is
 *
 *     Row: [ Symbol(D1), Symbol(ADD), Template(FRAC) ]
 *                                         slot 0: Row: [ Symbol(D2) ]
 *                                         slot 1: Row: [ Symbol(D3) ]
 *
 * Answers are rows too, which is why the same code in the app draws both.
 */

/** What sort of symbol something is. The parser and the editor go by this. */
enum class Kind {
    /** 0 to 9, A to F in BASE-N, the point and ×10. */
    DIGIT,
    /** Goes between two values, like + or nCr. */
    OP,
    /** Goes before a value, like the (−) sign. */
    PREFIX,
    /** Goes after a value, like ² or !. */
    POSTFIX,
    /** A value by itself, like X, π or Ans. */
    OPERAND,
    /** A function with its opening bracket, like sin(. */
    FUNC,
    PAREN,
    /** = and : and the comma, which separate one part from the next. */
    SEP,
    /** Says how to show the answer. Only allowed at the end. */
    COMMAND,
}

/**
 * Every symbol there is. [text] is how it is drawn.
 *
 * Saves store these names, so don't rename one. The digits have to stay first and in order, because
 * [digit] and the parser use their position. A few other places use a range: HA..HF in the parser, and
 * S_N..S_R in the app's Typeset.kt.
 */
enum class Token(val text: String, val kind: Kind) {
    D0("0", Kind.DIGIT), D1("1", Kind.DIGIT), D2("2", Kind.DIGIT), D3("3", Kind.DIGIT), D4("4", Kind.DIGIT),
    D5("5", Kind.DIGIT), D6("6", Kind.DIGIT), D7("7", Kind.DIGIT), D8("8", Kind.DIGIT), D9("9", Kind.DIGIT),
    // Hex digits. A to D further down are the letters that hold a value.
    HA("A", Kind.DIGIT), HB("B", Kind.DIGIT), HC("C", Kind.DIGIT), HD("D", Kind.DIGIT), HE("E", Kind.DIGIT), HF("F", Kind.DIGIT),
    DOT(".", Kind.DIGIT), EXP("×10", Kind.DIGIT),

    ADD("+", Kind.OP), SUB("−", Kind.OP), MUL("×", Kind.OP), DIV("÷", Kind.OP),
    NPR("P", Kind.OP), NCR("C", Kind.OP), ANGLE("∠", Kind.OP), DOTP("•", Kind.OP),
    AND("and", Kind.OP), OR("or", Kind.OP), XOR("xor", Kind.OP), XNOR("xnor", Kind.OP),
    EQ("=", Kind.SEP), COLON(":", Kind.SEP), COMMA(",", Kind.SEP),
    NEG("-", Kind.PREFIX),
    // BASE-N: a number typed in another base, such as h1F.
    BD("d", Kind.PREFIX), BH("h", Kind.PREFIX), BB("b", Kind.PREFIX), BO("o", Kind.PREFIX),

    SQ("²", Kind.POSTFIX), CUBE("³", Kind.POSTFIX), INV("⁻¹", Kind.POSTFIX), FACT("!", Kind.POSTFIX), PCT("%", Kind.POSTFIX),
    DMS("°", Kind.POSTFIX), DEG("°", Kind.POSTFIX), RAD("ʳ", Kind.POSTFIX), GRA("ᵍ", Kind.POSTFIX),
    XHAT("x̂", Kind.POSTFIX), XHAT1("x̂₁", Kind.POSTFIX), XHAT2("x̂₂", Kind.POSTFIX), YHAT("ŷ", Kind.POSTFIX),
    TNORM("▸t", Kind.POSTFIX),
    CONV("▸", Kind.POSTFIX),
    // Line format: 1⌟2, 2^(3) and 3ˣ√(8).
    FRACBAR("⌟", Kind.POSTFIX), POWF("^(", Kind.POSTFIX), ROOTF("ˣ√(", Kind.POSTFIX),

    A("A", Kind.OPERAND), B("B", Kind.OPERAND), C("C", Kind.OPERAND), D("D", Kind.OPERAND),
    X("X", Kind.OPERAND), Y("Y", Kind.OPERAND), M("M", Kind.OPERAND),
    ANS("Ans", Kind.OPERAND), PI("π", Kind.OPERAND), E("e", Kind.OPERAND), I("i", Kind.OPERAND), RAN("Ran#", Kind.OPERAND),
    CONST("", Kind.OPERAND),
    MATA("MatA", Kind.OPERAND), MATB("MatB", Kind.OPERAND), MATC("MatC", Kind.OPERAND), MATANS("MatAns", Kind.OPERAND),
    VCTA("VctA", Kind.OPERAND), VCTB("VctB", Kind.OPERAND), VCTC("VctC", Kind.OPERAND), VCTANS("VctAns", Kind.OPERAND),
    // STAT results. S_MX is the mean, S_SX the deviation, S_SX1 the sample deviation, S_A to S_R the regression.
    S_N("n", Kind.OPERAND), S_X2("Σx²", Kind.OPERAND), S_X("Σx", Kind.OPERAND), S_Y2("Σy²", Kind.OPERAND), S_Y("Σy", Kind.OPERAND),
    S_XY("Σxy", Kind.OPERAND), S_X3("Σx³", Kind.OPERAND), S_X2Y("Σx²y", Kind.OPERAND), S_X4("Σx⁴", Kind.OPERAND),
    S_MX("x̄", Kind.OPERAND), S_SX("xσn", Kind.OPERAND), S_SX1("xσn-1", Kind.OPERAND),
    S_MY("ȳ", Kind.OPERAND), S_SY("yσn", Kind.OPERAND), S_SY1("yσn-1", Kind.OPERAND),
    S_MINX("minX", Kind.OPERAND), S_MAXX("maxX", Kind.OPERAND), S_MINY("minY", Kind.OPERAND), S_MAXY("maxY", Kind.OPERAND),
    S_A("A", Kind.OPERAND), S_B("B", Kind.OPERAND), S_C("C", Kind.OPERAND), S_R("r", Kind.OPERAND),

    LP("(", Kind.PAREN), RP(")", Kind.PAREN),
    SIN("sin(", Kind.FUNC), COS("cos(", Kind.FUNC), TAN("tan(", Kind.FUNC),
    ASIN("sin⁻¹(", Kind.FUNC), ACOS("cos⁻¹(", Kind.FUNC), ATAN("tan⁻¹(", Kind.FUNC),
    SINH("sinh(", Kind.FUNC), COSH("cosh(", Kind.FUNC), TANH("tanh(", Kind.FUNC),
    ASINH("sinh⁻¹(", Kind.FUNC), ACOSH("cosh⁻¹(", Kind.FUNC), ATANH("tanh⁻¹(", Kind.FUNC),
    LOG("log(", Kind.FUNC), LN("ln(", Kind.FUNC), RND("Rnd(", Kind.FUNC), POL("Pol(", Kind.FUNC), REC("Rec(", Kind.FUNC),
    ARG("arg(", Kind.FUNC), CONJG("Conjg(", Kind.FUNC), DET("det(", Kind.FUNC), TRN("Trn(", Kind.FUNC),
    NOT("Not(", Kind.FUNC), NEGF("Neg(", Kind.FUNC), PT("P(", Kind.FUNC), QT("Q(", Kind.FUNC), RT("R(", Kind.FUNC),
    // Line-format versions of the templates below.
    SQRTF("√(", Kind.FUNC), CBRTF("³√(", Kind.FUNC), ABSF("Abs(", Kind.FUNC), TENF("10^(", Kind.FUNC), EPOWF("e^(", Kind.FUNC),
    INTF("∫(", Kind.FUNC), DERF("d/dx(", Kind.FUNC), SUMF("Σ(", Kind.FUNC),

    TO_POLAR("▸r∠θ", Kind.COMMAND), TO_RECT("▸a+bi", Kind.COMMAND);

    companion object {
        fun digit(n: Int) = entries[n]
    }
}

/**
 * The textbook-style templates, each with a fixed number of slots to fill in.
 * Slots are numbered in the order they are filled in, which is also the order the parser gets them.
 */
enum class Shape(val slots: Int) {
    /** Slots: top, bottom. */
    FRAC(2),
    /** Slots: whole number, top, bottom. */
    MIXED(3),
    SQRT(1), CBRT(1),
    /** Slots: index, radicand. */
    ROOT(2),
    /** A raised exponent attached to whatever sits before it. */
    POW(1),
    /** Slots: base, argument. */
    LOGB(2),
    /** Slots: function, lower limit, upper limit. */
    INT(3),
    /** Slots: function, the x value. */
    DER(2),
    /** Slots: function, start, end. */
    SUM(3),
    ABS(1), TENPOW(1), EPOW(1),
}

/** One thing in a [Row]: a symbol, a template, or plain text used only in results and labels. */
sealed class Item

/** A symbol in a row. [entry] picks the row of the table for [Token.CONST] and [Token.CONV]. */
class Symbol(val token: Token, val entry: Int = 0) : Item() {
    val text: String
        get() = when (token) {
            Token.CONST -> CONSTANTS[entry].symbol
            Token.CONV -> CONVERSIONS[entry].let { "${it.from}▸${it.to}" }
            else -> token.text
        }
}

/** Text that means nothing to the parser. Only answers and labels have it. */
class PlainText(val text: String) : Item()

/** A template with its slots, all empty at first. */
class Template(val shape: Shape) : Item() {
    val slots: List<Row> = List(shape.slots) { Row(this, it) }
}

/**
 * A horizontal run of items. The whole expression is one row, and so is every template slot.
 *
 * [parent] is the template this row is a slot of, and [slot] is which one. Both are only set for slots.
 * Always add items with [add] or [insert], never through [items], so that [outer] stays right.
 */
class Row(val parent: Template? = null, val slot: Int = 0) {
    val items: MutableList<Item> = mutableListOf()
    val isEmpty get() = items.isEmpty()

    /** The row this row's template sits in. Filled in as items are inserted. */
    var outer: Row? = null

    fun add(i: Item): Row = apply { insert(items.size, i) }
    fun add(t: Token): Row = add(Symbol(t))
    fun text(s: String): Row = add(PlainText(s))

    fun insert(at: Int, i: Item) {
        items.add(at, i)
        if (i is Template) i.slots.forEach { it.outer = this }
    }

    fun copyInto(target: Row): Row {
        for (i in items) target.add(copyOf(i))
        return target
    }

    fun copy(): Row = copyInto(Row())

    /** The row as ordinary text, for copying to other apps. */
    fun plain(): String = buildString {
        for (i in items) when (i) {
            is PlainText -> append(i.text)
            is Symbol -> if (i.token == Token.EXP) append('E') else append(i.text)
            is Template -> {
                val s = i.slots.map { it.plain() }
                fun wrap(x: String) = if (x.any { it in "+−×÷" }) "($x)" else x
                append(when (i.shape) {
                    Shape.FRAC -> "${wrap(s[0])}/${wrap(s[1])}"
                    Shape.MIXED -> "${s[0]} ${s[1]}/${s[2]}"
                    Shape.SQRT -> "√" + if (s[0].all { it.isDigit() }) s[0] else "(${s[0]})"
                    Shape.CBRT -> "³√(${s[0]})"
                    Shape.ROOT -> "(${s[1]})^(1/${wrap(s[0])})"
                    Shape.POW -> "^(${s[0]})"
                    Shape.LOGB -> "log(${s[0]},${s[1]})"
                    Shape.INT -> "∫(${s[0]},${s[1]},${s[2]})"
                    Shape.DER -> "d/dx(${s[0]},${s[1]})"
                    Shape.SUM -> "Σ(${s[0]},${s[1]},${s[2]})"
                    Shape.ABS -> "|${s[0]}|"
                    Shape.TENPOW -> "10^(${s[0]})"
                    Shape.EPOW -> "e^(${s[0]})"
                })
            }
        }
    }.replace('−', '-')

    /** Counts every symbol, including those nested in templates. */
    fun size(): Int = items.sumOf { if (it is Template) 1 + it.slots.sumOf { s -> s.size() } else 1 }

    fun any(test: (Token) -> Boolean): Boolean =
        items.any { (it is Symbol && test(it.token)) || (it is Template && it.slots.any { s -> s.any(test) }) }

    companion object {
        private fun copyOf(i: Item): Item =
            if (i is Template) Template(i.shape).also { c -> i.slots.forEachIndexed { k, s -> s.copyInto(c.slots[k]) } } else i

        fun of(vararg toks: Token) = Row().apply { toks.forEach { add(it) } }
    }
}
