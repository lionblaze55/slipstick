package io.github.lionblaze55.slipstick.engine

import java.math.BigDecimal
import java.math.BigInteger
import kotlin.math.abs

/**
 * Arithmetic on every kind of value.
 *
 * The functions on Num try the exact forms first. If there is none, or the result has no exact form that
 * fits, they work with the decimals. The functions on Value below look at what they are given and pass it
 * on. Anything that makes no sense, like a matrix plus a number, is a Math ERROR.
 */
object Ops {
    // ---- Real numbers ----

    /** Adds the decimals as BigDecimal, because 0.1 + 0.2 as Double is slightly off. */
    fun add(a: Num, b: Num): Num {
        val dms = a.dms || b.dms
        if (a.exact != null && b.exact != null) a.exact.add(b.exact)?.let { return Num.of(it).withDms(dms) }
        return Num.raw(BigDecimal.valueOf(a.decimal).add(BigDecimal.valueOf(b.decimal), MC15).toDouble()).withDms(dms)
    }

    fun neg(a: Num): Num = if (a.exact != null) Num.of(-a.exact).withDms(a.dms) else Num.raw(-a.decimal).withDms(a.dms)
    fun sub(a: Num, b: Num): Num = add(a, neg(b))

    fun mul(a: Num, b: Num): Num {
        // An angle times a number is still an angle, but an angle times an angle is not.
        val dms = a.dms != b.dms
        if (a.exact != null && b.exact != null) a.exact.mul(b.exact)?.let { return Num.of(it).withDms(dms) }
        return Num.raw(a.decimal * b.decimal).withDms(dms)
    }

    fun div(a: Num, b: Num): Num {
        if (b.isZero) mathError()
        val dms = a.dms && !b.dms
        if (a.exact != null && b.exact != null) b.exact.inverse()?.let { a.exact.mul(it) }?.let { return Num.of(it).withDms(dms) }
        return Num.raw(a.decimal / b.decimal).withDms(dms)
    }

    fun sqrt(a: Num): Num {
        if (a.decimal < 0) mathError()
        a.exact?.fraction?.let { Exact.sqrt(it) }?.let { return Num.of(it) }
        return Num.raw(kotlin.math.sqrt(a.decimal))
    }

    /** The n-th root. Odd roots of negative numbers are allowed. */
    fun root(a: Num, n: Num): Num {
        if (n.isZero) mathError()
        if (n.decimal == 2.0) return sqrt(a)
        if (n.isInt && abs(n.decimal) <= 1000) {
            val k = abs(n.decimal).toInt()
            if (a.decimal < 0 && k % 2 == 0) mathError()
            exactRoot(a, k)?.let { return if (n.decimal < 0) div(Num.ONE, it) else it }
            if (a.decimal < 0) return neg(root(neg(a), n))
            if (a.isZero) return if (n.decimal > 0) Num.ZERO else mathError()
            return Num.raw(if (n.decimal == 3.0) Math.cbrt(a.decimal) else Math.pow(a.decimal, 1 / n.decimal))
        }
        return pow(a, div(Num.ONE, n))
    }

    /** The k-th root if it is a plain fraction, such as the cube root of 8/27. */
    private fun exactRoot(a: Num, k: Int): Num? {
        val r = a.exact?.fraction ?: return null
        fun whole(b: BigInteger): BigInteger? {
            if (b.bitLength() > 100) return null
            val guess = BigInteger.valueOf(Math.round(Math.pow(b.toDouble(), 1.0 / k)))
            return guess.takeIf { it.pow(k) == b }
        }
        val n = whole(r.numerator.abs()) ?: return null
        val d = whole(r.denominator) ?: return null
        return Num.of(Exact.of(Fraction.of(if (r.sign < 0) n.negate() else n, d)))
    }

