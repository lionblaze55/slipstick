package io.github.lionblaze55.slipstick.engine

/** A compiled expression, ready to be evaluated as many times as needed. */
fun interface Node {
    fun eval(c: Context): Value
}

fun Node.num(c: Context): Num = eval(c) as? Num ?: mathError()

/** What one statement (the part between colons) says to do. */
class Statement(
    val left: Node,
    /** Present when the statement is an equation. */
    val right: Node?,
    /** Set by "equation,B" to solve for a letter other than X. */
    val solveFor: Tok?,
    val display: Tok?,
)

/**
 * Reads a [Row] using the fx-115ES order of operations, from tightest to loosest:
 *
 *  1. functions with brackets
 *  2. things written after a value: x², x!, %, powers, ° and so on
 *  3. fractions
 *  4. the (−) sign and the d h b o prefixes
 *  5. unit conversions and the statistics estimates x̂ ŷ
 *  6. nPr, nCr, ∠
 *  7. the vector dot product
 *  8. × and ÷, and multiplication with the sign left out
 *  9. + and −
 * 10. and
 * 11. or, xor, xnor
 *
 * Level 8 is why 6÷2(1+2) is 9 here. Later models rank the hidden × higher and answer 1.
 */
class Parser private constructor(private val row: Row, private val mode: Mode, private val base: Base) {
    private var i = 0

    private fun peek(): Item? = row.items.getOrNull(i)
    private fun tok(): Tok? = (peek() as? Sym)?.t
    private fun accept(t: Tok): Boolean = (tok() == t).also { if (it) i++ }
    private fun fail(): Nothing = syntaxError(row, i)

    private fun statement(): Statement {
        val left = expression()
        var right: Node? = null
        var solveFor: Tok? = null
        var display: Tok? = null
        if (accept(Tok.EQ)) right = expression()
        if (accept(Tok.COMMA)) {
            solveFor = tok()?.takeIf { it in VARIABLES } ?: fail()
            i++
        }
        if (tok()?.kind == Kind.COMMAND) { display = tok(); i++ }
        return Statement(left, right, solveFor, display)
    }

    private fun expression(): Node {
        var a = andLevel()
        while (true) {
            val t = tok()
            if (t != Tok.OR && t != Tok.XOR && t != Tok.XNOR) return a
            i++
            val l = a
            val r = andLevel()
            a = Node { c ->
                val x = c.word(l)
                val y = c.word(r)
                Num.of(when (t) { Tok.OR -> x or y; Tok.XOR -> x xor y; else -> (x xor y).inv() })
            }
        }
    }

    private fun andLevel(): Node {
        var a = sum()
        while (accept(Tok.AND)) {
            val l = a
            val r = sum()
            a = Node { c -> Num.of(c.word(l) and c.word(r)) }
        }
        return a
    }

    private fun sum(): Node {
        var a = product()
        while (true) {
            val l = a
            a = when {
                accept(Tok.ADD) -> product().let { r -> Node { c -> c.fit(Ops.add(l.eval(c), r.eval(c))) } }
                accept(Tok.SUB) -> product().let { r -> Node { c -> c.fit(Ops.sub(l.eval(c), r.eval(c))) } }
                else -> return a
            }
        }
    }

    private fun product(): Node {
        var a = dot()
        while (true) {
            val l = a
            a = when {
                accept(Tok.MUL) || startsHiddenProduct() -> dot().let { r -> Node { c -> c.fit(Ops.mul(l.eval(c), r.eval(c))) } }
                accept(Tok.DIV) -> dot().let { r -> Node { c -> c.divide(l.eval(c), r.eval(c)) } }
                else -> return a
            }
        }
    }

    /** True when the next item can follow a value directly, as in 2π, 3(4+1) or 5sin(30). */
    private fun startsHiddenProduct(): Boolean = when (val p = peek()) {
        is Tpl -> p.shape != Shape.POW
        is Sym -> p.t == Tok.LP || p.t.kind == Kind.FUNC || p.t.kind == Kind.OPERAND
        else -> false
    }

    private fun dot(): Node {
        var a = choose()
        while (accept(Tok.DOTP)) {
            val l = a
            val r = choose()
            a = Node { c -> Ops.dot(l.eval(c), r.eval(c)) }
        }
        return a
    }

    private fun choose(): Node {
        var a = converted()
        while (true) {
            val l = a
            a = when {
                accept(Tok.NPR) -> converted().let { r -> Node { c -> Ops.permutations(l.num(c), r.num(c)) } }
                accept(Tok.NCR) -> converted().let { r -> Node { c -> Ops.combinations(l.num(c), r.num(c)) } }
                accept(Tok.ANGLE) -> converted().let { r -> Node { c -> c.polar(l.num(c), r.num(c)) } }
                else -> return a
            }
        }
    }

