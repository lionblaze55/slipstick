package io.github.lionblaze55.slipstick.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import kotlin.math.abs

/** The calculator works to 15 significant digits internally and shows 10. */
val MC15 = MathContext(15)

/** Rounds to 15 significant digits and applies the calculator's range: overflow is an error, underflow is zero. */
fun round15(x: Double): Double {
    if (x.isNaN() || abs(x) >= 1e100) mathError()
    if (abs(x) < 1e-99) return 0.0
    return BigDecimal.valueOf(x).round(MC15).toDouble()
}

/** Anything a calculation can produce. */
sealed class Value

/**
 * A real number: always a 15-digit decimal [v], plus the exact form [ex] while one is known.
 * [dms] marks values that should be shown as degrees, minutes and seconds.
 */
class Num private constructor(val v: Double, val ex: Exact?, val dms: Boolean = false) : Value() {
    val isInt get() = abs(v) < 1e15 && v == Math.rint(v)
    val isZero get() = v == 0.0

    fun withDms(on: Boolean) = if (on == dms) this else Num(v, ex, on)

    /** The value as an integer, or an error if it is not one. */
    fun toLongStrict(): Long = if (isInt) v.toLong() else mathError()

    override fun toString() = ex?.toString() ?: v.toString()

    companion object {
        val ZERO = of(0)
        val ONE = of(1)

        /** Decimal only. Used inside integrals and the like, where exact forms would only slow things down. */
        fun raw(x: Double) = Num(round15(x), null)

        /** Result of a transcendental function; whole numbers are kept exact so log(1000) is 3. */
        fun of(x: Double): Num {
            val r = round15(x)
            return if (abs(r) < 1e15 && r == Math.rint(r)) of(r.toLong()) else Num(r, null)
        }

        fun of(n: Int) = of(n.toLong())
        fun of(n: Long) = Num(round15(n.toDouble()), Exact.of(n))
        fun of(n: Long, d: Long) = of(Exact.of(n, d))
        fun of(e: Exact) = Num(round15(e.toDouble()), e)

        /** Parses typed digits such as "12.5" with an optional power of ten. */
        fun parse(digits: String, exp: Int): Num {
            val b = BigDecimal(digits).scaleByPowerOfTen(exp)
            val d = round15(b.toDouble())
            if (abs(exp) > 30) return Num(d, null)
            val r = Rat.of(b)
            return if (r.fits()) Num(d, Exact.of(r)) else Num(d, null)
        }
    }
}

/** A complex number. Only the CMPLX mode creates these. */
class Cplx(val re: Num, val im: Num) : Value() {
    /** Drops back to a real number when there is no imaginary part. */
    fun simplify(): Value = if (im.isZero) re else this
}

class Mat(val rows: Int, val cols: Int, val cells: List<Num>) : Value() {
    operator fun get(r: Int, c: Int) = cells[r * cols + c]

    companion object {
        inline fun build(rows: Int, cols: Int, f: (Int, Int) -> Num) =
            Mat(rows, cols, List(rows * cols) { f(it / cols, it % cols) })
    }
}

class Vect(val items: List<Num>) : Value()

/** Result of Pol( or Rec(, which give two answers and also store them in X and Y. */
class PairValue(val first: Num, val second: Num, val polar: Boolean) : Value()

/** Arithmetic on every kind of value. */
object Ops {
    // ---- Real numbers ----

    fun add(a: Num, b: Num): Num {
        val dms = a.dms || b.dms
        if (a.ex != null && b.ex != null) a.ex.add(b.ex)?.let { return Num.of(it).withDms(dms) }
        return Num.raw(BigDecimal.valueOf(a.v).add(BigDecimal.valueOf(b.v), MC15).toDouble()).withDms(dms)
    }

    fun neg(a: Num): Num = if (a.ex != null) Num.of(-a.ex).withDms(a.dms) else Num.raw(-a.v).withDms(a.dms)
    fun sub(a: Num, b: Num): Num = add(a, neg(b))

    fun mul(a: Num, b: Num): Num {
        val dms = a.dms != b.dms
        if (a.ex != null && b.ex != null) a.ex.mul(b.ex)?.let { return Num.of(it).withDms(dms) }
        return Num.raw(a.v * b.v).withDms(dms)
    }

    fun div(a: Num, b: Num): Num {
        if (b.isZero) mathError()
        val dms = a.dms && !b.dms
        if (a.ex != null && b.ex != null) b.ex.inverse()?.let { a.ex.mul(it) }?.let { return Num.of(it).withDms(dms) }
        return Num.raw(a.v / b.v).withDms(dms)
    }

    fun sqrt(a: Num): Num {
        if (a.v < 0) mathError()
        a.ex?.rat?.let { Exact.sqrt(it) }?.let { return Num.of(it) }
        return Num.raw(kotlin.math.sqrt(a.v))
    }

