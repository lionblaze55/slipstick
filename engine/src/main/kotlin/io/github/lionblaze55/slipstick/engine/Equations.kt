package io.github.lionblaze55.slipstick.engine

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sqrt

/** Solvers behind the EQN mode. */
object Equations {
    /**
     * Solves simultaneous equations. Each row holds the coefficients followed by the right-hand side.
     *
     * Gauss-Jordan elimination: for each unknown, take the row where it is largest and subtract that row
     * from the others until the unknown is left in only one. No solution or too many is a Math ERROR.
     */
    fun linear(rows: List<List<Num>>): List<Num> {
        val n = rows.size
        val m = rows.map { it.toMutableList() }.toMutableList()
        for (c in 0 until n) {
            val best = (c until n).maxBy { abs(m[it][c].decimal) }
            // Leftovers around 1e-13 of the original size are rounding, not a usable pivot.
            val scale = rows.maxOf { r -> abs(r[c].decimal) }
            if (m[best][c].isZero || m[best][c].exact == null && abs(m[best][c].decimal) < scale * 1e-13) mathError()
            java.util.Collections.swap(m, c, best)
            for (r in 0 until n) if (r != c && !m[r][c].isZero) {
                val k = Ops.div(m[r][c], m[c][c])
                for (j in c..n) m[r][j] = Ops.sub(m[r][j], Ops.mul(k, m[c][j]))
            }
        }
        return List(n) { Ops.div(m[it][n], m[it][it]) }
    }

    /** Roots of ax²+bx+c, largest first. A repeated root is listed once. */
    fun quadratic(a: Num, b: Num, c: Num): List<Value> {
        if (a.isZero) mathError()
        val disc = Ops.sub(Ops.mul(b, b), Ops.mul(Num.of(4), Ops.mul(a, c)))
        val twoA = Ops.mul(Num.of(2), a)
        val mid = Ops.div(Ops.neg(b), twoA)
        if (disc.isZero) return listOf(mid)
        val half = Ops.abs(Ops.div(Ops.sqrt(Ops.abs(disc) as Num), twoA)) as Num
        if (disc.decimal < 0) return listOf(Complex(mid, half), Complex(mid, Ops.neg(half)))
        return listOf(Ops.add(mid, half), Ops.sub(mid, half))
    }

    /** Roots of ax³+bx²+cx+d. Looks for an exact fraction root first so tidy answers stay tidy. */
    fun cubic(a: Num, b: Num, c: Num, d: Num): List<Value> {
        if (a.isZero) mathError()
        val first = rationalRoot(a, b, c, d) ?: Num.of(realRoot(a.decimal, b.decimal, c.decimal, d.decimal))
        // Divide out the known root, leaving a quadratic.
        val b2 = Ops.add(b, Ops.mul(a, first))
        val c2 = Ops.add(c, Ops.mul(b2, first))
        val rest = quadratic(a, b2, c2)
        val all = (listOf<Value>(first) + rest)
        val reals = all.filterIsInstance<Num>().sortedByDescending { it.decimal }
            .fold(emptyList<Num>()) { l, x -> if (l.any { near(it.decimal, x.decimal) }) l else l + x }
        return reals + all.filterIsInstance<Complex>()
    }

    /** Whether two roots are the same one found twice. */
    private fun near(p: Double, q: Double) = abs(p - q) <= 1e-9 * maxOf(1.0, abs(p))

    /**
     * A root that is an exact fraction, or null. Finds the decimal root, takes the fraction closest to it,
     * and keeps that only if it makes the equation exactly 0.
     */
    private fun rationalRoot(a: Num, b: Num, c: Num, d: Num): Num? {
        if (listOf(a, b, c, d).any { it.exact?.fraction == null }) return null
        for (x in realRoots(a.decimal, b.decimal, c.decimal, d.decimal)) {
            val q = Formatter.nearestFraction(x, 1e-9, 1_000_000) ?: continue
            val n = Num.of(Exact.of(q))
            val y = Ops.add(Ops.mul(Ops.add(Ops.mul(Ops.add(Ops.mul(a, n), b), n), c), n), d)
            if (y.exact?.isZero == true) return n
        }
        return null
    }

    private fun realRoot(a: Double, b: Double, c: Double, d: Double) = realRoots(a, b, c, d).first()

    /**
     * Real roots by the trigonometric or Cardano formula, polished with Newton steps.
     *
     * Putting x = y − b/3a turns the equation into y³ + py + q = 0. If disc is positive there is one real root
     * and Cardano's formula gives it. Otherwise there are three and they come from a cosine.
     */
    private fun realRoots(a: Double, b: Double, c: Double, d: Double): List<Double> {
        val p = c / a - b * b / (3 * a * a)
        val q = 2 * b * b * b / (27 * a * a * a) - b * c / (3 * a * a) + d / a
        val shift = -b / (3 * a)
        val disc = q * q / 4 + p * p * p / 27
        val rough = if (disc > 0) {
            val s = sqrt(disc)
            // Use the cube root that does not cancel, then get the other from u*v = -p/3.
            val u = Math.cbrt(if (q > 0) -q / 2 - s else -q / 2 + s)
            listOf(u + if (u == 0.0) 0.0 else -p / (3 * u))
        } else if (p == 0.0) {
            listOf(0.0)
        } else {
            val r = 2 * sqrt(-p / 3)
            val t = acos((3 * q / (p * r)).coerceIn(-1.0, 1.0)) / 3
            List(3) { r * cos(t - 2 * Math.PI * it / 3) }
        }
        return rough.map { y ->
            var x = y + shift
            repeat(8) {
                val slope = (3 * a * x + 2 * b) * x + c
                if (slope != 0.0) {
                    val next = x - (((a * x + b) * x + c) * x + d) / slope
                    if (next.isFinite() && abs(next - x) < 1 + abs(x)) x = next
                }
            }
            x
        }
    }
}