    private fun converted(): Node {
        var a = signed()
        while (true) {
            val s = peek() as? Sym ?: return a
            val l = a
            a = when (s.t) {
                Tok.CONV -> CONVERSIONS[s.n].let { k ->
                    Node { c -> Ops.add(Ops.mul(Ops.add(l.num(c), k.before), k.factor), k.after) }
                }
                Tok.XHAT, Tok.XHAT1, Tok.XHAT2, Tok.YHAT -> Node { c -> c.stats().estimate(s.t, l.num(c).v) }
                Tok.TNORM -> Node { c -> c.stats().standardize(l.num(c).v) }
                else -> return a
            }
            i++
        }
    }

    private fun signed(): Node {
        if (accept(Tok.NEG) || accept(Tok.SUB)) return signed().let { r -> Node { c -> c.fit(Ops.neg(r.eval(c))) } }
        if (accept(Tok.ADD)) return signed()
        return fraction()
    }

    /** Line-format fractions such as 1⌟2 or the mixed 3⌟1⌟2. */
    private fun fraction(): Node {
        val first = attached()
        if (!accept(Tok.FRACBAR)) return first
        val second = attached()
        if (!accept(Tok.FRACBAR)) return Node { c -> Ops.div(first.num(c), second.num(c)) }
        val third = attached()
        return Node { c -> mixed(first.num(c), second.num(c), third.num(c)) }
    }

    private fun mixed(w: Num, n: Num, d: Num): Num {
        val f = Ops.div(n, d)
        return if (w.v < 0) Ops.sub(w, f) else Ops.add(w, f)
    }

    /** A value followed by any number of x², !, %, powers and similar. */
    private fun attached(): Node {
        var a = primary()
        while (true) {
            val l = a
            val p = peek()
            if (p is Tpl && p.shape == Shape.POW) {
                val e = slot(p, 0)
                i++
                a = Node { c -> c.power(l.eval(c), e.num(c)) }
                continue
            }
            a = when (tok()) {
                Tok.SQ -> { i++; Node { c -> c.power(l.eval(c), Num.of(2)) } }
                Tok.CUBE -> { i++; Node { c -> c.power(l.eval(c), Num.of(3)) } }
                Tok.INV -> { i++; Node { c -> Ops.inverse(l.eval(c)) } }
                Tok.FACT -> { i++; Node { c -> Ops.factorial(l.num(c)) } }
                Tok.PCT -> { i++; Node { c -> Ops.div(l.num(c), Num.of(100)) } }
                Tok.DEG -> { i++; Node { c -> Trig.convert(l.num(c), Angle.DEG, c.angle) } }
                Tok.RAD -> { i++; Node { c -> Trig.convert(l.num(c), Angle.RAD, c.angle) } }
                Tok.GRA -> { i++; Node { c -> Trig.convert(l.num(c), Angle.GRA, c.angle) } }
                Tok.DMS -> sexagesimal(l)
                Tok.EXP -> { i++; val e = Num.of(exponent()); Node { c -> c.fit(Ops.mul(l.eval(c), Ops.pow(Num.of(10), e))) } }
                Tok.POWF -> { i++; val e = arguments(1)[0]; Node { c -> c.power(l.eval(c), e.num(c)) } }
                Tok.ROOTF -> { i++; val r = arguments(1)[0]; Node { c -> Ops.root(r.num(c), l.num(c)) } }
                else -> return a
            }
        }
    }

    /** 2°30°15° : degrees, minutes, seconds, each followed by the ° key. */
    private fun sexagesimal(first: Node): Node {
        i++
        val parts = mutableListOf(first)
        while (parts.size < 3 && tok()?.kind == Kind.DIGIT) {
            parts += number()
            if (!accept(Tok.DMS)) fail()
        }
        return Node { c ->
            var total = Num.ZERO
            var scale = 1L
            for (p in parts) { total = Ops.add(total, Ops.div(p.num(c), Num.of(scale))); scale *= 60 }
            total.withDms(true)
        }
    }

    private fun primary(): Node {
        val at = i
        when (val p = peek()) {
            is Tpl -> { i++; return template(p, at) }
            is Sym -> when (p.t.kind) {
                Kind.DIGIT -> return number()
                Kind.OPERAND -> { i++; return Node { c -> c.operand(p) } }
                Kind.PAREN -> {
                    if (!accept(Tok.LP)) fail()
                    val e = expression()
                    close()
                    return e
                }
                Kind.FUNC -> { i++; return function(p.t) }
                Kind.PREFIX -> if (mode == Mode.BASE_N) Base.ofPrefix(p.t)?.let { i++; return baseNumber(it) }
                else -> Unit
            }
            else -> Unit
        }
        fail()
    }

