package io.github.lionblaze55.slipstick.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/** The STAT types, in menu order. */
enum class StatType(val label: String) {
    ONE_VAR("1-VAR"), LINEAR("A+BX"), QUADRATIC("_+CX²"), LOG("ln X"),
    EXP("e^X"), AB_EXP("A•B^X"), POWER("A•X^B"), INVERSE("1/X");

    val paired get() = this != ONE_VAR
}

/** Sums, averages and regression over the data in the STAT editor. */
class Stats(private val type: StatType, private val x: List<Num>, private val y: List<Num>, private val freq: List<Num>) {
    private fun total(f: (Int) -> Num): Num = x.indices.fold(Num.ZERO) { s, i -> Ops.add(s, Ops.mul(f(i), freq[i])) }
    private fun p(a: Num, n: Int): Num = Ops.intPower(a, n) as Num

    private val n by lazy { total { Num.ONE } }
    private val sx by lazy { total { x[it] } }
    private val sx2 by lazy { total { p(x[it], 2) } }
    private val sy by lazy { total { y[it] } }
    private val sy2 by lazy { total { p(y[it], 2) } }
    private val sxy by lazy { total { Ops.mul(x[it], y[it]) } }
    private val sx3 by lazy { total { p(x[it], 3) } }
    private val sx2y by lazy { total { Ops.mul(p(x[it], 2), y[it]) } }
    private val sx4 by lazy { total { p(x[it], 4) } }

    /** Sum of squared distances from the mean. */
    private fun spread(sum: Num, squares: Num) = Ops.sub(squares, Ops.div(Ops.mul(sum, sum), n))

    private fun deviation(sum: Num, squares: Num, sample: Boolean): Num =
        Ops.sqrt(Ops.div(spread(sum, squares), if (sample) Ops.sub(n, Num.ONE) else n))

    fun variable(t: Tok): Num {
        if (t in PAIRED && !type.paired) syntaxError()
        if (x.isEmpty()) mathError()
        return when (t) {
            Tok.S_N -> n
            Tok.S_X -> sx
            Tok.S_X2 -> sx2
            Tok.S_Y -> sy
            Tok.S_Y2 -> sy2
            Tok.S_XY -> sxy
            Tok.S_X3 -> sx3
            Tok.S_X2Y -> sx2y
            Tok.S_X4 -> sx4
            Tok.S_MX -> Ops.div(sx, n)
            Tok.S_MY -> Ops.div(sy, n)
            Tok.S_SX -> deviation(sx, sx2, false)
            Tok.S_SX1 -> deviation(sx, sx2, true)
            Tok.S_SY -> deviation(sy, sy2, false)
            Tok.S_SY1 -> deviation(sy, sy2, true)
            Tok.S_MINX -> x.minBy { it.v }
            Tok.S_MAXX -> x.maxBy { it.v }
            Tok.S_MINY -> y.minBy { it.v }
            Tok.S_MAXY -> y.maxBy { it.v }
            Tok.S_A -> fit.a
            Tok.S_B -> fit.b
            Tok.S_C -> fit.c ?: syntaxError()
            Tok.S_R -> fit.r ?: syntaxError()
            else -> syntaxError()
        }
    }

    private class Fit(val a: Num, val b: Num, val c: Num?, val r: Num?)

    private val fit: Fit by lazy {
        when (type) {
            StatType.ONE_VAR -> syntaxError()
            StatType.QUADRATIC -> quadratic()
            StatType.LINEAR -> line(x, y)
            // The other curves are straight lines once X, Y or both are transformed.
            StatType.LOG -> line(x.map(::log), y)
            StatType.EXP -> line(x, y.map(::log)).let { Fit(Num.of(exp(it.a.v)), it.b, null, it.r) }
            StatType.AB_EXP -> line(x, y.map(::log)).let { Fit(Num.of(exp(it.a.v)), Num.of(exp(it.b.v)), null, it.r) }
            StatType.POWER -> line(x.map(::log), y.map(::log)).let { Fit(Num.of(exp(it.a.v)), it.b, null, it.r) }
            StatType.INVERSE -> line(x.map { Ops.div(Num.ONE, it) }, y)
        }
    }

