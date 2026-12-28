package io.github.lionblaze55.slipstick.engine

/**
 * Drives a [Calculator] from readable key names and reads the screen back as text.
 *
 * A key is its name in [Key], in any case: sin, rcl, ENG, right. Keys with awkward names have a short one
 * in the list below, and S and A stand for SHIFT and ALPHA. So "S sin 1 frac 2 =" is SHIFT sin 1 (fraction) 2 =.
 *
 * In answers a fraction is [1/2], a root is √(2) and a power is ^(3). Digits after ×10 are written like
 * the rest, so 5×10−3 is 0.005.
 */
class Bench(val calc: Calculator = Calculator()) {
    private val names = mapOf(
        "+" to Key.PLUS, "-" to Key.MINUS, "*" to Key.TIMES, "/" to Key.DIVIDE, "=" to Key.EQUALS, "." to Key.POINT,
        "(" to Key.OPEN, ")" to Key.CLOSE, "neg" to Key.NEGATE, "frac" to Key.FRACTION, "sqrt" to Key.ROOT, "x2" to Key.SQUARE,
        "x^" to Key.POWER, "x-1" to Key.INVERSE, "logb" to Key.LOG_BASE, "int" to Key.INTEGRAL, "sd" to Key.S_D, "m+" to Key.M_PLUS,
        "dms" to Key.DMS, "S" to Key.SHIFT, "A" to Key.ALPHA,
    )

    /** Keys separated by spaces. A run of digits presses each one. */
    fun keys(s: String): Bench = apply {
        for (w in s.split(' ').filter { it.isNotEmpty() }) {
            if (w.all { it.isDigit() }) w.forEach { calc.press(Key.valueOf("N$it")) }
            else calc.press(names[w] ?: Key.valueOf(w.uppercase()))
        }
    }

    val screen get() = calc.display().content

    /** The answer lines, joined with " | ". */
    val answer: String
        get() = when (val c = screen) {
            is Content.Entry -> c.answer.joinToString(" | ") { text(it) }
            is Content.Answer -> c.label + c.lines.joinToString(" ") { text(it) }
            is Content.Notice -> c.title
            is Content.Grid -> c.cells.joinToString(" ; ") { r -> r.joinToString(" ") { it?.let(::text) ?: "_" } }
            is Content.Ask -> c.label + " " + text(c.value.row)
            is Content.Menu -> c.title + ": " + c.options.joinToString(",")
            is Content.Picker -> c.title
        }

    /** The line being typed, or the big value under a grid. */
    val input: String
        get() = when (val c = screen) {
            is Content.Entry -> text(c.line.row)
            is Content.Grid -> text(c.footer.row)
            else -> ""
        }

    companion object {
        fun text(r: Row): String = r.items.joinToString("") { i ->
            when (i) {
                is Symbol -> i.text
                is PlainText -> i.text
                is Template -> i.slots.map { text(it) }.let { s ->
                    when (i.shape) {
                        Shape.FRAC -> "[${s[0]}/${s[1]}]"
                        Shape.MIXED -> "[${s[0]} ${s[1]}/${s[2]}]"
                        Shape.SQRT -> "√(${s[0]})"
                        Shape.POW -> "^(${s[0]})"
                        else -> i.shape.name.lowercase() + s.joinToString(",", "(", ")")
                    }
                }
            }
        }
    }
}

fun press(s: String) = Bench().keys(s).answer