    /** The n-th root. Odd roots of negative numbers are allowed. */
    fun root(a: Num, n: Num): Num {
        if (n.isZero) mathError()
        if (n.v == 2.0) return sqrt(a)
        if (n.isInt && abs(n.v) <= 1000) {
            val k = abs(n.v).toInt()
            if (a.v < 0 && k % 2 == 0) mathError()
            exactRoot(a, k)?.let { return if (n.v < 0) div(Num.ONE, it) else it }
            if (a.v < 0) return neg(root(neg(a), n))
            if (a.isZero) return if (n.v > 0) Num.ZERO else mathError()
            return Num.raw(if (n.v == 3.0) Math.cbrt(a.v) else Math.pow(a.v, 1 / n.v))
        }
        return pow(a, div(Num.ONE, n))
    }

    private fun exactRoot(a: Num, k: Int): Num? {
        val r = a.ex?.rat ?: return null
        fun whole(b: BigInteger): BigInteger? {
            if (b.bitLength() > 100) return null
            val guess = BigInteger.valueOf(Math.round(Math.pow(b.toDouble(), 1.0 / k)))
            return guess.takeIf { it.pow(k) == b }
        }
        val n = whole(r.n.abs()) ?: return null
        val d = whole(r.d) ?: return null
        return Num.of(Exact.of(Rat.of(if (r.sign < 0) n.negate() else n, d)))
    }

    fun pow(a: Num, b: Num): Num {
        if (a.isZero) return if (b.v > 0) Num.ZERO else mathError()
        if (b.isInt && abs(b.v) <= 400 && a.ex != null) exactPow(a.ex, b.v.toInt())?.let { return Num.of(it) }
        val q = b.ex?.rat
        if (q != null && !q.isInt && q.d.bitLength() <= 10) {
            // A fractional power such as 8^(2/3): take the root first so negative bases and exact answers work.
            val den = q.d.toLong()
            if (den == 2L && a.v > 0) a.ex?.let { return pow(sqrt(a), Num.of(q.n.toLong())) }
            if (a.v < 0) return if (den % 2 == 1L) pow(root(a, Num.of(den)), Num.of(q.n.toLong())) else mathError()
            exactRoot(a, den.toInt())?.let { return pow(it, Num.of(q.n.toLong())) }
        }
        if (a.v < 0 && !b.isInt) mathError()
        return Num.raw(Math.pow(a.v, b.v))
    }

    private fun exactPow(e: Exact, n: Int): Exact? {
        var base = if (n < 0) e.inverse() ?: return null else e
        var k = abs(n)
        var acc: Exact = Exact.of(1)
        while (k > 0) {
            if (k and 1 == 1) acc = acc.mul(base) ?: return null
            k = k shr 1
            if (k > 0) base = base.mul(base) ?: return null
        }
        return acc
    }

    fun factorial(a: Num): Num {
        if (!a.isInt || a.v < 0 || a.v > 69) mathError()
        var b = BigInteger.ONE
        for (i in 2..a.v.toInt()) b *= BigInteger.valueOf(i.toLong())
        return big(b)
    }

    fun permutations(n: Num, r: Num): Num {
        checkCounts(n, r)
        var acc = 1.0
        for (i in 0 until r.v.toLong()) { acc *= n.v - i; if (acc >= 1e100) mathError() }
        return Num.of(acc)
    }

    fun combinations(n: Num, r: Num): Num {
        checkCounts(n, r)
        var acc = BigInteger.ONE
        val k = minOf(r.v, n.v - r.v).toLong()
        for (i in 1..k) {
            acc = acc * BigInteger.valueOf(n.v.toLong() - k + i) / BigInteger.valueOf(i)
            if (acc.bitLength() > 340) mathError()
        }
        return big(acc)
    }

    private fun checkCounts(n: Num, r: Num) {
        if (!n.isInt || !r.isInt || r.v < 0 || n.v < r.v || n.v >= 1e10) mathError()
    }

    private fun big(b: BigInteger): Num {
        val e = Rat.of(b, BigInteger.ONE)
        return if (e.fits()) Num.of(Exact.of(e)) else Num.raw(b.toDouble())
    }

    // ---- Mixed kinds ----

    fun add(a: Value, b: Value): Value = when {
        a is Num && b is Num -> add(a, b)
        a is Mat && b is Mat -> if (a.rows != b.rows || a.cols != b.cols) dimensionError()
            else Mat(a.rows, a.cols, a.cells.zip(b.cells) { x, y -> add(x, y) })
        a is Vect && b is Vect -> if (a.items.size != b.items.size) dimensionError()
            else Vect(a.items.zip(b.items) { x, y -> add(x, y) })
        else -> complex(a, b) { x, y -> Cplx(add(x.re, y.re), add(x.im, y.im)) }
    }

    fun neg(a: Value): Value = when (a) {
        is Num -> neg(a)
        is Cplx -> Cplx(neg(a.re), neg(a.im))
        is Mat -> Mat(a.rows, a.cols, a.cells.map { neg(it) })
        is Vect -> Vect(a.items.map { neg(it) })
        is PairValue -> mathError()
    }

    fun sub(a: Value, b: Value): Value = add(a, neg(b))

