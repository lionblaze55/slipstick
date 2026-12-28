package io.github.lionblaze55.slipstick.engine

/**
 * A compiled expression, ready to be evaluated as many times as needed.
 *
 * Reading the symbols once and running the result many times is what makes integrals, sums and tables fast.
 */
fun interface Node {
    fun eval(c: Context): Value
}

/** The value of something that has to be a real number. */
fun Node.num(c: Context): Num = eval(c) as? Num ?: mathError()

/** What one statement (the part between colons) says to do. */
class Statement(
    /** The whole expression, or the left side of an equation. */
    val left: Node,
    /** Present when the statement is an equation. */
    val right: Node?,
    /** Set by "equation,B" to solve for a letter other than X. */
    val solveFor: Token?,
    /** ▸r∠θ or ▸a+bi, when typed at the end. */
    val display: Token?,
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
 *
 * There is one function for each level. It reads its own operators and asks the next, tighter level for the
 * values in between. sum() for example reads a product, and as long as a + or − follows, another product.
 * Reading 1+2×3 that way makes sum() get 1 and then the finished 2×3. In order, loosest first:
 *
 *     expression  or, xor, xnor         converted  conversions, x̂ and ŷ
 *     andLevel    and                   signed     the (−) sign
 *     sum         + and −               fraction   ⌟ in line format
 *     product     × and ÷               attached   ² ! % and powers
 *     dot         the dot product       primary    numbers, letters, brackets, functions, templates
 *     choose      nPr, nCr, ∠
 *
 * To put an operator at another level, move its line to that level's function.
 *
 * Each function returns a [Node]. Nothing is calculated while reading, so an expression with a mistake at
 * the end gives a Syntax ERROR and never a Math ERROR from something before it.
 */
class Parser private constructor(private val row: Row, private val mode: Mode, private val base: Base) {
    /** The number of the next item to read. */
    private var i = 0

    /** The next item, without moving on. */
    private fun peek(): Item? = row.items.getOrNull(i)
    /** The next item's token, or null if it is a template or the end. */
    private fun tok(): Token? = (peek() as? Symbol)?.token
    /** Moves past the next item if it is [t]. */
    private fun accept(t: Token): Boolean = (tok() == t).also { if (it) i++ }
    /** Stops with a Syntax ERROR that points at the current item. */
    private fun fail(): Nothing = syntaxError(row, i)

    /** An expression, with an optional = and right side, unknown letter and way to show the answer. */
    private fun statement(): Statement {
        val left = expression()
        var right: Node? = null
        var solveFor: Token? = null
        var display: Token? = null
        if (accept(Token.EQ)) right = expression()
        if (accept(Token.COMMA)) {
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
            if (t != Token.OR && t != Token.XOR && t != Token.XNOR) return a
            i++
            val l = a
            val r = andLevel()
            a = Node { c ->
                val x = c.word(l)
                val y = c.word(r)
                Num.of(when (t) { Token.OR -> x or y; Token.XOR -> x xor y; else -> (x xor y).inv() })
            }
        }
    }

    private fun andLevel(): Node {
        var a = sum()
        while (accept(Token.AND)) {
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
                accept(Token.ADD) -> product().let { r -> Node { c -> c.fit(Ops.add(l.eval(c), r.eval(c))) } }
                accept(Token.SUB) -> product().let { r -> Node { c -> c.fit(Ops.sub(l.eval(c), r.eval(c))) } }
                else -> return a
            }
        }
    }

    private fun product(): Node {
        var a = dot()
        while (true) {
            val l = a
            a = when {
                accept(Token.MUL) || startsHiddenProduct() -> dot().let { r -> Node { c -> c.fit(Ops.mul(l.eval(c), r.eval(c))) } }
                accept(Token.DIV) -> dot().let { r -> Node { c -> c.divide(l.eval(c), r.eval(c)) } }
                else -> return a
            }
        }
    }

    /** True when the next item can follow a value directly, as in 2π, 3(4+1) or 5sin(30). */
    private fun startsHiddenProduct(): Boolean = when (val p = peek()) {
        is Template -> p.shape != Shape.POW
        is Symbol -> p.token == Token.LP || p.token.kind == Kind.FUNC || p.token.kind == Kind.OPERAND
        else -> false
    }

    private fun dot(): Node {
        var a = choose()
        while (accept(Token.DOTP)) {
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
                accept(Token.NPR) -> converted().let { r -> Node { c -> Ops.permutations(l.num(c), r.num(c)) } }
                accept(Token.NCR) -> converted().let { r -> Node { c -> Ops.combinations(l.num(c), r.num(c)) } }
                accept(Token.ANGLE) -> converted().let { r -> Node { c -> c.polar(l.num(c), r.num(c)) } }
                else -> return a
            }
        }
    }

    private fun converted(): Node {
        var a = signed()
        while (true) {
            val s = peek() as? Symbol ?: return a
            val l = a
            a = when (s.token) {
                Token.CONV -> CONVERSIONS[s.entry].let { k ->
                    Node { c -> Ops.add(Ops.mul(Ops.add(l.num(c), k.before), k.factor), k.after) }
                }
                Token.XHAT, Token.XHAT1, Token.XHAT2, Token.YHAT -> Node { c -> c.stats().estimate(s.token, l.num(c).decimal) }
                Token.TNORM -> Node { c -> c.stats().standardize(l.num(c).decimal) }
                else -> return a
            }
            i++
        }
    }

    private fun signed(): Node {
        if (accept(Token.NEG) || accept(Token.SUB)) return signed().let { r -> Node { c -> c.fit(Ops.neg(r.eval(c))) } }
        if (accept(Token.ADD)) return signed()
        return fraction()
    }

    /** Line-format fractions such as 1⌟2 or the mixed 3⌟1⌟2. */
    private fun fraction(): Node {
        val first = attached()
        if (!accept(Token.FRACBAR)) return first
        val second = attached()
        if (!accept(Token.FRACBAR)) return Node { c -> Ops.div(first.num(c), second.num(c)) }
        val third = attached()
        return Node { c -> mixed(first.num(c), second.num(c), third.num(c)) }
    }

    /** A mixed number. If the whole part is negative the fraction is too, so −3 1/2 is −3.5. */
    private fun mixed(w: Num, n: Num, d: Num): Num {
        val f = Ops.div(n, d)
        return if (w.decimal < 0) Ops.sub(w, f) else Ops.add(w, f)
    }

    /** A value followed by any number of x², !, %, powers and similar. */
    private fun attached(): Node {
        var a = primary()
        while (true) {
            val l = a
            val p = peek()
            if (p is Template && p.shape == Shape.POW) {
                val e = slot(p, 0)
                i++
                a = Node { c -> c.power(l.eval(c), e.num(c)) }
                continue
            }
            a = when (tok()) {
                Token.SQ -> { i++; Node { c -> c.power(l.eval(c), Num.of(2)) } }
                Token.CUBE -> { i++; Node { c -> c.power(l.eval(c), Num.of(3)) } }
                Token.INV -> { i++; Node { c -> Ops.inverse(l.eval(c)) } }
                Token.FACT -> { i++; Node { c -> Ops.factorial(l.num(c)) } }
                Token.PCT -> { i++; Node { c -> Ops.div(l.num(c), Num.of(100)) } }
                Token.DEG -> { i++; Node { c -> Trig.convert(l.num(c), Angle.DEG, c.angle) } }
                Token.RAD -> { i++; Node { c -> Trig.convert(l.num(c), Angle.RAD, c.angle) } }
                Token.GRA -> { i++; Node { c -> Trig.convert(l.num(c), Angle.GRA, c.angle) } }
                Token.DMS -> sexagesimal(l)
                Token.EXP -> { i++; val e = Num.of(exponent()); Node { c -> c.fit(Ops.mul(l.eval(c), Ops.pow(Num.of(10), e))) } }
                Token.POWF -> { i++; val e = arguments(1)[0]; Node { c -> c.power(l.eval(c), e.num(c)) } }
                Token.ROOTF -> { i++; val r = arguments(1)[0]; Node { c -> Ops.root(r.num(c), l.num(c)) } }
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
            if (!accept(Token.DMS)) fail()
        }
        return Node { c ->
            var total = Num.ZERO
            var scale = 1L
            for (p in parts) { total = Ops.add(total, Ops.div(p.num(c), Num.of(scale))); scale *= 60 }
            total.withDms(true)
        }
    }

    /** The tightest level: something that is a value by itself. */
    private fun primary(): Node {
        val at = i
        when (val p = peek()) {
            is Template -> { i++; return template(p, at) }
            is Symbol -> when (p.token.kind) {
                Kind.DIGIT -> return number()
                Kind.OPERAND -> { i++; return Node { c -> c.operand(p) } }
                Kind.PAREN -> {
                    if (!accept(Token.LP)) fail()
                    val e = expression()
                    close()
                    return e
                }
                Kind.FUNC -> { i++; return function(p.token) }
                Kind.PREFIX -> if (mode == Mode.BASE_N) Base.ofPrefix(p.token)?.let { i++; return baseNumber(it) }
                else -> Unit
            }
            else -> Unit
        }
        fail()
    }

    /** A closing bracket may be left off at the end of the row. */
    private fun close() {
        if (!accept(Token.RP) && i < row.items.size && tok() != Token.COLON && tok() != Token.EQ) fail()
    }

    private fun number(): Node {
        if (mode == Mode.BASE_N) return baseNumber(base)
        val start = i
        val sb = StringBuilder()
        while (tok()?.kind == Kind.DIGIT && tok() != Token.EXP) {
            val t = tok()!!
            if (t == Token.DOT && '.' in sb || t in Token.HA..Token.HF) fail()
            sb.append(t.text)
            i++
        }
        if (sb.toString() == ".") { i = start; fail() }
        var exp = 0
        if (accept(Token.EXP)) {
            if (sb.isEmpty()) sb.append('1')
            exp = exponent()
        }
        // Exact for normal use, and a plain decimal for integrals and the like, where exact forms are off.
        val value = Num.parse(sb.toString().let { if (it.startsWith('.')) "0$it" else it }.trimEnd('.'), exp)
        val plain = Num.raw(value.decimal)
        return Node { c -> if (c.exact) value else plain }
    }

    /** The digits after ×10, with an optional sign. */
    private fun exponent(): Int {
        val neg = accept(Token.NEG) || accept(Token.SUB)
        if (!neg) accept(Token.ADD)
        val ds = StringBuilder()
        while (tok()?.let { it <= Token.D9 } == true) { ds.append(tok()!!.text); i++ }
        if (ds.isEmpty() || ds.length > 2 || tok()?.kind == Kind.DIGIT) fail()
        return ds.toString().toInt() * if (neg) -1 else 1
    }

    /** A whole number in base [b]. Each digit's value is its position in [Token], which is why those come first. */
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
        while (out.size < max && accept(Token.COMMA)) out += expression()
        if (out.size < min) fail()
        close()
        return out
    }

    /**
     * What each function does. The name and its bracket have been read, so [arguments] comes next.
     * real is for functions of one real number, curve for those that also don't care about the angle unit.
     */
    private fun function(t: Token): Node {
        fun real(f: (Num, Context) -> Num): Node = arguments(1)[0].let { a -> Node { c -> f(a.num(c), c) } }
        fun curve(f: (Double) -> Double): Node = real { x, _ -> Num.of(f(x.decimal)) }
        return when (t) {
            Token.SIN -> real { x, c -> Trig.sin(x, c.angle) }
            Token.COS -> real { x, c -> Trig.cos(x, c.angle) }
            Token.TAN -> real { x, c -> Trig.tan(x, c.angle) }
            Token.ASIN -> real { x, c -> Trig.asin(x, c.angle) }
            Token.ACOS -> real { x, c -> Trig.acos(x, c.angle) }
            Token.ATAN -> real { x, c -> Trig.atan(x, c.angle) }
            Token.SINH -> curve(Math::sinh)
            Token.COSH -> curve(Math::cosh)
            Token.TANH -> curve(Math::tanh)
            Token.ASINH -> curve { x -> Math.copySign(Math.log(Math.abs(x) + Math.sqrt(x * x + 1)), x) }
            Token.ACOSH -> curve { x -> if (x < 1) mathError() else Math.log(x + Math.sqrt(x * x - 1)) }
            Token.ATANH -> curve { x -> if (Math.abs(x) >= 1) mathError() else 0.5 * Math.log((1 + x) / (1 - x)) }
            Token.LN -> real { x, _ -> ln(x) }
            Token.LOG -> arguments(1, 2).let { a ->
                if (a.size == 1) Node { c -> log10(a[0].num(c)) } else Node { c -> logBase(a[0].num(c), a[1].num(c)) }
            }
            Token.RND -> arguments(1)[0].let { a -> Node { c -> c.round(a.eval(c)) } }
            Token.POL -> arguments(2).let { a -> Node { c -> c.toPolar(a[0].num(c), a[1].num(c)) } }
            Token.REC -> arguments(2).let { a -> Node { c -> c.toRect(a[0].num(c), a[1].num(c)) } }
            Token.ARG -> arguments(1)[0].let { a -> Node { c -> c.arg(a.eval(c)) } }
            Token.CONJG -> arguments(1)[0].let { a ->
                Node { c -> a.eval(c).let { if (it is Complex) Complex(it.re, Ops.neg(it.im)) else it as? Num ?: mathError() } }
            }
            Token.DET -> arguments(1)[0].let { a -> Node { c -> Ops.det(a.eval(c) as? Matrix ?: mathError()) } }
            Token.TRN -> arguments(1)[0].let { a -> Node { c -> Ops.transpose(a.eval(c) as? Matrix ?: mathError()) } }
            Token.NOT -> arguments(1)[0].let { a -> Node { c -> Num.of(c.word(a).inv()) } }
            Token.NEGF -> arguments(1)[0].let { a -> Node { c -> c.fit(Num.of(-c.word(a).toLong())) } }
            Token.PT -> curve { Stats.normalBelow(it) }
            Token.QT -> curve { Math.abs(Stats.normalBelow(it) - 0.5) }
            Token.RT -> curve { Stats.normalBelow(-it) }
            Token.SQRTF -> real { x, _ -> Ops.sqrt(x) }
            Token.CBRTF -> real { x, _ -> Ops.root(x, Num.of(3)) }
            Token.ABSF -> arguments(1)[0].let { a -> Node { c -> Ops.abs(a.eval(c)) } }
            Token.TENF -> real { x, _ -> Ops.pow(Num.of(10), x) }
            Token.EPOWF -> real { x, _ -> exp(x) }
            Token.INTF -> arguments(3, 4).let { a -> Node { c -> Numeric.integrate(c, a[0], a[1].num(c), a[2].num(c)) } }
            Token.DERF -> arguments(2, 3).let { a -> Node { c -> Numeric.derivative(c, a[0], a[1].num(c)) } }
            Token.SUMF -> arguments(3).let { a -> Node { c -> Numeric.sum(c, a[0], a[1].num(c), a[2].num(c)) } }
            else -> fail()
        }
    }

    /** Parses a template slot as its own complete expression. */
    private fun slot(t: Template, n: Int): Node {
        val p = Parser(t.slots[n], mode, base)
        return p.expression().also { if (p.i < p.row.items.size) p.fail() }
    }

    /** What each template does. s holds its slots, numbered as in [Shape]. */
    private fun template(t: Template, at: Int): Node {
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
        /** The letters that hold a value. */
        val VARIABLES = listOf(Token.A, Token.B, Token.C, Token.D, Token.X, Token.Y, Token.M)

        /** Reads a whole input line, which may hold several statements separated by colons. */
        fun parse(row: Row, mode: Mode = Mode.COMP, base: Base = Base.DEC): List<Statement> {
            val p = Parser(row, mode, base)
            val out = mutableListOf(p.statement())
            while (p.accept(Token.COLON)) out += p.statement()
            if (p.i < row.items.size) p.fail()
            return out
        }

        private fun ln(x: Num) = if (x.decimal <= 0) mathError() else Num.of(Math.log(x.decimal))
        private fun log10(x: Num) = if (x.decimal <= 0) mathError() else Num.of(Math.log10(x.decimal))
        private fun exp(x: Num) = Num.of(Math.exp(x.decimal))
        private fun logBase(b: Num, x: Num): Num {
            if (b.decimal <= 0 || b.decimal == 1.0 || x.decimal <= 0) mathError()
            return Num.of(Math.log(x.decimal) / Math.log(b.decimal))
        }
    }
}
