package io.github.lionblaze55.slipstick.engine

/** A picture of what the screen should show. Nothing in here changes after it is made, so the UI can read it freely. */
class Display(val status: Status, val content: Content, val off: Boolean = false)

/** The small signs along the top of the display. */
data class Status(
    val shift: Boolean,
    val alpha: Boolean,
    /** There is something other than 0 in M. */
    val memory: Boolean,
    /** Waiting for a letter after STO or RCL. */
    val sto: Boolean,
    val rcl: Boolean,
    val mode: Mode,
    val angle: Angle,
    val style: NumberStyle,
    val textbook: Boolean,
    /** The number base, or null outside BASE-N. */
    val base: Base?,
    /** There is more to see with the up or down key. */
    val up: Boolean,
    val down: Boolean,
    /** There is another statement after a colon. Shown as "Disp". */
    val more: Boolean,
    /** 0 to 10. */
    val contrast: Int,
)

/** A row with the cursor's position in it. [at] is null when no cursor should be drawn. */
class Line(val row: Row, val at: Row? = null, val index: Int = 0, val overwrite: Boolean = false) {
    companion object {
        /** Copies the editor's contents, finding the matching cursor position in the copy. */
        fun of(e: Editor): Line {
            val copy = e.root.copy()
            return Line(copy, follow(copy, pathTo(e.row)), e.index, e.overwrite)
        }

        /**
         * Directions from the outermost row to [row]: which item to enter, then which of its slots.
         * The cursor belongs to a Row object, so it means nothing in a copy. A path does.
         */
        fun pathTo(row: Row): List<Pair<Int, Int>> {
            val path = ArrayDeque<Pair<Int, Int>>()
            var r = row
            while (true) {
                val t = r.parent ?: return path
                val outer = r.outer!!
                path.addFirst(outer.items.indexOf(t) to r.slot)
                r = outer
            }
        }

        /** The matching row in another copy of the same expression. */
        fun follow(root: Row, path: List<Pair<Int, Int>>): Row =
            path.fold(root) { row, (item, slot) -> (row.items[item] as Template).slots[slot] }
    }
}

/** The main part of the display. The app draws each kind in ScreenView.kt. */
sealed class Content {
    /** The normal screen: an expression with its answer below. [label] sits in front, as in f(X)=. */
    class Entry(val line: Line, val answer: List<Row>, val label: String = "") : Content()

    /** A numbered menu. */
    class Menu(val title: String, val options: List<String>, val page: Int, val pages: Int) : Content()

    /** Asking for one value. */
    class Ask(val expression: Row?, val label: String, val value: Line) : Content()

    /** A table of values. The selected cell is repeated large at the bottom, or replaced by what is being typed. */
    class Grid(
        val corner: String, val columns: List<String>, val rows: List<String>, val cells: List<List<Row?>>,
        val row: Int, val column: Int, val footer: Line,
    ) : Content()

    /** Labelled answers, such as X₁= from the equation solver. */
    class Answer(val label: String, val lines: List<Row>) : Content()

    /** A message with a list of what the keys do. */
    class Notice(val title: String, val lines: List<String>) : Content()

    /** The CONST and CONV lists. */
    class Picker(val title: String, val entries: List<Pair<String, String>>, val selected: Int, val typed: String) : Content()
}
