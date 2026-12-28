package io.github.lionblaze55.slipstick.engine

/*
 * What the calculator can have on screen.
 *
 * There is always exactly one View: the calculation line, a table of numbers, a question and so on.
 * Sometimes there is an Overlay on top of it: a menu, a list or an error. An overlay gets the keys
 * first, and the view underneath is still there when it closes.
 *
 * These classes only hold state. What the keys do with them is in Calculator.kt, Running.kt, Grids.kt
 * and Menus.kt, and what they look like is decided in DisplayBuilder.kt.
 */

// ---- Views ----

internal sealed class View

/** The normal screen: a line being typed, or a finished one with its answer ([outcome]). */
internal class CalcView(val editor: Editor = Editor()) : View() {
    var outcome: Outcome? = null
    /** Position in the history while browsing, or -1. */
    var past = -1
    /** Statements after a colon that have not run yet. */
    var rest: List<Statement> = emptyList()
    /** Text such as →A or M+ shown after the expression. */
    var suffix = ""
    /** Set after CALC or SOLVE, so = starts the prompts again. */
    var again: (() -> Unit)? = null
}

/** Typing f(X) in TABLE mode. */
internal class FunctionView(val editor: Editor) : View()

/**
 * Asks for one number, such as A? in CALC. [current] is shown until something is typed, and is used if
 * = is pressed without typing. [enter] is what happens with the number.
 */
internal class AskView(val expression: Row?, val label: String, val current: Num, val enter: (Num) -> Unit) : View() {
    var editor: Editor? = null
}

/** What a grid is for. TABLE and RESULT can only be looked at, the others can be typed into. */
internal enum class GridKind { STAT, EQUATION, MATRIX, VECTOR, TABLE, RESULT }

/**
 * A grid of numbers with one selected cell.
 *
 * [cells] holds the numbers, except for STAT, where they live in [Calculator.data] so that they survive
 * leaving the grid. [target] is the matrix or vector being edited or shown.
 */
internal class GridView(
    val kind: GridKind, val corner: String, val columns: List<String>, val rowNames: (Int) -> String,
    val cells: MutableList<MutableList<Num>>, val target: Token? = null,
) : View() {
    var row = 0
    var column = 0
    var editor: Editor? = null
    val readOnly get() = kind == GridKind.TABLE || kind == GridKind.RESULT
}

/** Several answers to page through with up and down, such as X₁ and X₂. AC goes [back]. */
internal class AnswerView(val answers: List<Pair<String, Outcome>>, val back: View) : View() {
    var at = 0
}

// ---- Overlays ----

internal sealed class Overlay

/** One line of a menu. [pick] runs when it is chosen; the menu has already closed by then. */
internal class Option(val label: String, val pick: () -> Unit)

/**
 * A numbered menu. The number keys choose, so a page can have nine options at most. Eight look best, and
 * more can go on another page.
 */
internal class MenuOverlay(val title: String, val pages: List<List<Option>>) : Overlay() { var page = 0 }

/** The long CONST and CONV lists, chosen by typing two digits. Entries are a symbol and a name. */
internal class PickerOverlay(val title: String, val entries: List<Pair<String, String>>, val pick: (Int) -> Unit) : Overlay() {
    var selected = 0
    var typed = ""
}

/** Waits for a single digit, 0 included. */
internal class DigitOverlay(val title: String, val range: IntRange, val pick: (Int) -> Unit) : Overlay()

/** An error message. Left or right goes to the place in the line that caused it. */
internal class ErrorOverlay(val error: CalcError) : Overlay()

/** Asks before clearing something. = does it, AC does not. */
internal class ConfirmOverlay(val question: String, val yes: () -> Unit) : Overlay()

/** A message that goes away with any key. */
internal class DoneOverlay(val message: String) : Overlay()

/** The contrast setting, changed with left and right. */
internal object ContrastOverlay : Overlay()

// ---- Small pieces of state ----

/** Set after STO or RCL, when the next key should name a letter. */
internal enum class Waiting { NOTHING, STO, RCL }

/** A finished calculation in the history. */
internal class HistoryEntry(val row: Row, val outcome: Outcome)

/**
 * An answer plus how it is being shown right now. S⇔D, ENG and ° ′ ″ change how it is shown and never
 * touch [value].
 */
internal class Outcome(val value: Value, var form: Formatter.Form, var mixed: Boolean, var polar: Boolean = false) {
    /** Steps of ENG shifting, or null when not in engineering notation. */
    var eng: Int? = null
    /** Extra line shown by SOLVE: how far apart the two sides ended up. */
    var residual: Num? = null
    var solvedFor: Token? = null
    fun copy() = Outcome(value, form, mixed, polar).also { it.eng = eng; it.residual = residual; it.solvedFor = solvedFor }
}