    private fun log(a: Num) = if (a.v <= 0) mathError() else Num.raw(ln(a.v))

    private fun line(u: List<Num>, v: List<Num>): Fit {
        val su = total { u[it] }
        val sv = total { v[it] }
        val suu = spread(su, total { p(u[it], 2) })
        val svv = spread(sv, total { p(v[it], 2) })
        val suv = Ops.sub(total { Ops.mul(u[it], v[it]) }, Ops.div(Ops.mul(su, sv), n))
        val b = Ops.div(suv, suu)
        val a = Ops.div(Ops.sub(sv, Ops.mul(b, su)), n)
        val r = if (svv.isZero) null else Num.of(suv.v / sqrt(suu.v * svv.v))
        return Fit(a, b, null, r)
    }

    private fun quadratic(): Fit {
        val s = Equations.linear(
            listOf(
                listOf(n, sx, sx2, sy),
                listOf(sx, sx2, sx3, sxy),
                listOf(sx2, sx3, sx4, sx2y),
            )
        )
        return Fit(s[0], s[1], s[2], null)
    }

    /** x̂ and ŷ: reads a value off the fitted curve. */
    fun estimate(t: Tok, v: Double): Num {
        val a = fit.a.v
        val b = fit.b.v
        if (type == StatType.QUADRATIC) {
            val c = fit.c!!.v
            if (t == Tok.YHAT) return Num.of(a + b * v + c * v * v)
            val root = sqrt(b * b - 4 * c * (a - v))
            return Num.of(if (t == Tok.XHAT2) (-b - root) / (2 * c) else (-b + root) / (2 * c))
        }
        if (t == Tok.XHAT1 || t == Tok.XHAT2) syntaxError()
        val forward = t == Tok.YHAT
        return Num.of(
            when (type) {
                StatType.LINEAR -> if (forward) a + b * v else (v - a) / b
                StatType.LOG -> if (forward) a + b * ln(v) else exp((v - a) / b)
                StatType.EXP -> if (forward) a * exp(b * v) else ln(v / a) / b
                StatType.AB_EXP -> if (forward) a * Math.pow(b, v) else ln(v / a) / ln(b)
                StatType.POWER -> if (forward) a * Math.pow(v, b) else Math.pow(v / a, 1 / b)
                StatType.INVERSE -> if (forward) a + b / v else b / (v - a)
                else -> syntaxError()
            }
        )
    }

    /** ▸t: how many standard deviations a value sits from the mean. */
    fun standardize(v: Double): Num = Num.of((v - variable(Tok.S_MX).v) / variable(Tok.S_SX).v)

    companion object {
        private val PAIRED = setOf(
            Tok.S_Y, Tok.S_Y2, Tok.S_XY, Tok.S_X3, Tok.S_X2Y, Tok.S_X4, Tok.S_MY, Tok.S_SY, Tok.S_SY1,
            Tok.S_MINY, Tok.S_MAXY, Tok.S_A, Tok.S_B, Tok.S_C, Tok.S_R,
        )

        /** Area under the standard normal curve to the left of [t]. */
        fun normalBelow(t: Double): Double {
            if (abs(t) > 38) return if (t > 0) 1.0 else 0.0
            val density = exp(-t * t / 2) / sqrt(2 * Math.PI)
            if (abs(t) < 5) {
                // Series around zero.
                var term = t
                var sum = t
                var k = 1
                while (abs(term) > 1e-18 * abs(sum) && k < 400) { term *= t * t / (2 * k + 1); sum += term; k++ }
                return 0.5 + density * sum
            }
            // Continued fraction for the tails.
            val z = abs(t)
            var cf = 0.0
            for (k in 60 downTo 1) cf = k / (z + cf)
            val tail = density / (z + cf)
            return if (t > 0) 1 - tail else tail
        }
    }
}
