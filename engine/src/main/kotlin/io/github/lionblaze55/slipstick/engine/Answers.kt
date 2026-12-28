package io.github.lionblaze55.slipstick.engine

import kotlin.math.abs

/*
 * Changing how the answer on screen is shown, and turning it into text.
 *
 * None of this changes the answer itself, only the settings in its Outcome. Writing out numbers is
 * Formatter's job.
 */

/** The answer on screen, or null when there is none. */
internal fun Calculator.shownOutcome(): Outcome? = when (val v = view) {
    is CalcView -> v.outcome
    is AnswerView -> v.answers[v.at].second
    else -> null
}

/** S⇔D: exact or decimal. */
internal fun Calculator.toggleForm() {
    val o = shownOutcome() ?: return
    if (mode == Mode.BASE_N) return
    o.eng = null
    o.form = if (o.form == Formatter.Form.STANDARD) Formatter.Form.DECIMAL else Formatter.Form.STANDARD
}

/** SHIFT S⇔D: 7/6 or 1 1/6. From a decimal it goes back to the fraction first. */
internal fun Calculator.toggleMixed() {
    val o = shownOutcome() ?: return
    if (o.form != Formatter.Form.STANDARD) o.form = Formatter.Form.STANDARD else o.mixed = !o.mixed
    o.eng = null
}

/** ° ′ ″ on an answer: degrees, minutes and seconds, or back. */
internal fun Calculator.toggleSexagesimal(o: Outcome) {
    if (o.value !is Num) return
    o.eng = null
    o.form = if (o.form == Formatter.Form.SEXAGESIMAL) Formatter.Form.DECIMAL else Formatter.Form.SEXAGESIMAL
}

/** ENG and SHIFT ENG: moves the exponent three places. The first press of ENG only switches the notation on. */
internal fun Calculator.engineering(step: Int) {
    val o = shownOutcome() ?: return
    if (o.value !is Num || mode == Mode.BASE_N) return
    o.eng = (o.eng?.plus(step) ?: if (step > 0) 0 else -1).coerceIn(-4, 4)
}

/** The answer as rows to draw, usually one, or two for complex numbers, Pol(, Rec( and SOLVE. */
internal fun Calculator.answerRows(o: Outcome): List<Row> {
    val f = Formatter(setup)
    val x = o.value
    return when {
        mode == Mode.BASE_N && x is Num -> listOf(Row().text(
            if (x.isInt && abs(x.decimal) <= 2147483648.0) f.based(x.decimal.toLong().toInt(), base) else "Math ERROR"))
        x is Num && o.eng != null -> listOf(f.engineering(x.decimal, o.eng!!))
        o.solvedFor != null -> listOf(
            Row().text("${o.solvedFor!!.text}=").also { f.real(x as Num, o.form).copyInto(it) },
            Row().text("L−R=").also { r -> f.decimal(o.residual!!.decimal).copyInto(r) },
        )
        x is Num -> listOf(f.real(x, o.form, o.mixed))
        x is Complex -> f.complex(x, o.form, o.polar, setup.angle)
        x is ValuePair -> listOf(
            Row().text(if (x.polar) "r=" else "X=").also { f.real(x.first, o.form).copyInto(it) },
            Row().text(if (x.polar) "θ=" else "Y=").also { f.real(x.second, o.form).copyInto(it) },
        )
        else -> emptyList()
    }
}

/** See [Calculator.answerText]. */
internal fun Calculator.textOfAnswer(decimal: Boolean): String? {
    if (view is GridView) return show(view as GridView).footer.row.plain().ifEmpty { null }
    val o = shownOutcome() ?: return null
    val canBeDecimal = o.value !is ValuePair && mode != Mode.BASE_N
    val shown = if (decimal && canBeDecimal) o.copy().also { it.eng = null; it.form = Formatter.Form.DECIMAL } else o
    return answerRows(shown).joinToString(if (o.value is Complex) "" else ", ") { it.plain() }
}