    /** a to the power b. Tries whole-number powers exactly, then fractional ones as roots. */
    fun pow(a: Num, b: Num): Num {
        if (a.isZero) return if (b.decimal > 0) Num.ZERO else mathError()
        if (b.isInt && abs(b.decimal) <= 400 && a.exact != null) exactPow(a.exact, b.decimal.toInt())?.let { return Num.of(it) }
        val q = b.exact?.fraction
        if (q != null && !q.isInt && q.denominator.bitLength() <= 10) {
            // A fractional power such as 8^(2/3): take the root first so negative bases and exact answers work.
            val den = q.denominator.toLong()
            if (den == 2L && a.decimal > 0) a.exact?.let { return pow(sqrt(a), Num.of(q.numerator.toLong())) }
            if (a.decimal < 0) return if (den % 2 == 1L) pow(root(a, Num.of(den)), Num.of(q.numerator.toLong())) else mathError()
            exactRoot(a, den.toInt())?.let { return pow(it, Num.of(q.numerator.toLong())) }
        }
        if (a.decimal < 0 && !b.isInt) mathError()
        return Num.raw(Math.pow(a.decimal, b.decimal))
    }

    /** Repeated squaring: x^13 is x^8 · x^4 · x. */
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

    /** Up to 69!, the last one below 10^100. */
    fun factorial(a: Num): Num {
        if (!a.isInt || a.decimal < 0 || a.decimal > 69) mathError()
        var b = BigInteger.ONE
        for (i in 2..a.decimal.toInt()) b *= BigInteger.valueOf(i.toLong())
        return big(b)
    }

    fun permutations(n: Num, r: Num): Num {
        checkCounts(n, r)
        var acc = 1.0
        for (i in 0 until r.decimal.toLong()) { acc *= n.decimal - i; if (acc >= 1e100) mathError() }
        return Num.of(acc)
    }

    fun combinations(n: Num, r: Num): Num {
        checkCounts(n, r)
        var acc = BigInteger.ONE
        val k = minOf(r.decimal, n.decimal - r.decimal).toLong()
        for (i in 1..k) {
            acc = acc * BigInteger.valueOf(n.decimal.toLong() - k + i) / BigInteger.valueOf(i)
            if (acc.bitLength() > 340) mathError()
        }
        return big(acc)
    }

    /** nPr and nCr need whole numbers with 0 ≤ r ≤ n < 10^10. */
    private fun checkCounts(n: Num, r: Num) {
        if (!n.isInt || !r.isInt || r.decimal < 0 || n.decimal < r.decimal || n.decimal >= 1e10) mathError()
    }

    /** Keeps a large whole number exact while it is small enough for that. */
    private fun big(b: BigInteger): Num {
        val e = Fraction.of(b, BigInteger.ONE)
        return if (e.fits()) Num.of(Exact.of(e)) else Num.raw(b.toDouble())
    }

    // ---- Mixed kinds ----

    fun add(a: Value, b: Value): Value = when {
        a is Num && b is Num -> add(a, b)
        a is Matrix && b is Matrix -> if (a.rows != b.rows || a.cols != b.cols) dimensionError()
            else Matrix(a.rows, a.cols, a.cells.zip(b.cells) { x, y -> add(x, y) })
        a is Vector && b is Vector -> if (a.items.size != b.items.size) dimensionError()
            else Vector(a.items.zip(b.items) { x, y -> add(x, y) })
        else -> complex(a, b) { x, y -> Complex(add(x.re, y.re), add(x.im, y.im)) }
    }

    fun neg(a: Value): Value = when (a) {
        is Num -> neg(a)
        is Complex -> Complex(neg(a.re), neg(a.im))
        is Matrix -> Matrix(a.rows, a.cols, a.cells.map { neg(it) })
        is Vector -> Vector(a.items.map { neg(it) })
        is ValuePair -> mathError()
    }

    fun sub(a: Value, b: Value): Value = add(a, neg(b))

    fun mul(a: Value, b: Value): Value = when {
        a is Num && b is Num -> mul(a, b)
        a is Num && b is Matrix -> Matrix(b.rows, b.cols, b.cells.map { mul(a, it) })
        a is Matrix && b is Num -> mul(b, a)
        a is Matrix && b is Matrix -> {
            if (a.cols != b.rows) dimensionError()
            Matrix.build(a.rows, b.cols) { r, c ->
                (0 until a.cols).fold(Num.ZERO) { s, k -> add(s, mul(a[r, k], b[k, c])) }
            }
        }
        a is Num && b is Vector -> Vector(b.items.map { mul(a, it) })
        a is Vector && b is Num -> mul(b, a)
        a is Vector && b is Vector -> cross(a, b)
        else -> complex(a, b) { x, y ->
            Complex(sub(mul(x.re, y.re), mul(x.im, y.im)), add(mul(x.re, y.im), mul(x.im, y.re)))
        }
    }