    /** A closing bracket may be left off at the end of the row. */
    private fun close() {
        if (!accept(Tok.RP) && i < row.items.size && tok() != Tok.COLON && tok() != Tok.EQ) fail()
    }

    private fun number(): Node {
        if (mode == Mode.BASE_N) return baseNumber(base)
        val start = i
        val sb = StringBuilder()
        while (tok()?.kind == Kind.DIGIT && tok() != Tok.EXP) {
            val t = tok()!!
            if (t == Tok.DOT && '.' in sb || t in Tok.HA..Tok.HF) fail()
            sb.append(t.text)
            i++
        }
        if (sb.toString() == ".") { i = start; fail() }
        var exp = 0
        if (accept(Tok.EXP)) {
            if (sb.isEmpty()) sb.append('1')
            exp = exponent()
        }
        val value = Num.parse(sb.toString().let { if (it.startsWith('.')) "0$it" else it }.trimEnd('.'), exp)
        val plain = Num.raw(value.v)
        return Node { c -> if (c.exact) value else plain }
    }

    /** The digits after ×10, with an optional sign. */
    private fun exponent(): Int {
        val neg = accept(Tok.NEG) || accept(Tok.SUB)
        if (!neg) accept(Tok.ADD)
        val ds = StringBuilder()
        while (tok()?.let { it <= Tok.D9 } == true) { ds.append(tok()!!.text); i++ }
        if (ds.isEmpty() || ds.length > 2 || tok()?.kind == Kind.DIGIT) fail()
        return ds.toString().toInt() * if (neg) -1 else 1
    }

    private fun baseNumber(b: Base): Node {
        var v = 0L
        val start = i
        while (tok()?.kind == Kind.DIGIT) {
            val d = tok()!!.ordinal
            if (d >= b.radix) fail()
            v = v * b.radix + d
            if (v > 0xFFFFFFFFL) mathError()
            i++
        }
        if (i == start) fail()
        // Typing FFFFFFFF in hex means -1, but decimal input must fit in range as written.
        if (b == Base.DEC && v > Int.MAX_VALUE + 1L) mathError()
        val n = Num.of(if (b == Base.DEC) v else v.toInt().toLong())
        return Node { n }
    }

    /** Reads [min]..[max] comma-separated arguments and the closing bracket. */
    private fun arguments(min: Int, max: Int = min): List<Node> {
        val out = mutableListOf(expression())
        while (out.size < max && accept(Tok.COMMA)) out += expression()
        if (out.size < min) fail()
        close()
        return out
    }

    private fun function(t: Tok): Node {
        fun real(f: (Num, Context) -> Num): Node = arguments(1)[0].let { a -> Node { c -> f(a.num(c), c) } }
        fun curve(f: (Double) -> Double): Node = real { x, _ -> Num.of(f(x.v)) }
        return when (t) {
            Tok.SIN -> real { x, c -> Trig.sin(x, c.angle) }
            Tok.COS -> real { x, c -> Trig.cos(x, c.angle) }
            Tok.TAN -> real { x, c -> Trig.tan(x, c.angle) }
            Tok.ASIN -> real { x, c -> Trig.asin(x, c.angle) }
            Tok.ACOS -> real { x, c -> Trig.acos(x, c.angle) }
            Tok.ATAN -> real { x, c -> Trig.atan(x, c.angle) }
            Tok.SINH -> curve(Math::sinh)
            Tok.COSH -> curve(Math::cosh)
            Tok.TANH -> curve(Math::tanh)
            Tok.ASINH -> curve { x -> Math.copySign(Math.log(Math.abs(x) + Math.sqrt(x * x + 1)), x) }
            Tok.ACOSH -> curve { x -> if (x < 1) mathError() else Math.log(x + Math.sqrt(x * x - 1)) }
            Tok.ATANH -> curve { x -> if (Math.abs(x) >= 1) mathError() else 0.5 * Math.log((1 + x) / (1 - x)) }
            Tok.LN -> real { x, _ -> ln(x) }
            Tok.LOG -> arguments(1, 2).let { a ->
                if (a.size == 1) Node { c -> log10(a[0].num(c)) } else Node { c -> logBase(a[0].num(c), a[1].num(c)) }
            }
            Tok.RND -> arguments(1)[0].let { a -> Node { c -> c.round(a.eval(c)) } }
            Tok.POL -> arguments(2).let { a -> Node { c -> c.toPolar(a[0].num(c), a[1].num(c)) } }
            Tok.REC -> arguments(2).let { a -> Node { c -> c.toRect(a[0].num(c), a[1].num(c)) } }
            Tok.ARG -> arguments(1)[0].let { a -> Node { c -> c.arg(a.eval(c)) } }
            Tok.CONJG -> arguments(1)[0].let { a ->
                Node { c -> a.eval(c).let { if (it is Cplx) Cplx(it.re, Ops.neg(it.im)) else it as? Num ?: mathError() } }
            }
            Tok.DET -> arguments(1)[0].let { a -> Node { c -> Ops.det(a.eval(c) as? Mat ?: mathError()) } }
            Tok.TRN -> arguments(1)[0].let { a -> Node { c -> Ops.transpose(a.eval(c) as? Mat ?: mathError()) } }
            Tok.NOT -> arguments(1)[0].let { a -> Node { c -> Num.of(c.word(a).inv()) } }
            Tok.NEGF -> arguments(1)[0].let { a -> Node { c -> c.fit(Num.of(-c.word(a).toLong())) } }
            Tok.PT -> curve { Stats.normalBelow(it) }
            Tok.QT -> curve { Math.abs(Stats.normalBelow(it) - 0.5) }
            Tok.RT -> curve { Stats.normalBelow(-it) }
            Tok.SQRTF -> real { x, _ -> Ops.sqrt(x) }
            Tok.CBRTF -> real { x, _ -> Ops.root(x, Num.of(3)) }
            Tok.ABSF -> arguments(1)[0].let { a -> Node { c -> Ops.abs(a.eval(c)) } }
            Tok.TENF -> real { x, _ -> Ops.pow(Num.of(10), x) }
            Tok.EPOWF -> real { x, _ -> exp(x) }
            Tok.INTF -> arguments(3, 4).let { a -> Node { c -> Numeric.integrate(c, a[0], a[1].num(c), a[2].num(c)) } }
            Tok.DERF -> arguments(2, 3).let { a -> Node { c -> Numeric.derivative(c, a[0], a[1].num(c)) } }
            Tok.SUMF -> arguments(3).let { a -> Node { c -> Numeric.sum(c, a[0], a[1].num(c), a[2].num(c)) } }
            else -> fail()
        }
    }

