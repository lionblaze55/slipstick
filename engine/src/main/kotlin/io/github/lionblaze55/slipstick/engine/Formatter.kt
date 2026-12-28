package io.github.lionblaze55.slipstick.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Turns values into rows the display can draw.
 *
 * [real] and [complex] are the way in for a whole answer. They try the exact form first, if that is what
 * should be shown, and fall back to [decimal]. [decimal] follows the Fix, Sci or Norm setting.
 */
class Formatter(private val setup: Setup) {
    /** How many digits the display shows. */
    private val maxDigits = 10

    // ---- Decimals ----

    /** A number as a decimal, following Fix, Sci or Norm. */
    fun decimal(v: Double): Row {
        val b = BigDecimal.valueOf(v)
        return when (setup.style) {
            NumberStyle.FIX ->
                if (abs(v) < 1e10) plain(b.setScale(setup.digits, RoundingMode.HALF_UP).cut()) else scientific(b, maxDigits, false)
            NumberStyle.SCI -> scientific(b, if (setup.digits == 0) maxDigits else setup.digits, true)
            NumberStyle.NORM -> {
                val r = b.round(MathContext(maxDigits, RoundingMode.HALF_UP))
                val a = r.abs().toDouble()
                // Norm 1 switches to ×10 below 0.01, Norm 2 below 0.000000001.
                val low = if (setup.digits == 1) 1e-2 else 1e-9
                if (a == 0.0) Row().text("0") else if (a < low || a >= 1e10) scientific(b, maxDigits, false)
                else plain(r.stripTrailingZeros())
            }
        }
    }

    /** FIX can ask for more digits than the display has room for. */
    private fun BigDecimal.cut() = if (precision() > maxDigits && scale() > 0) round(MathContext(maxDigits, RoundingMode.HALF_UP)) else this

    private fun plain(b: BigDecimal) = Row().text(sign(b.toPlainString()))

    private fun sign(s: String) = s.replace('-', '−').let { if (setup.decimalComma) it.replace('.', ',') else it }

    private fun scientific(b: BigDecimal, digits: Int, keepZeros: Boolean): Row {
        if (b.signum() == 0) return withExponent(BigDecimal.ZERO.setScale(if (keepZeros) digits - 1 else 0), 0)
        val r = b.round(MathContext(digits, RoundingMode.HALF_UP))
        val exp = r.precision() - r.scale() - 1
        val m = r.movePointLeft(exp)
        return withExponent(if (keepZeros) m.setScale(digits - 1, RoundingMode.HALF_UP) else m.stripTrailingZeros(), exp)
    }

    private fun withExponent(m: BigDecimal, exp: Int) =
        Row().text(sign(m.toPlainString())).add(Token.EXP).text(sign(exp.toString()))

    /** Engineering notation: the exponent is a multiple of three, nudged by [shift] steps. */
    fun engineering(v: Double, shift: Int): Row {
        val b = BigDecimal.valueOf(v).round(MathContext(maxDigits, RoundingMode.HALF_UP))
        val exp = if (b.signum() == 0) 0 else Math.floorDiv(b.precision() - b.scale() - 1, 3) * 3 - shift * 3
        val m = b.movePointLeft(exp).stripTrailingZeros()
        return withExponent(if (m.scale() < 0) m.setScale(0) else m, exp)
    }

    /** Degrees, minutes and seconds, or null if the angle is too large to show that way. */
    fun sexagesimal(v: Double): Row? {
        if (abs(v) >= 1e7) return null
        val hundredths = BigDecimal.valueOf(abs(v)).multiply(BigDecimal(360000)).setScale(0, RoundingMode.HALF_UP).toLong()
        val seconds = BigDecimal.valueOf(hundredths % 6000, 2).stripTrailingZeros().toPlainString()
        val s = if (v < 0 && hundredths != 0L) "−" else ""
        return Row().text("$s${hundredths / 360000}°${hundredths / 6000 % 60}′${sign(seconds)}″")
    }

    // ---- Exact forms ----

