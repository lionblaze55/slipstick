package io.github.lionblaze55.slipstick.engine

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Everything an expression needs to look up while it is being evaluated.
 *
 * [Calculator.context] makes a new one for each calculation. It also has the operations that depend on the
 * mode or the setup, such as division in BASE-N or the angle in Pol(.
 */
class Context(
    val mode: Mode = Mode.COMP,
    val setup: Setup = Setup(),
    val vars: MutableMap<Token, Value> = mutableMapOf(),
    val ans: Value = Num.ZERO,
    val matrices: Map<Token, Matrix> = emptyMap(),
    val vectors: Map<Token, Vector> = emptyMap(),
    val statistics: Stats? = null,
    /** Polled during long calculations; returning true abandons them. */
    val cancelled: () -> Boolean = { false },
) {
    val angle get() = setup.angle

    /** Switched off while sampling a function many times, where exact forms would only cost time. */
    var exact = true
    private var steps = 0

    /** Called once per sample by the numeric routines, so AC can interrupt them and nothing runs forever. */
    fun tick() {
        // Three million samples take a few seconds on a phone.
        if (cancelled() || ++steps > 3_000_000) throw CalcError(ErrorKind.TIME_OUT)
    }

    /** Runs [body], which may change [t], and puts the old value back. Integrals and sums use X this way. */
    inline fun <T> withVariable(t: Token, body: () -> T): T {
        val saved = vars[t]
        try {
            return body()
        } finally {
            if (saved == null) vars.remove(t) else vars[t] = saved
        }
    }

    /** Runs [body] without exact forms. */
    inline fun <T> decimalOnly(body: () -> T): T {
        val saved = exact
        exact = false
        try {
            return body()
        } finally {
            exact = saved
        }
    }

    /** The STAT results. A Syntax ERROR in other modes. */
    fun stats(): Stats = statistics ?: syntaxError()

    /** The value of a letter, constant, matrix, STAT result and so on. */
    fun operand(s: Symbol): Value {
        val v: Value = when (s.token) {
            Token.PI -> Num.of(Exact.PI)
            Token.E -> Num.raw(Math.E)
            Token.I -> if (mode == Mode.CMPLX) Complex(Num.ZERO, Num.ONE) else syntaxError()
            Token.ANS -> ans
            Token.RAN -> Num.of((Math.random() * 1000).toLong(), 1000)
            Token.CONST -> Num.raw(CONSTANTS[s.entry].value)
            Token.MATA, Token.MATB, Token.MATC, Token.MATANS -> matrices[s.token] ?: dimensionError()
            Token.VCTA, Token.VCTB, Token.VCTC, Token.VCTANS -> vectors[s.token] ?: dimensionError()
            in Parser.VARIABLES -> vars[s.token] ?: Num.ZERO
            else -> stats().variable(s.token)
        }
        return if (!exact && v is Num) Num.raw(v.decimal) else v
    }

    /** In BASE-N everything is a 32-bit whole number. */
    fun fit(v: Value): Value {
        if (mode != Mode.BASE_N) return v
        val n = (v as? Num ?: mathError()).decimal
        if (n < Int.MIN_VALUE || n > Int.MAX_VALUE) mathError()
        return v
    }

    /** A value as a 32-bit whole number, for and, or, Not( and so on. */
    fun word(n: Node): Int = (fit(n.eval(this)) as Num).toLongStrict().toInt()

    /** ÷. In BASE-N the remainder is dropped. */
    fun divide(a: Value, b: Value): Value {
        if (mode != Mode.BASE_N) return Ops.div(a, b)
        val y = (b as Num).toLongStrict()
        if (y == 0L) mathError()
        return fit(Num.of((a as Num).toLongStrict() / y))
    }

    /** Powers. Complex numbers and matrices only take whole-number ones. */
    fun power(a: Value, n: Num): Value = when (a) {
        is Num -> Ops.pow(a, n)
        is Complex, is Matrix -> if (n.isInt && Math.abs(n.decimal) <= 99) Ops.intPower(a, n.decimal.toInt()) else mathError()
        else -> mathError()
    }

    /** r∠θ as a complex number. */
    fun polar(r: Num, theta: Num): Value {
        if (mode != Mode.CMPLX) syntaxError()
        return Complex(Ops.mul(r, Trig.cos(theta, angle)), Ops.mul(r, Trig.sin(theta, angle))).simplify()
    }

    /** arg(: the angle of a complex number. */
    fun arg(v: Value): Num = when (v) {
        is Num -> Trig.atan2(Num.ZERO, v, angle)
        is Complex -> Trig.atan2(v.im, v.re, angle)
        else -> mathError()
    }

    /** Pol(. */
    fun toPolar(x: Num, y: Num): ValuePair =
        ValuePair(Ops.sqrt(Ops.add(Ops.mul(x, x), Ops.mul(y, y))), Trig.atan2(y, x, angle), true)

    /** Rec(. */
    fun toRect(r: Num, theta: Num): ValuePair {
        if (r.decimal < 0) mathError()
        return ValuePair(Ops.mul(r, Trig.cos(theta, angle)), Ops.mul(r, Trig.sin(theta, angle)), false)
    }

    /** Rnd( rounds to what the current Fix, Sci or Norm setting would show. */
    fun round(v: Value): Value = when (v) {
        is Num -> roundReal(v)
        is Complex -> Complex(roundReal(v.re), roundReal(v.im)).simplify()
        else -> mathError()
    }

    private fun roundReal(n: Num): Num {
        val b = BigDecimal.valueOf(n.decimal)
        val r = when (setup.style) {
            NumberStyle.FIX -> b.setScale(setup.digits, RoundingMode.HALF_UP)
            NumberStyle.SCI -> b.round(java.math.MathContext(if (setup.digits == 0) 10 else setup.digits, RoundingMode.HALF_UP))
            NumberStyle.NORM -> b.round(java.math.MathContext(10, RoundingMode.HALF_UP))
        }
        return Num.parse(r.toPlainString(), 0)
    }
}