    fun div(a: Value, b: Value): Value = when {
        a is Num && b is Num -> div(a, b)
        (a is Matrix || a is Vector) && b is Num -> mul(div(Num.ONE, b), a)
        else -> complex(a, b) { x, y ->
            val m = add(mul(y.re, y.re), mul(y.im, y.im))
            Complex(
                div(add(mul(x.re, y.re), mul(x.im, y.im)), m),
                div(sub(mul(x.im, y.re), mul(x.re, y.im)), m),
            )
        }
    }

    /** Runs [f] on both values as complex numbers. The result is a real number again if it has no i part. */
    private inline fun complex(a: Value, b: Value, f: (Complex, Complex) -> Complex): Value {
        return f(lift(a), lift(b)).simplify()
    }

    /** A real number as a complex one. Matrices and vectors don't get this far. */
    private fun lift(x: Value): Complex = when (x) {
        is Num -> Complex(x, Num.ZERO)
        is Complex -> x
        else -> mathError()
    }

    /** Whole-number powers by repeated multiplication, for complex numbers and matrices. */
    fun intPower(a: Value, n: Int): Value {
        if (n < 0) return intPower(inverse(a), -n)
        if (n == 0) return if (a is Matrix) identity(a) else Num.ONE
        var acc = a
        repeat(n - 1) { acc = mul(acc, a) }
        return acc
    }

    /** x⁻¹, also for matrices. */
    fun inverse(a: Value): Value = when (a) {
        is Matrix -> invert(a)
        is Vector -> mathError()
        else -> div(Num.ONE, a)
    }

    /** Abs(: the size of a number, the length of a vector, or each cell of a matrix. */
    fun abs(a: Value): Value = when (a) {
        is Num -> if (a.decimal < 0) neg(a) else a
        is Complex -> sqrt(add(mul(a.re, a.re), mul(a.im, a.im)))
        is Matrix -> Matrix(a.rows, a.cols, a.cells.map { abs(it) as Num })
        is Vector -> sqrt(a.items.fold(Num.ZERO) { s, x -> add(s, mul(x, x)) })
        is ValuePair -> mathError()
    }

    // ---- Matrices and vectors ----

    private fun identity(a: Matrix): Matrix {
        if (a.rows != a.cols) dimensionError()
        return Matrix.build(a.rows, a.cols) { r, c -> if (r == c) Num.ONE else Num.ZERO }
    }

    fun transpose(a: Matrix) = Matrix.build(a.cols, a.rows) { r, c -> a[c, r] }

    /** The determinant. 3×3 is worked out along the first row. */
    fun det(a: Matrix): Num {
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

    /** The matrix without row [r0] and column [c0]. */
    private fun minor(a: Matrix, r0: Int, c0: Int) =
        Matrix.build(a.rows - 1, a.cols - 1) { r, c -> a[if (r < r0) r else r + 1, if (c < c0) c else c + 1] }

    /** The inverse: the determinant of each minor with its sign, rows and columns swapped, over the determinant. */
    private fun invert(a: Matrix): Matrix {
        val d = det(a)
        if (d.isZero) mathError()
        if (a.rows == 1) return Matrix(1, 1, listOf(div(Num.ONE, d)))
        return Matrix.build(a.rows, a.cols) { r, c ->
            val m = if (a.rows == 2) a[1 - c, 1 - r] else det(minor(a, c, r))
            div(if ((r + c) % 2 == 1) neg(m) else m, d)
        }
    }

    fun dot(a: Value, b: Value): Num {
        if (a !is Vector || b !is Vector) mathError()
        if (a.items.size != b.items.size) dimensionError()
        return a.items.indices.fold(Num.ZERO) { s, i -> add(s, mul(a.items[i], b.items[i])) }
    }

    /** The cross product. Vectors with two parts get a third that is 0. */
    private fun cross(a: Vector, b: Vector): Vector {
        if (a.items.size != b.items.size) dimensionError()
        fun at(v: Vector, i: Int) = v.items.getOrElse(i) { Num.ZERO }
        return Vector(List(3) { i ->
            val j = (i + 1) % 3
            val k = (i + 2) % 3
            sub(mul(at(a, j), at(b, k)), mul(at(a, k), at(b, j)))
        })
    }
}