    /** The fraction, root or pi form of a value, or null if it has none that fits the display. */
    fun exact(n: Num, mixed: Boolean = setup.mixedFractions): Row? {
        val e = n.exact ?: guess(n.decimal) ?: return null
        if (e.isZero) return Row().text("0")
        e.fraction?.let { return fraction(it, mixed) }
        e.piFraction?.let { return piMultiple(it) }
        return if (e.pi == 0) roots(e) else null
    }

    private fun digits(b: BigInteger) = b.abs().toString().length

    /** 7/6, 1 1/6 or 7⌟6, or null when it would not fit on the calculator's display. */
    private fun fraction(q: Fraction, mixed: Boolean): Row? {
        if (q.isInt) return if (digits(q.numerator) <= maxDigits) Row().text(sign(q.numerator.toString())) else null
        // Same limit as the calculator: digits plus separators must fit in ten places.
        val whole = q.numerator.abs() / q.denominator
        val asMixed = mixed && whole.signum() != 0
        val top = if (asMixed) q.numerator.abs() % q.denominator else q.numerator.abs()
        val used = digits(top) + digits(q.denominator) + 1 + if (whole.signum() != 0) digits(whole) + 1 else 0
        if (digits(q.numerator) + digits(q.denominator) + 1 > maxDigits || used > maxDigits + 2) return null
        val out = Row()
        if (q.sign < 0) out.text("−")
        if (!setup.textbook) {
            return out.text((if (asMixed) "$whole⌟" else "") + "$top⌟${q.denominator}")
        }
        if (asMixed) out.text(whole.toString())
        return out.add(stack(Row().text(top.toString()), q.denominator))
    }

    private fun stack(top: Row, bottom: BigInteger) = Template(Shape.FRAC).also {
        top.copyInto(it.slots[0])
        it.slots[1].text(bottom.toString())
    }

    /** Fractions of π, such as 5/6 π. Line format has none, as on the calculator. */
    private fun piMultiple(q: Fraction): Row? {
        if (!setup.textbook || digits(q.numerator) + digits(q.denominator) > 8) return null
        val out = Row()
        if (q.sign < 0) out.text("−")
        if (q.isInt) { if (q.numerator.abs() != BigInteger.ONE) out.text(q.numerator.abs().toString()) }
        else out.add(stack(Row().text(q.numerator.abs().toString()), q.denominator))
        return out.add(Token.PI)
    }

    /** Up to two terms such as 2+√3 or (√6−√2)/4, within the calculator's size limits. */
    private fun roots(e: Exact): Row? {
        if (!setup.textbook || e.terms.size > 2) return null
        // Bring all terms over one denominator. The limits below are the calculator's: anything larger is shown as a decimal.
        val den = e.terms.values.fold(BigInteger.ONE) { a, q -> a / a.gcd(q.denominator) * q.denominator }
        if (den >= BigInteger.valueOf(100)) return null
        var terms = e.terms.entries.map { (r, q) -> r to q.numerator * (den / q.denominator) }
        if (terms.any { (r, k) -> r >= 1000 || k.abs() >= BigInteger.valueOf(if (r == 1L) 1000 else 100) }) return null
        terms = terms.sortedByDescending { if (it.first == 1L) Long.MAX_VALUE else it.first }
        // Whole numbers always lead, as in −1+√3; otherwise start with a positive term.
        if (terms.first().first != 1L && terms.first().second.signum() < 0 && terms.last().second.signum() > 0) terms = terms.reversed()
        val single = terms.size == 1
        val top = Row()
        for ((i, t) in terms.withIndex()) {
            val (r, k) = t
            if (k.signum() < 0) { if (!single) top.text("−") } else if (i > 0) top.text("+")
            if (r == 1L || k.abs() != BigInteger.ONE) top.text(k.abs().toString())
            if (r != 1L) top.add(Template(Shape.SQRT).also { it.slots[0].text(r.toString()) })
        }
        val out = Row()
        if (single && terms[0].second.signum() < 0) out.text("−")
        if (den == BigInteger.ONE) top.copyInto(out) else out.add(stack(top, den))
        return out
    }

    // ---- Whole values ----

