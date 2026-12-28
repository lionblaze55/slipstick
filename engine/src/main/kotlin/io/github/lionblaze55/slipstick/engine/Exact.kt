package io.github.lionblaze55.slipstick.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.util.TreeMap

private val B0 = BigInteger.ZERO
private val B1 = BigInteger.ONE
private val MC = MathContext(34)

/** A fraction in lowest terms. The denominator is always positive. */
class Rat private constructor(val n: BigInteger, val d: BigInteger) {
    val isZero get() = n.signum() == 0
    val isInt get() = d == B1
    val sign get() = n.signum()

    operator fun plus(o: Rat) = of(n * o.d + o.n * d, d * o.d)
    operator fun minus(o: Rat) = of(n * o.d - o.n * d, d * o.d)
    operator fun times(o: Rat) = of(n * o.n, d * o.d)
    operator fun div(o: Rat) = of(n * o.d, d * o.n)
    operator fun unaryMinus() = Rat(n.negate(), d)

    fun big(): BigDecimal = BigDecimal(n).divide(BigDecimal(d), MC)

    /** True while the numbers are small enough to be worth carrying around exactly. */
    fun fits() = n.bitLength() <= 160 && d.bitLength() <= 160

    override fun equals(other: Any?) = other is Rat && n == other.n && d == other.d
    override fun hashCode() = n.hashCode() * 31 + d.hashCode()
    override fun toString() = if (isInt) "$n" else "$n/$d"

    companion object {
        val ZERO = Rat(B0, B1)
        val ONE = Rat(B1, B1)

        fun of(n: BigInteger, d: BigInteger): Rat {
            if (d.signum() == 0) mathError()
            val g = n.gcd(d).let { if (d.signum() < 0) it.negate() else it }
            return Rat(n / g, d / g)
        }

        fun of(n: Long, d: Long = 1) = of(BigInteger.valueOf(n), BigInteger.valueOf(d))

        fun of(x: BigDecimal): Rat =
            if (x.scale() <= 0) Rat(x.toBigIntegerExact(), B1) else of(x.unscaledValue(), BigInteger.TEN.pow(x.scale()))
    }
}

/**
 * An exact number of the form (q1*sqrt(r1) + q2*sqrt(r2) + ...) * pi^k.
 *
 * This is what lets the display show 1/3, 2+√3 or 5/6 π instead of a decimal. Each key of [terms] is a
 * square-free radicand (1 means a plain fraction). Anything that stops fitting this shape returns null from
 * the operations below, and the calculation simply carries on in decimal.
 */
class Exact private constructor(val terms: TreeMap<Long, Rat>, val pi: Int) {
    val isZero get() = terms.isEmpty()

    /** The value as a plain fraction, or null if roots or pi are involved. */
    val rat: Rat?
        get() = when {
            isZero -> Rat.ZERO
            pi == 0 && terms.size == 1 && terms.firstKey() == 1L -> terms.firstEntry()!!.value
            else -> null
        }

    /** The fraction q when the value is q*pi, or null. */
    val piRat: Rat? get() = if (pi == 1 && terms.size == 1 && terms.firstKey() == 1L) terms.firstEntry()!!.value else null

    fun toDouble(): Double {
        var sum = BigDecimal.ZERO
        for ((r, q) in terms) sum = sum.add(if (r == 1L) q.big() else q.big().multiply(sqrtBig(r), MC), MC)
        if (pi != 0) repeat(kotlin.math.abs(pi)) { sum = if (pi > 0) sum.multiply(PI_BIG, MC) else sum.divide(PI_BIG, MC) }
        return sum.round(MC15).toDouble()
    }

    operator fun unaryMinus() = Exact(TreeMap(terms.mapValues { -it.value }), pi)

    fun add(o: Exact): Exact? {
        if (isZero) return o
        if (o.isZero) return this
        if (pi != o.pi) return null
        val m = TreeMap(terms)
        for ((r, q) in o.terms) m[r] = (m[r] ?: Rat.ZERO) + q
        return make(m, pi)
    }

    fun mul(o: Exact): Exact? {
        if (isZero || o.isZero) return ZERO
        val m = TreeMap<Long, Rat>()
        for ((r1, q1) in terms) for ((r2, q2) in o.terms) {
            val g = gcd(r1, r2)
            val a = r1 / g
            val b = r2 / g
            if (b != 0L && a > MAX_RADICAND / b) return null
            m[a * b] = (m[a * b] ?: Rat.ZERO) + q1 * q2 * Rat.of(g)
        }
        return make(m, pi + o.pi)
    }

