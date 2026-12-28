package io.github.lionblaze55.slipstick.engine

import java.math.BigDecimal
import java.math.RoundingMode

/** Everything an expression needs to look up while it is being evaluated. */
class Context(
    val mode: Mode = Mode.COMP,
    val setup: Setup = Setup(),
    val vars: MutableMap<Tok, Value> = mutableMapOf(),
    val ans: Value = Num.ZERO,
    val matrices: Map<Tok, Mat> = emptyMap(),
    val vectors: Map<Tok, Vect> = emptyMap(),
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
        if (cancelled() || ++steps > 3_000_000) throw CalcError(ErrorKind.TIME_OUT)
    }

    inline fun <T> withVariable(t: Tok, body: () -> T): T {
        val saved = vars[t]
        try {
            return body()
        } finally {
            if (saved == null) vars.remove(t) else vars[t] = saved
        }
    }

    inline fun <T> decimalOnly(body: () -> T): T {
        val saved = exact
        exact = false
        try {
            return body()
        } finally {
            exact = saved
        }
    }

    fun stats(): Stats = statistics ?: syntaxError()

    fun operand(s: Sym): Value {
        val v: Value = when (s.t) {
            Tok.PI -> Num.of(Exact.PI)
            Tok.E -> Num.raw(Math.E)
            Tok.I -> if (mode == Mode.CMPLX) Cplx(Num.ZERO, Num.ONE) else syntaxError()
            Tok.ANS -> ans
            Tok.RAN -> Num.of((Math.random() * 1000).toLong(), 1000)
            Tok.CONST -> Num.raw(CONSTANTS[s.n].value)
            Tok.MATA, Tok.MATB, Tok.MATC, Tok.MATANS -> matrices[s.t] ?: dimensionError()
            Tok.VCTA, Tok.VCTB, Tok.VCTC, Tok.VCTANS -> vectors[s.t] ?: dimensionError()
            in Parser.VARIABLES -> vars[s.t] ?: Num.ZERO
            else -> stats().variable(s.t)
        }
        return if (!exact && v is Num) Num.raw(v.v) else v
    }

    /** In BASE-N everything is a 32-bit whole number. */
    fun fit(v: Value): Value {
        if (mode != Mode.BASE_N) return v
        val n = (v as? Num ?: mathError()).v
        if (n < Int.MIN_VALUE || n > Int.MAX_VALUE) mathError()
        return v
    }

    fun word(n: Node): Int = (fit(n.eval(this)) as Num).toLongStrict().toInt()

    fun divide(a: Value, b: Value): Value {
        if (mode != Mode.BASE_N) return Ops.div(a, b)
        val y = (b as Num).toLongStrict()
        if (y == 0L) mathError()
        return fit(Num.of((a as Num).toLongStrict() / y))
    }

    fun power(a: Value, n: Num): Value = when (a) {
        is Num -> Ops.pow(a, n)
        is Cplx, is Mat -> if (n.isInt && Math.abs(n.v) <= 99) Ops.intPower(a, n.v.toInt()) else mathError()
        else -> mathError()
    }

    /** r∠θ as a complex number. */
    fun polar(r: Num, theta: Num): Value {
        if (mode != Mode.CMPLX) syntaxError()
        return Cplx(Ops.mul(r, Trig.cos(theta, angle)), Ops.mul(r, Trig.sin(theta, angle))).simplify()
    }

    fun arg(v: Value): Num = when (v) {
        is Num -> Trig.atan2(Num.ZERO, v, angle)
        is Cplx -> Trig.atan2(v.im, v.re, angle)
        else -> mathError()
    }

    fun toPolar(x: Num, y: Num): PairValue =
        PairValue(Ops.sqrt(Ops.add(Ops.mul(x, x), Ops.mul(y, y))), Trig.atan2(y, x, angle), true)

    fun toRect(r: Num, theta: Num): PairValue {
        if (r.v < 0) mathError()
        return PairValue(Ops.mul(r, Trig.cos(theta, angle)), Ops.mul(r, Trig.sin(theta, angle)), false)
    }

    /** Rnd( rounds to what the current Fix, Sci or Norm setting would show. */
    fun round(v: Value): Value = when (v) {
        is Num -> roundReal(v)
        is Cplx -> Cplx(roundReal(v.re), roundReal(v.im)).simplify()
        else -> mathError()
    }

    private fun roundReal(n: Num): Num {
        val b = BigDecimal.valueOf(n.v)
        val r = when (setup.style) {
            NumberStyle.FIX -> b.setScale(setup.digits, RoundingMode.HALF_UP)
            NumberStyle.SCI -> b.round(java.math.MathContext(if (setup.digits == 0) 10 else setup.digits, RoundingMode.HALF_UP))
            NumberStyle.NORM -> b.round(java.math.MathContext(10, RoundingMode.HALF_UP))
        }
        return Num.parse(r.toPlainString(), 0)
    }
}
