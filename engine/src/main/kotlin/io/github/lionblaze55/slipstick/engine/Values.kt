package io.github.lionblaze55.slipstick.engine

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs

/*
 * The kinds of values a calculation can have: a real number (Num), a complex number, a matrix, a vector or a
 * pair of numbers. What can be done with them is in Ops.kt.
 */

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
 * A real number: always a 15-digit [decimal], plus the [exact] form while one is known.
 * [dms] marks values that should be shown as degrees, minutes and seconds.
 *
 * Make one with the functions at the bottom. Which one matters: of() keeps an exact form if it can, raw()
 * never does.
 */
class Num private constructor(val decimal: Double, val exact: Exact?, val dms: Boolean = false) : Value() {
    val isInt get() = abs(decimal) < 1e15 && decimal == Math.rint(decimal)
    val isZero get() = decimal == 0.0

    /** The same number, marked or not marked as an angle in degrees, minutes and seconds. */
    fun withDms(on: Boolean) = if (on == dms) this else Num(decimal, exact, on)

    /** The value as an integer, or an error if it is not one. */
    fun toLongStrict(): Long = if (isInt) decimal.toLong() else mathError()

    override fun toString() = exact?.toString() ?: decimal.toString()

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
            val r = Fraction.of(b)
            return if (r.fits()) Num(d, Exact.of(r)) else Num(d, null)
        }
    }
}

/** A complex number. Only the CMPLX mode creates these. */
class Complex(val re: Num, val im: Num) : Value() {
    /** Drops back to a real number when there is no imaginary part. */
    fun simplify(): Value = if (im.isZero) re else this
}

/** A matrix, with its cells row by row. */
class Matrix(val rows: Int, val cols: Int, val cells: List<Num>) : Value() {
    operator fun get(r: Int, c: Int) = cells[r * cols + c]

    companion object {
        inline fun build(rows: Int, cols: Int, f: (Int, Int) -> Num) =
            Matrix(rows, cols, List(rows * cols) { f(it / cols, it % cols) })
    }
}

/** A vector with two or three parts. */
class Vector(val items: List<Num>) : Value()

/**
 * Result of Pol( or Rec(, which give two answers and also store them in X and Y.
 * [polar] is true for Pol(, where they are r and θ.
 */
class ValuePair(val first: Num, val second: Num, val polar: Boolean) : Value()
