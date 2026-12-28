package io.github.lionblaze55.slipstick.engine

import kotlin.math.PI
import kotlin.math.abs

/**
 * Angle units. [symbol] is shown at the top of the display. [halfTurn] is 180 degrees in this unit, or 0 for
 * radians, where it is π and not a whole number.
 */
enum class Angle(val symbol: String, val halfTurn: Long) {
    DEG("D", 180), RAD("R", 0), GRA("G", 200)
}

/**
 * Trigonometry that knows the exact values at every multiple of 15 degrees.
 *
 * sin, cos and tan first look whether the angle is one of those. If so the answer comes from [SIN15] and
 * is exact. If not it is an ordinary decimal. The inverse functions do the same the other way round.
 */
object Trig {
    /** sin of 0, 15, 30, 45, 60, 75 and 90 degrees. Everything else follows from these. */
    private val SIN15 = arrayOf(
        Exact.ZERO, Exact.surd(4, 1L to 6L, -1L to 2L), Exact.of(1, 2), Exact.surd(2, 1L to 2L),
        Exact.surd(2, 1L to 3L), Exact.surd(4, 1L to 6L, 1L to 2L), Exact.of(1),
    )

    /** An angle in exact degrees, or null when it is not a tidy one. */
    private fun degrees(a: Num, unit: Angle): Fraction? {
        val e = a.exact ?: return null
        return when (unit) {
            Angle.DEG -> e.fraction
            Angle.GRA -> e.fraction?.let { it * Fraction.of(9, 10) }
            Angle.RAD -> if (e.isZero) Fraction.ZERO else e.piFraction?.let { it * Fraction.of(180) }
        }
    }

    /** The angle in radians. Very large angles are a Math ERROR, as on the calculator. */
    private fun radians(a: Num, unit: Angle): Double {
        if (abs(a.decimal) >= if (unit == Angle.RAD) 157079632.7 else 1e10) mathError()
        // Taking whole turns off in degrees first keeps large angles accurate.
        return if (unit == Angle.RAD) a.decimal else a.decimal.rem(2.0 * unit.halfTurn) * PI / unit.halfTurn
    }

    /** sin of k*15 degrees. */
    private fun exactSin(k: Int): Exact {
        val m = Math.floorMod(k, 24)
        return when {
            m > 12 -> -exactSin(m - 12)
            m > 6 -> SIN15[12 - m]
            else -> SIN15[m]
        }
    }

    /** The angle as a whole number of 15-degree steps, or null. */
    private fun steps(a: Num, unit: Angle): Int? {
        val q = (degrees(a, unit) ?: return null) / Fraction.of(15)
        return if (q.isInt) q.numerator.mod(java.math.BigInteger.valueOf(24)).toInt() else null
    }

    fun sin(a: Num, unit: Angle): Num {
        val r = radians(a, unit)
        steps(a, unit)?.let { return Num.of(exactSin(it)) }
        return Num.raw(Math.sin(r))
    }

    fun cos(a: Num, unit: Angle): Num {
        val r = radians(a, unit)
        steps(a, unit)?.let { return Num.of(exactSin(it + 6)) }
        return Num.raw(Math.cos(r))
    }

    fun tan(a: Num, unit: Angle): Num {
        val r = radians(a, unit)
        steps(a, unit)?.let { return Ops.div(Num.of(exactSin(it)), Num.of(exactSin(it + 6))) }
        return Num.raw(Math.tan(r))
    }

    fun asin(a: Num, unit: Angle): Num {
        if (abs(a.decimal) > 1) mathError()
        for (k in -6..6) if (a.exact == exactSin(k)) return fromDegrees(Fraction.of(15L * k), unit)
        return fromRadians(Math.asin(a.decimal), unit)
    }

    fun acos(a: Num, unit: Angle): Num {
        if (abs(a.decimal) > 1) mathError()
        for (k in 0..12) if (a.exact == exactSin(k + 6)) return fromDegrees(Fraction.of(15L * k), unit)
        return fromRadians(Math.acos(a.decimal), unit)
    }

    fun atan(a: Num, unit: Angle): Num {
        if (a.exact != null) for (k in -5..5) {
            if (a.exact == Ops.div(Num.of(exactSin(k)), Num.of(exactSin(k + 6))).exact) return fromDegrees(Fraction.of(15L * k), unit)
        }
        return fromRadians(Math.atan(a.decimal), unit)
    }

    /** The angle of the point (x, y), from -180 to 180 degrees. */
    fun atan2(y: Num, x: Num, unit: Angle): Num {
        if (x.isZero) return if (y.isZero) Num.ZERO else fromDegrees(Fraction.of(if (y.decimal > 0) 90 else -90), unit)
        val base = atan(Ops.div(y, x), unit)
        if (x.decimal > 0) return base
        return Ops.add(base, fromDegrees(Fraction.of(if (y.decimal >= 0) 180 else -180), unit))
    }

    /** An exact angle in degrees, in the current unit. */
    fun fromDegrees(d: Fraction, unit: Angle): Num = Num.of(
        when (unit) {
            Angle.DEG -> Exact.of(d)
            Angle.GRA -> Exact.of(d * Fraction.of(10, 9))
            Angle.RAD -> Exact.piTimes(d / Fraction.of(180))
        }
    )

    private fun fromRadians(r: Double, unit: Angle) = Num.raw(if (unit == Angle.RAD) r else r * unit.halfTurn / PI)

    /** Converts an angle typed with a °, r or g symbol into the current unit. */
    fun convert(a: Num, from: Angle, to: Angle): Num {
        if (from == to) return a
        fun half(u: Angle) = if (u == Angle.RAD) Num.of(Exact.PI) else Num.of(u.halfTurn)
        return Ops.div(Ops.mul(a, half(to)), half(from))
    }
}
