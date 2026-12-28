package io.github.lionblaze55.slipstick.engine

/** Broad groups the parser and editor care about. */
enum class Kind { DIGIT, OP, PREFIX, POSTFIX, OPERAND, FUNC, PAREN, SEP, COMMAND }

/** Every single symbol that can appear in an expression. [text] is how it is drawn. */
enum class Tok(val text: String, val kind: Kind) {
    D0("0", Kind.DIGIT), D1("1", Kind.DIGIT), D2("2", Kind.DIGIT), D3("3", Kind.DIGIT), D4("4", Kind.DIGIT),
    D5("5", Kind.DIGIT), D6("6", Kind.DIGIT), D7("7", Kind.DIGIT), D8("8", Kind.DIGIT), D9("9", Kind.DIGIT),
    HA("A", Kind.DIGIT), HB("B", Kind.DIGIT), HC("C", Kind.DIGIT), HD("D", Kind.DIGIT), HE("E", Kind.DIGIT), HF("F", Kind.DIGIT),
    DOT(".", Kind.DIGIT), EXP("×10", Kind.DIGIT),

    ADD("+", Kind.OP), SUB("−", Kind.OP), MUL("×", Kind.OP), DIV("÷", Kind.OP),
    NPR("P", Kind.OP), NCR("C", Kind.OP), ANGLE("∠", Kind.OP), DOTP("•", Kind.OP),
    AND("and", Kind.OP), OR("or", Kind.OP), XOR("xor", Kind.OP), XNOR("xnor", Kind.OP),
    EQ("=", Kind.SEP), COLON(":", Kind.SEP), COMMA(",", Kind.SEP),
    NEG("-", Kind.PREFIX),
    BD("d", Kind.PREFIX), BH("h", Kind.PREFIX), BB("b", Kind.PREFIX), BO("o", Kind.PREFIX),

    SQ("²", Kind.POSTFIX), CUBE("³", Kind.POSTFIX), INV("⁻¹", Kind.POSTFIX), FACT("!", Kind.POSTFIX), PCT("%", Kind.POSTFIX),
    DMS("°", Kind.POSTFIX), DEG("°", Kind.POSTFIX), RAD("ʳ", Kind.POSTFIX), GRA("ᵍ", Kind.POSTFIX),
    XHAT("x̂", Kind.POSTFIX), XHAT1("x̂₁", Kind.POSTFIX), XHAT2("x̂₂", Kind.POSTFIX), YHAT("ŷ", Kind.POSTFIX), TNORM("▸t", Kind.POSTFIX),
    CONV("▸", Kind.POSTFIX),
    FRACBAR("⌟", Kind.POSTFIX), POWF("^(", Kind.POSTFIX), ROOTF("ˣ√(", Kind.POSTFIX),

    A("A", Kind.OPERAND), B("B", Kind.OPERAND), C("C", Kind.OPERAND), D("D", Kind.OPERAND),
    X("X", Kind.OPERAND), Y("Y", Kind.OPERAND), M("M", Kind.OPERAND),
    ANS("Ans", Kind.OPERAND), PI("π", Kind.OPERAND), E("e", Kind.OPERAND), I("i", Kind.OPERAND), RAN("Ran#", Kind.OPERAND),
    CONST("", Kind.OPERAND),
    MATA("MatA", Kind.OPERAND), MATB("MatB", Kind.OPERAND), MATC("MatC", Kind.OPERAND), MATANS("MatAns", Kind.OPERAND),
    VCTA("VctA", Kind.OPERAND), VCTB("VctB", Kind.OPERAND), VCTC("VctC", Kind.OPERAND), VCTANS("VctAns", Kind.OPERAND),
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

/** The textbook-style templates, each with a fixed number of slots to fill in. */
enum class Shape(val slots: Int) {
    FRAC(2), MIXED(3), SQRT(1), CBRT(1),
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

/** [n] picks the entry for [Tok.CONST] and [Tok.CONV]. */
class Sym(val t: Tok, val n: Int = 0) : Item() {
    val text: String
        get() = when (t) {
            Tok.CONST -> CONSTANTS[n].symbol
            Tok.CONV -> CONVERSIONS[n].let { "${it.from}▸${it.to}" }
            else -> t.text
        }
}

class Txt(val s: String) : Item()

class Tpl(val shape: Shape) : Item() {
    val slots: List<Row> = List(shape.slots) { Row(this, it) }
}

/** A horizontal run of items. The whole expression is one row, and so is every template slot. */
class Row(val parent: Tpl? = null, val slot: Int = 0) {
    val items: MutableList<Item> = mutableListOf()
    val isEmpty get() = items.isEmpty()

    /** The row this row's template sits in. Filled in as items are inserted. */
    var outer: Row? = null

    fun add(i: Item): Row = apply { insert(items.size, i) }
    fun add(t: Tok): Row = add(Sym(t))
    fun text(s: String): Row = add(Txt(s))

    fun insert(at: Int, i: Item) {
        items.add(at, i)
        if (i is Tpl) i.slots.forEach { it.outer = this }
    }

    fun copyInto(target: Row): Row {
        for (i in items) target.add(copyOf(i))
        return target
    }

    fun copy(): Row = copyInto(Row())

    /** The row as ordinary text, for copying to other apps. */
    fun plain(): String = buildString {
        for (i in items) when (i) {
            is Txt -> append(i.s)
            is Sym -> if (i.t == Tok.EXP) append('E') else append(i.text)
            is Tpl -> {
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
    fun size(): Int = items.sumOf { if (it is Tpl) 1 + it.slots.sumOf { s -> s.size() } else 1 }

    fun any(test: (Tok) -> Boolean): Boolean =
        items.any { (it is Sym && test(it.t)) || (it is Tpl && it.slots.any { s -> s.any(test) }) }

    companion object {
        private fun copyOf(i: Item): Item =
            if (i is Tpl) Tpl(i.shape).also { c -> i.slots.forEachIndexed { k, s -> s.copyInto(c.slots[k]) } } else i

        fun of(vararg toks: Tok) = Row().apply { toks.forEach { add(it) } }
    }
}

/** Turns rows into a compact string and back, so work survives the app being closed. */
object RowCodec {
    fun encode(row: Row): String = buildString { write(row, this) }

    private fun write(row: Row, out: StringBuilder) {
        for (i in row.items) when (i) {
            is Sym -> out.append(i.t.name).append(if (i.n != 0) "#${i.n}" else "").append(' ')
            is Tpl -> {
                out.append("{ ").append(i.shape.name).append(' ')
                for (s in i.slots) { out.append("[ "); write(s, out); out.append("] ") }
                out.append("} ")
            }
            is Txt -> Unit
        }
    }

    fun decode(s: String): Row {
        val words = s.split(' ').filter { it.isNotEmpty() }
        var at = 0
        fun read(into: Row) {
            while (at < words.size && words[at] != "]") {
                val w = words[at++]
                if (w == "{") {
                    val t = Tpl(Shape.valueOf(words[at++]))
                    for (slot in t.slots) { at++; read(slot); at++ }
                    at++
                    into.add(t)
                } else {
                    into.add(Sym(Tok.valueOf(w.substringBefore('#')), w.substringAfter('#', "0").toInt()))
                }
            }
        }
        return Row().also { read(it) }
    }
}