    /** Parses a template slot as its own complete expression. */
    private fun slot(t: Tpl, n: Int): Node {
        val p = Parser(t.slots[n], mode, base)
        return p.expression().also { if (p.i < p.row.items.size) p.fail() }
    }

    private fun template(t: Tpl, at: Int): Node {
        if (mode == Mode.BASE_N || t.shape == Shape.POW) { i = at; fail() }
        val s = List(t.shape.slots) { slot(t, it) }
        return when (t.shape) {
            Shape.FRAC -> Node { c -> Ops.div(s[0].eval(c), s[1].eval(c)) }
            Shape.MIXED -> Node { c -> mixed(s[0].num(c), s[1].num(c), s[2].num(c)) }
            Shape.SQRT -> Node { c -> Ops.sqrt(s[0].num(c)) }
            Shape.CBRT -> Node { c -> Ops.root(s[0].num(c), Num.of(3)) }
            Shape.ROOT -> Node { c -> Ops.root(s[1].num(c), s[0].num(c)) }
            Shape.LOGB -> Node { c -> logBase(s[0].num(c), s[1].num(c)) }
            Shape.INT -> Node { c -> Numeric.integrate(c, s[0], s[1].num(c), s[2].num(c)) }
            Shape.DER -> Node { c -> Numeric.derivative(c, s[0], s[1].num(c)) }
            Shape.SUM -> Node { c -> Numeric.sum(c, s[0], s[1].num(c), s[2].num(c)) }
            Shape.ABS -> Node { c -> Ops.abs(s[0].eval(c)) }
            Shape.TENPOW -> Node { c -> Ops.pow(Num.of(10), s[0].num(c)) }
            Shape.EPOW -> Node { c -> exp(s[0].num(c)) }
            Shape.POW -> fail()
        }
    }

    companion object {
        val VARIABLES = listOf(Tok.A, Tok.B, Tok.C, Tok.D, Tok.X, Tok.Y, Tok.M)

        /** Reads a whole input line, which may hold several statements separated by colons. */
        fun parse(row: Row, mode: Mode = Mode.COMP, base: Base = Base.DEC): List<Statement> {
            val p = Parser(row, mode, base)
            val out = mutableListOf(p.statement())
            while (p.accept(Tok.COLON)) out += p.statement()
            if (p.i < row.items.size) p.fail()
            return out
        }

        private fun ln(x: Num) = if (x.v <= 0) mathError() else Num.of(Math.log(x.v))
        private fun log10(x: Num) = if (x.v <= 0) mathError() else Num.of(Math.log10(x.v))
        private fun exp(x: Num) = Num.of(Math.exp(x.v))
        private fun logBase(b: Num, x: Num): Num {
            if (b.v <= 0 || b.v == 1.0 || x.v <= 0) mathError()
            return Num.of(Math.log(x.v) / Math.log(b.v))
        }
    }
}
