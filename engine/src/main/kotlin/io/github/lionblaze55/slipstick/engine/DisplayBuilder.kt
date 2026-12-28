package io.github.lionblaze55.slipstick.engine

/*
 * Turns the calculator's state into a Display for the app to draw.
 *
 * This is the only way out of the engine. Everything is copied, so the app can keep drawing an old
 * Display while the calculator is already working on the next key.
 */

/** See [Calculator.display]. */
internal fun Calculator.buildDisplay(): Display {
    val v = view
    val calc = v as? CalcView
    val o = overlay
    val status = Status(
        shift, alpha, (vars[Token.M] as? Num)?.isZero == false || vars[Token.M] is Complex,
        waiting == Waiting.STO, waiting == Waiting.RCL, mode, setup.angle, setup.style, setup.textbook,
        if (mode == Mode.BASE_N) base else null,
        up = when {
            o is MenuOverlay -> o.page > 0
            o != null -> false
            calc != null -> if (calc.past >= 0) calc.past > 0 else history.size > if (calc.outcome != null) 1 else 0
            v is AnswerView -> v.at > 0
            v is GridView -> v.row > 0
            else -> false
        },
        down = when {
            o is MenuOverlay -> o.page < o.pages.lastIndex
            o != null -> false
            calc != null -> calc.past in 0 until history.lastIndex
            v is AnswerView -> v.at < v.answers.lastIndex
            v is GridView -> v.row < lastRow(v)
            else -> false
        },
        more = calc?.rest?.isNotEmpty() == true,
        contrast = setup.contrast,
    )
    return Display(status, o?.let(::show) ?: show(v), off)
}

private fun Calculator.show(o: Overlay): Content = when (o) {
    is MenuOverlay -> Content.Menu(o.title, o.pages[o.page].map { it.label }, o.page, o.pages.size)
    is DigitOverlay -> Content.Notice(o.title, emptyList())
    is PickerOverlay -> Content.Picker(o.title, o.entries, o.selected, o.typed)
    is ErrorOverlay -> Content.Notice(o.error.kind.label, listOf("[AC]  Cancel", "[◂][▸]  Go to error"))
    is ConfirmOverlay -> Content.Notice(o.question, listOf("[=]  Yes", "[AC]  Cancel"))
    is DoneOverlay -> Content.Notice(o.message, listOf("Press any key"))
    is ContrastOverlay -> {
        val dots = "●".repeat(setup.contrast) + "○".repeat(10 - setup.contrast)
        Content.Notice("Contrast", listOf("◂ LIGHT    DARK ▸", dots))
    }
}

private fun Calculator.show(v: View): Content = when (v) {
    is CalcView -> {
        val o = v.outcome
        if (o == null) Content.Entry(Line.of(v.editor), emptyList())
        else Content.Entry(Line(v.editor.root.copy().also { if (v.suffix.isNotEmpty()) it.text(v.suffix) }), answerRows(o))
    }
    is FunctionView -> Content.Entry(Line.of(v.editor), emptyList(), "f(X)=")
    is AskView -> Content.Ask(v.expression?.copy(), v.label, v.editor?.let(Line::of) ?: Line(Formatter(setup).decimal(v.current.decimal)))
    is AnswerView -> v.answers[v.at].let { (l, o) -> Content.Answer(l, answerRows(o)) }
    is GridView -> show(v)
}

internal fun Calculator.show(g: GridView): Content.Grid {
    val f = Formatter(setup)
    fun value(r: Int, c: Int): Num? = if (g.kind == GridKind.STAT) data.getOrNull(r)?.get(statSlot(c)) else g.cells[r][c]
    fun cell(r: Int, c: Int): Row? = value(r, c)?.let { if (it === UNDEFINED) Row().text("ERROR") else f.decimal(it.decimal) }
    val rows = lastRow(g) + 1
    val selected = value(g.row, g.column)
    val footer = g.editor?.let(Line::of) ?: Line(
        when {
            selected == null -> Row()
            selected === UNDEFINED -> Row().text("ERROR")
            setup.textbook -> f.real(selected)
            else -> f.decimal(selected.decimal)
        }
    )
    val cells = List(rows) { r -> List(g.columns.size) { c -> cell(r, c) } }
    return Content.Grid(g.corner, g.columns, List(rows, g.rowNames), cells, g.row, g.column, footer)
}
