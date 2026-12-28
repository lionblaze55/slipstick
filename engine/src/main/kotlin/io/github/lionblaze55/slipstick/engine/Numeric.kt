package io.github.lionblaze55.slipstick.engine

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.max

/**
 * Integrals, derivatives, sums and equation solving. X is always the variable, except in [solve].
 *
 * These try the function at many places and work with decimals only. A result that turns out to be a tidy
 * fraction or root is recognised afterwards, in [Formatter.guess].
 *
 * The tolerances are a balance between right digits and time. If you change one, run the tests: the 420
 * answers in golden.tsv include integrals and derivatives.
 */
object Numeric {
    /** The value of [f] at [x]. [Context.tick] lets AC stop it and limits how often this can happen. */
    private fun sample(c: Context, f: Node, x: Double, t: Token = Token.X): Double {
        c.tick()
        c.vars[t] = Num.raw(x)
        return f.num(c).decimal
    }

    /** Trims the digits that a numeric method cannot be trusted with. */
    private fun trim(x: Double, digits: Int) = Num.of(BigDecimal.valueOf(round15(x)).round(MathContext(digits)).toDouble())

    // Gauss-Kronrod nodes and weights on [-1, 1], from the tables that are published for it. XK holds the 15
    // places to try the function (they are symmetric, so only half are listed), WK their weights, and WG the
    // weights of the 7-point rule that uses every second place.
    private val XK = doubleArrayOf(
        0.991455371120812639206854697526329, 0.949107912342758524526189684047851, 0.864864423359769072789712788640926,
        0.741531185599394439863864773280788, 0.586087235467691130294144838258730, 0.405845151377397166906606412076961,
        0.207784955007898467600689403773245, 0.0,
    )
    private val WK = doubleArrayOf(
        0.022935322010529224963732008058970, 0.063092092629978553290700663189204, 0.104790010322250183839876322541518,
        0.140653259715525918745189590510238, 0.169004726639267902826583426598550, 0.190350578064785409913256402421014,
        0.204432940075298892414161999234649, 0.209482141084727828012999174891714,
    )
    private val WG = doubleArrayOf(
        0.129484966168869693270611432679082, 0.279705391489276667901467771423780,
        0.381830050505118944950369775488975, 0.417959183673469387755102040816327,
    )

    /**
     * The integral of [f] from [lo] to [hi], by adaptive Gauss-Kronrod quadrature.
     *
     * rule() works out one piece twice from the same 15 values, once as a 15-point and once as a 7-point
     * rule. The difference tells how far off it may be. The piece that looks worst is cut in half and
     * done again, until the whole is good to about 12 digits.
     */
    fun integrate(c: Context, f: Node, lo: Num, hi: Num): Num = c.withVariable(Token.X) {
        c.decimalOnly {
            val (a, b) = lo.decimal to hi.decimal
            if (a == b) return Num.ZERO
            class Part(val a: Double, val b: Double, val value: Double, val err: Double)

            fun rule(a: Double, b: Double): Part {
                val mid = (a + b) / 2
                val half = (b - a) / 2
                var k = 0.0
                var g = 0.0
                for (i in XK.indices) {
                    val s = if (XK[i] == 0.0) sample(c, f, mid) else sample(c, f, mid - half * XK[i]) + sample(c, f, mid + half * XK[i])
                    k += WK[i] * s
                    if (i % 2 == 1) g += WG[i / 2] * s
                }
                return Part(a, b, k * half, abs((k - g) * half))
            }

            // Keep splitting whichever piece has the largest error estimate.
            val parts = java.util.PriorityQueue<Part>(compareByDescending { it.err })
            val pieces = 4
            for (i in 0 until pieces) parts += rule(a + (b - a) * i / pieces, a + (b - a) * (i + 1) / pieces)
            var rounds = 0
            while (true) {
                val total = parts.sumOf { it.value }
                val err = parts.sumOf { it.err }
                if (err <= 1e-12 * max(abs(total), parts.sumOf { abs(it.value) } * 1e-1) || err < 1e-60) break
                // Splitting further stops helping once pieces are tiny; accept a fair answer, reject a poor one.
                if (++rounds > 4000) if (err <= 1e-6 * max(abs(total), 1e-6)) break else throw CalcError(ErrorKind.TIME_OUT)
                val p = parts.poll()!!
                val m = (p.a + p.b) / 2
                if (m == p.a || m == p.b) { parts += Part(p.a, p.b, p.value, 0.0); continue }
                parts += rule(p.a, m)
                parts += rule(m, p.b)
            }
            val scale = parts.sumOf { abs(it.value) }
            val total = parts.sumOf { it.value }
            // An integral that cancels to nothing leaves rounding dust behind.
            if (abs(total) < scale * 1e-13) Num.ZERO else trim(total, 12)
        }
    }