    /** 1/x, clearing roots from the denominator. Handles one or two terms. */
    fun inverse(): Exact? {
        if (isZero) mathError()
        val (r1, q1) = terms.firstEntry()!!.toPair()
        if (terms.size == 1) return make(TreeMap(mapOf(r1 to Rat.ONE / (q1 * Rat.of(r1)))), -pi)
        if (terms.size != 2) return null
        val (r2, q2) = terms.lastEntry()!!.toPair()
        val den = q1 * q1 * Rat.of(r1) - q2 * q2 * Rat.of(r2)
        return make(TreeMap(mapOf(r1 to q1 / den, r2 to -(q2 / den))), -pi)
    }

    override fun equals(other: Any?) = other is Exact && pi == other.pi && terms == other.terms
    override fun hashCode() = terms.hashCode() + pi
    override fun toString() = terms.entries.joinToString("+") { "${it.value}√${it.key}" } + if (pi != 0) "π^$pi" else ""

    companion object {
        private const val MAX_RADICAND = 1_000_000_000L
        private val PI_BIG = BigDecimal("3.141592653589793238462643383279502884")
        val ZERO = Exact(TreeMap(), 0)
        val PI = Exact(TreeMap(mapOf(1L to Rat.ONE)), 1)

        fun of(q: Rat) = if (q.isZero) ZERO else Exact(TreeMap(mapOf(1L to q)), 0)
        fun of(n: Long, d: Long = 1) = of(Rat.of(n, d))
        fun piTimes(q: Rat) = if (q.isZero) ZERO else Exact(TreeMap(mapOf(1L to q)), 1)

        /** Builds a sum of (coefficient, radicand) pairs over a common denominator. */
        fun surd(den: Long, vararg parts: Pair<Long, Long>): Exact =
            make(TreeMap(parts.associate { (q, r) -> r to Rat.of(q, den) }), 0)!!

        /** Exact square root of a non-negative fraction, or null when the radicand is too large. */
        fun sqrt(q: Rat): Exact? {
            if (q.isZero) return ZERO
            if (q.sign < 0) return null
            val m = q.n * q.d
            if (m.bitLength() > 62) {
                // Too big to factor, but a perfect square is still fine.
                val s = isqrt(m)
                return if (s * s == m) of(Rat.of(s, q.d)) else null
            }
            val (out, inside) = squareFree(m.toLong()) ?: return null
            return make(TreeMap(mapOf(inside to Rat.of(BigInteger.valueOf(out), q.d))), 0)
        }

        private fun make(m: TreeMap<Long, Rat>, pi: Int): Exact? {
            m.values.removeAll { it.isZero }
            if (m.isEmpty()) return ZERO
            if (m.size > 4 || pi !in -2..2 || m.values.any { !it.fits() } || m.lastKey() > MAX_RADICAND) return null
            return Exact(m, pi)
        }

        /** n = out² * inside with inside square-free. Null when n is too awkward to factor quickly. */
        private fun squareFree(n: Long): Pair<Long, Long>? {
            var rest = n
            var out = 1L
            var inside = 1L
            var p = 2L
            while (p * p <= rest && p <= 100_000) {
                var k = 0
                while (rest % p == 0L) { rest /= p; k++ }
                repeat(k / 2) { out *= p }
                if (k % 2 == 1) inside *= p
                p += if (p == 2L) 1 else 2
            }
            val s = Math.round(kotlin.math.sqrt(rest.toDouble()))
            if (s * s == rest) out *= s else if (inside > MAX_RADICAND / rest) return null else inside *= rest
            return out to inside
        }

        private fun isqrt(n: BigInteger): BigInteger {
            var x = B1.shiftLeft((n.bitLength() + 1) / 2)
            while (true) {
                val y = (x + n / x).shiftRight(1)
                if (y >= x) return x
                x = y
            }
        }

        /** Square root to about 30 digits: one double estimate sharpened by a Newton step. */
        private fun sqrtBig(n: Long): BigDecimal {
            val b = BigDecimal(n)
            val x = BigDecimal(kotlin.math.sqrt(n.toDouble()))
            return x.add(b.divide(x, MC), MC).divide(BigDecimal(2), MC)
        }

        fun gcd(a: Long, b: Long): Long = if (b == 0L) kotlin.math.abs(a) else gcd(b, a % b)
    }
}