    fun mul(a: Value, b: Value): Value = when {
        a is Num && b is Num -> mul(a, b)
        a is Num && b is Mat -> Mat(b.rows, b.cols, b.cells.map { mul(a, it) })
        a is Mat && b is Num -> mul(b, a)
        a is Mat && b is Mat -> {
            if (a.cols != b.rows) dimensionError()
            Mat.build(a.rows, b.cols) { r, c ->
                (0 until a.cols).fold(Num.ZERO) { s, k -> add(s, mul(a[r, k], b[k, c])) }
            }
        }
        a is Num && b is Vect -> Vect(b.items.map { mul(a, it) })
        a is Vect && b is Num -> mul(b, a)
        a is Vect && b is Vect -> cross(a, b)
        else -> complex(a, b) { x, y ->
            Cplx(sub(mul(x.re, y.re), mul(x.im, y.im)), add(mul(x.re, y.im), mul(x.im, y.re)))
        }
    }

    fun div(a: Value, b: Value): Value = when {
        a is Num && b is Num -> div(a, b)
        (a is Mat || a is Vect) && b is Num -> mul(div(Num.ONE, b), a)
        else -> complex(a, b) { x, y ->
            val m = add(mul(y.re, y.re), mul(y.im, y.im))
            Cplx(
                div(add(mul(x.re, y.re), mul(x.im, y.im)), m),
                div(sub(mul(x.im, y.re), mul(x.re, y.im)), m),
            )
        }
    }

    private inline fun complex(a: Value, b: Value, f: (Cplx, Cplx) -> Cplx): Value {
        return f(lift(a), lift(b)).simplify()
    }

    private fun lift(x: Value): Cplx = when (x) {
        is Num -> Cplx(x, Num.ZERO)
        is Cplx -> x
        else -> mathError()
    }

    /** Whole-number powers by repeated multiplication, for complex numbers and matrices. */
    fun intPower(a: Value, n: Int): Value {
        if (n < 0) return intPower(inverse(a), -n)
        if (n == 0) return if (a is Mat) identity(a) else Num.ONE
        var acc = a
        repeat(n - 1) { acc = mul(acc, a) }
        return acc
    }

    fun inverse(a: Value): Value = when (a) {
        is Mat -> invert(a)
        is Vect -> mathError()
        else -> div(Num.ONE, a)
    }

    fun abs(a: Value): Value = when (a) {
        is Num -> if (a.v < 0) neg(a) else a
        is Cplx -> sqrt(add(mul(a.re, a.re), mul(a.im, a.im)))
        is Mat -> Mat(a.rows, a.cols, a.cells.map { abs(it) as Num })
        is Vect -> sqrt(a.items.fold(Num.ZERO) { s, x -> add(s, mul(x, x)) })
        is PairValue -> mathError()
    }

    // ---- Matrices and vectors ----

    private fun identity(a: Mat): Mat {
        if (a.rows != a.cols) dimensionError()
        return Mat.build(a.rows, a.cols) { r, c -> if (r == c) Num.ONE else Num.ZERO }
    }

    fun transpose(a: Mat) = Mat.build(a.cols, a.rows) { r, c -> a[c, r] }

    fun det(a: Mat): Num {
        if (a.rows != a.cols) dimensionError()
        return when (a.rows) {
            1 -> a[0, 0]
            2 -> sub(mul(a[0, 0], a[1, 1]), mul(a[0, 1], a[1, 0]))
            else -> (0..2).fold(Num.ZERO) { s, c ->
                val t = mul(a[0, c], det(minor(a, 0, c)))
                if (c == 1) sub(s, t) else add(s, t)
            }
        }
    }

    private fun minor(a: Mat, r0: Int, c0: Int) =
        Mat.build(a.rows - 1, a.cols - 1) { r, c -> a[if (r < r0) r else r + 1, if (c < c0) c else c + 1] }

    private fun invert(a: Mat): Mat {
        val d = det(a)
        if (d.isZero) mathError()
        if (a.rows == 1) return Mat(1, 1, listOf(div(Num.ONE, d)))
        return Mat.build(a.rows, a.cols) { r, c ->
            val m = if (a.rows == 2) a[1 - c, 1 - r] else det(minor(a, c, r))
            div(if ((r + c) % 2 == 1) neg(m) else m, d)
        }
    }

    fun dot(a: Value, b: Value): Num {
        if (a !is Vect || b !is Vect) mathError()
        if (a.items.size != b.items.size) dimensionError()
        return a.items.indices.fold(Num.ZERO) { s, i -> add(s, mul(a.items[i], b.items[i])) }
    }

    private fun cross(a: Vect, b: Vect): Vect {
        if (a.items.size != b.items.size) dimensionError()
        fun at(v: Vect, i: Int) = v.items.getOrElse(i) { Num.ZERO }
        return Vect(List(3) { i ->
            val j = (i + 1) % 3
            val k = (i + 2) % 3
            sub(mul(at(a, j), at(b, k)), mul(at(a, k), at(b, j)))
        })
    }
}