    /**
     * The derivative of [f] at [at], by central differences with Richardson extrapolation (Ridders' method).
     *
     * It takes the slope between x−h and x+h for smaller and smaller h, each 1.4 times smaller than the
     * last. The table t combines them so that the errors cancel, and the entry that changed least is the
     * answer. 1.96 is 1.4², because the error shrinks with h². It starts with three sizes of h in case the
     * largest reaches a place where the function has no value.
     */
    fun derivative(c: Context, f: Node, at: Num): Num = c.withVariable(Token.X) {
        c.decimalOnly {
            val x = at.decimal
            sample(c, f, x)
            var best = 0.0
            var err = Double.MAX_VALUE
            var biggest = 0.0
            for (start in doubleArrayOf(0.1, 0.01, 0.001)) {
                try {
                    val n = 10
                    var h = start * max(abs(x), 1.0)
                    val t = Array(n) { DoubleArray(n) }
                    for (i in 0 until n) {
                        val up = sample(c, f, x + h)
                        val down = sample(c, f, x - h)
                        biggest = max(biggest, max(abs(up), abs(down)))
                        t[0][i] = (up - down) / (2 * h)
                        var k = 1.96
                        for (j in 1..i) {
                            t[j][i] = (t[j - 1][i] * k - t[j - 1][i - 1]) / (k - 1)
                            k *= 1.96
                            val e = max(abs(t[j][i] - t[j - 1][i]), abs(t[j][i] - t[j - 1][i - 1]))
                            if (e <= err) { err = e; best = t[j][i] }
                        }
                        if (i > 0 && abs(t[i][i] - t[i - 1][i - 1]) >= 2 * err) break
                        h /= 1.4
                    }
                } catch (e: CalcError) {
                    // The step left the function's domain; a smaller one may not.
                    if (e.kind != ErrorKind.MATH) throw e
                }
            }
            if (err == Double.MAX_VALUE || err > 1e-3 * max(1.0, abs(best))) mathError()
            if (abs(best) < biggest * 1e-13) Num.ZERO else trim(best, 11)
        }
    }

    /** Σ: adds up [f] for each whole number from [from] to [to]. Exact as long as the terms are. */
    fun sum(c: Context, f: Node, from: Num, to: Num): Num = c.withVariable(Token.X) {
        val a = from.toLongStrict()
        val b = to.toLongStrict()
        if (a > b || abs(a) >= 10_000_000_000 || abs(b) >= 10_000_000_000) mathError()
        var total = Num.ZERO
        for (i in a..b) {
            c.tick()
            c.vars[Token.X] = Num.of(i).let { if (c.exact) it else Num.raw(it.decimal) }
            total = Ops.add(total, f.num(c))
        }
        total
    }

    /** What SOLVE found. [residual] is the left side minus the right side there, shown as L−R. */
    class Root(val x: Num, val residual: Num)

    /**
     * Finds a value of [t] that makes both sides equal, starting at [guess]. Without a right side it solves
     * left = 0. If Newton's method doesn't get anywhere from there it tries a few other places.
     */
    fun solve(c: Context, left: Node, right: Node?, t: Token, guess: Double): Root = c.withVariable(t) {
        c.decimalOnly {
            fun f(x: Double): Double? = try {
                val l = sample(c, left, x, t)
                if (right == null) l else Ops.sub(Num.raw(l), right.num(c)).decimal
            } catch (e: CalcError) {
                if (e.kind == ErrorKind.MATH) null else throw e
            }

            // If the first guess goes nowhere, try a few others before giving up.
            val starts = listOf(guess, guess + 1, guess - 1, guess * 2 + 0.5, 1.0, -1.0, 10.0, -10.0, 0.1, 100.0, -100.0, 1000.0)
            for (s in starts) newton(s, ::f)?.let { x ->
                val nice = trim(x, 11)
                val best = if (abs(f(nice.decimal) ?: 1.0) <= abs(f(x) ?: 1.0)) nice else Num.raw(x)
                return Root(best, Num.raw(f(best.decimal) ?: 0.0))
            }
            throw CalcError(ErrorKind.CANT_SOLVE)
        }
    }

    /**
     * Newton's method: follow the slope at x down to zero, and repeat from there. Returns null if it gets
     * stuck, for example at a place where the slope is flat.
     */
    private inline fun newton(start: Double, f: (Double) -> Double?): Double? {
        var x = start
        var y = f(x) ?: return null
        repeat(200) {
            if (y == 0.0) return x
            val h = max(abs(x), 1e-3) * 1e-6
            val y1 = f(x + h)
            val y0 = f(x - h)
            val slope = when {
                y1 != null && y0 != null -> (y1 - y0) / (2 * h)
                y1 != null -> (y1 - y) / h
                y0 != null -> (y - y0) / h
                else -> return null
            }
            if (slope == 0.0 || slope.isNaN()) return null
            var step = y / slope
            // Back off when a step overshoots or leaves the function's domain.
            var next = f(x - step)
            var tries = 0
            while ((next == null || abs(next) > abs(y)) && tries++ < 40) { step /= 2; next = f(x - step) }
            if (next == null) return null
            val settled = abs(step) <= 1e-14 * max(abs(x), 1e-10)
            if (abs(next) >= abs(y) && !settled) {
                // No more progress: fine if we are already on the root to working precision.
                return if (abs(y / slope) <= 1e-9 * max(abs(x), 1e-3)) x else null
            }
            x -= step
            y = next
            if (settled) return if (abs(y) <= 1e-9 * max(1.0, abs(slope * x))) x else null
        }
        return null
    }
}