    /**
     * Which way a result is being shown. STANDARD is the exact form when there is one, otherwise the decimal.
     * Saved by name, so don't rename these.
     */
    enum class Form { STANDARD, DECIMAL, SEXAGESIMAL }

    /** A real answer in the form that is asked for, or as a decimal when it has no such form. */
    fun real(n: Num, form: Form = Form.STANDARD, mixed: Boolean = setup.mixedFractions): Row = when (form) {
        Form.SEXAGESIMAL -> sexagesimal(n.decimal)
        Form.STANDARD -> exact(n, mixed)?.takeIf { !it.isWholeNumber() || setup.style == NumberStyle.NORM }
        Form.DECIMAL -> null
    } ?: decimal(n.decimal)

    /** Fix and Sci settings should still apply to plain whole-number answers. */
    private fun Row.isWholeNumber() = items.size == 1 && items[0] is PlainText && "⌟" !in (items[0] as PlainText).text

    /** A complex result as one or two display lines. */
    fun complex(z: Complex, form: Form, polar: Boolean, angle: Angle): List<Row> {
        if (polar) {
            val r = Ops.abs(z) as Num
            return listOf(real(r, form), Row().add(Token.ANGLE).also { real(Trig.atan2(z.im, z.re, angle), form).copyInto(it) })
        }
        val im = real(z.im, form)
        val negative = z.im.decimal < 0
        val out = Row().text(if (negative) "" else "+")
        if (abs(z.im.decimal) == 1.0 && form == Form.STANDARD) { if (negative) out.text("−") } else im.copyInto(out)
        out.add(Token.I)
        if (z.re.isZero) return listOf(Row().also { r -> out.items.drop(1).forEach { r.add(it) } })
        return listOf(real(z.re, form), out)
    }

    /** A whole number in another base, padded to 32 bits in hex, octal and binary. */
    fun based(n: Int, base: Base): String = when (base) {
        Base.DEC -> n.toString().replace('-', '−')
        Base.HEX -> "%08X".format(n)
        Base.OCT -> Integer.toOctalString(n).padStart(11, '0')
        Base.BIN -> Integer.toBinaryString(n).padStart(32, '0')
    }

    companion object {
        /**
         * Recognises a tidy exact value behind a decimal, so an integral that comes out as 0.333333333333
         * can be shown as 1/3. Kept strict to avoid seeing patterns that are not there: a fraction or root
         * has to be simple and match to about 11 digits. If wrong exact answers ever appear, make the
         * tolerances or the largest denominators here smaller.
         */
        fun guess(v: Double): Exact? {
            if (v == 0.0 || abs(v) > 1e6 || abs(v) < 1e-5) return null
            nearestFraction(v, 5e-12, 5000)?.let { return Exact.of(it) }
            nearestFraction(v / Math.PI, 5e-12, 200)?.let { return Exact.piTimes(it) }
            nearestFraction(v * v, 1e-11, 300)?.let { q -> Exact.sqrt(q)?.let { return if (v < 0) -it else it } }
            return null
        }

        /**
         * The simplest fraction within a relative error of [tol], with a denominator up to [maxDen], or null.
         *
         * It uses the continued fraction of [v]: take off the whole part, turn the rest upside down, repeat.
         * Stopping after each step gives better and better fractions p1/q1, starting with the simplest.
         */
        fun nearestFraction(v: Double, tol: Double, maxDen: Long): Fraction? {
            if (abs(v) < 1e-300) return Fraction.ZERO
            var x = abs(v)
            var p0 = 0L; var q0 = 1L; var p1 = 1L; var q1 = 0L
            repeat(30) {
                val a = Math.floor(x)
                if (a > 1e12) return null
                val p2 = a.toLong() * p1 + p0
                val q2 = a.toLong() * q1 + q0
                if (q2 > maxDen || p2 < 0) return null
                p0 = p1; q0 = q1; p1 = p2; q1 = q2
                if (abs(p1.toDouble() / q1 - abs(v)) <= tol * abs(v)) return Fraction.of(if (v < 0) -p1 else p1, q1)
                val f = x - a
                if (f < 1e-15) return null
                x = 1 / f
            }
            return null
        }
    }
}
