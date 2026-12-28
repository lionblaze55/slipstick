package io.github.lionblaze55.slipstick.engine

/*
 * Every menu, and the keys while one is open.
 *
 * An entry is Option("Label") { what it does }, and its number is its place in the list. To add an entry
 * to a menu, add an Option to its list: nothing else needs to know. A page holds nine at most.
 */

// ---- Keys while something is on top ----

/** Handles a key while [o] is open. Keys that mean nothing there are ignored. */
internal fun Calculator.overlayKey(o: Overlay, key: Key, layer: Layer) {
    if (key == Key.AC || key == Key.MODE && o is MenuOverlay && layer == Layer.PLAIN) return allClear()
    when (o) {
        is MenuOverlay -> {
            val n = key.digit
            when {
                key == Key.DOWN || key == Key.RIGHT -> if (o.page < o.pages.lastIndex) o.page++
                key == Key.UP || key == Key.LEFT -> if (o.page > 0) o.page--
                n != null -> o.pages[o.page].getOrNull(n - 1)?.let { overlay = null; it.pick() }
            }
        }
        is DigitOverlay -> key.digit?.takeIf { it in o.range }?.let { overlay = null; o.pick(it) }
        is PickerOverlay -> pickerKey(o, key)
        is ErrorOverlay -> if (key == Key.LEFT || key == Key.RIGHT) goToError(o.error)
        is ConfirmOverlay -> if (key == Key.EQUALS) { overlay = DoneOverlay("Reset complete"); o.yes() }
        is DoneOverlay -> overlay = null
        is ContrastOverlay -> when (key) {
            Key.LEFT -> setup = setup.copy(contrast = (setup.contrast - 1).coerceAtLeast(0))
            Key.RIGHT -> setup = setup.copy(contrast = (setup.contrast + 1).coerceAtMost(10))
            else -> Unit
        }
    }
}

/**
 * Keys in the CONST and CONV lists. Two digits choose an entry. The first digit already scrolls to the
 * right part of the list.
 */
private fun Calculator.pickerKey(o: PickerOverlay, key: Key) {
    fun choose(i: Int) { overlay = null; o.pick(i) }
    val n = key.digit
    when {
        key == Key.UP -> { o.selected = Math.floorMod(o.selected - 1, o.entries.size); o.typed = "" }
        key == Key.DOWN -> { o.selected = (o.selected + 1) % o.entries.size; o.typed = "" }
        key == Key.LEFT -> o.selected = (o.selected - 5).coerceAtLeast(0)
        key == Key.RIGHT -> o.selected = (o.selected + 5).coerceAtMost(o.entries.lastIndex)
        key == Key.DEL -> o.typed = ""
        key == Key.EQUALS -> choose(o.selected)
        n != null -> {
            o.typed += n
            if (o.typed.length == 2) {
                val i = o.typed.toInt() - 1
                if (i in o.entries.indices) choose(i) else o.typed = ""
            } else if (n in 1..4) o.selected = (n * 10 - 1).coerceAtMost(o.entries.lastIndex)
            else if (n == 0) o.selected = 0
        }
    }
}

/** Left or right on an error goes back to the line with the cursor at the problem. */
private fun Calculator.goToError(e: CalcError) {
    overlay = null
    val v = view
    if (v is CalcView) { v.outcome = null; v.rest = emptyList(); v.again = null }
    val ed = activeEditor() ?: return
    val inTree = e.row?.let { r -> generateSequence(r) { it.outer }.last() === ed.root } == true
    if (inTree) ed.moveTo(e.row!!, e.index) else ed.end()
}

// ---- Building blocks ----

/** A menu with one list for each page. */
private fun menu(title: String, vararg pages: List<Option>) = MenuOverlay(title, pages.toList())

/** A menu whose entries simply type a symbol. */
internal fun Calculator.tokenMenu(title: String, toks: List<Token>) = menu(title, toks.map { t -> option(t) })

/** An entry that types a symbol. */
private fun Calculator.option(t: Token) = Option(t.text.trimEnd('(')) { typeToken(t) }

// ---- MODE ----

/** The MODE key. The entries come from [Mode], in the same order. */
internal fun Calculator.modeMenu() = menu("MODE", Mode.entries.map { m -> Option(m.label) { enter(m) } })

/** Switches to mode [m]. Some modes open with a question of their own. */
private fun Calculator.enter(m: Mode) {
    mode = m
    base = Base.DEC
    equation = 1
    view = openingView()
    when (m) {
        Mode.STAT -> overlay = statTypeMenu()
        Mode.EQN -> overlay = menu("EQN", (1..4).map { t -> Option(EQUATIONS[t - 1]) { view = equationGrid(t) } })
        Mode.MATRIX -> overlay = pickMatrix("Matrix?") { matrixSize(it) }
        Mode.VECTOR -> overlay = pickVector("Vector?") { vectorSize(it) }
        else -> Unit
    }
}

/** What the current mode shows when nothing else is going on. A mode with a screen of its own has a line here. */
internal fun Calculator.openingView(): View = when (mode) {
    Mode.EQN -> equationGrid(equation)
    Mode.TABLE -> FunctionView(Editor(function.copy()))
    else -> CalcView()
}

// ---- STAT ----

/** Changing between one and two variables clears the data, because it would not fit. */
private fun Calculator.statTypeMenu() = menu("STAT", StatType.entries.map { t ->
    Option(t.label) {
        if (t.paired != statType.paired) data.clear()
        statType = t
        view = statGrid()
    }
})

/** SHIFT 1. What is in it depends on the STAT type. */
internal fun Calculator.statMenu(): Overlay {
    // An entry that opens another menu, with symbols to type.
    fun sub(title: String, vararg t: Token) = { overlay = tokenMenu(title, t.toList()) }
    val paired = statType.paired
    val quad = statType == StatType.QUADRATIC
    return menu("STAT", listOf(
        Option("Type") { overlay = statTypeMenu() },
        Option("Data") { view = statGrid() },
        Option("Edit") {
            overlay = menu("Edit", listOf(
                Option("Ins") {
                    val g = view as? GridView
                    val room = data.size < statLimit()
                    if (g?.kind == GridKind.STAT && g.row < data.size && room) {
                        data.add(g.row, mutableListOf(Num.ZERO, Num.ZERO, Num.ONE))
                    }
                },
                Option("Del-A") { data.clear(); view = statGrid() },
            ))
        },
        Option(
            "Sum",
            if (!paired) sub("Sum", Token.S_X2, Token.S_X)
            else sub("Sum", Token.S_X2, Token.S_X, Token.S_Y2, Token.S_Y, Token.S_XY, Token.S_X3, Token.S_X2Y, Token.S_X4),
        ),
        Option(
            "Var",
            if (!paired) sub("Var", Token.S_N, Token.S_MX, Token.S_SX, Token.S_SX1)
            else sub("Var", Token.S_N, Token.S_MX, Token.S_SX, Token.S_SX1, Token.S_MY, Token.S_SY, Token.S_SY1),
        ),
        Option(
            "MinMax",
            if (!paired) sub("MinMax", Token.S_MINX, Token.S_MAXX)
            else sub("MinMax", Token.S_MINX, Token.S_MAXX, Token.S_MINY, Token.S_MAXY),
        ),
        when {
            !paired -> Option("Distr", sub("Distr", Token.PT, Token.QT, Token.RT, Token.TNORM))
            quad -> Option("Reg", sub("Reg", Token.S_A, Token.S_B, Token.S_C, Token.XHAT1, Token.XHAT2, Token.YHAT))
            else -> Option("Reg", sub("Reg", Token.S_A, Token.S_B, Token.S_R, Token.XHAT, Token.YHAT))
        },
    ))
}

// ---- BASE-N ----

/** SHIFT 3. */
internal fun Calculator.baseMenu() = menu("BASE",
    listOf(Token.AND, Token.OR, Token.XOR, Token.XNOR, Token.NOT, Token.NEGF).map(::option),
    listOf(Token.BD, Token.BH, Token.BB, Token.BO).map(::option),
)

// ---- MATRIX and VECTOR ----

/** SHIFT 4. */
internal fun Calculator.matrixMenu() = menu("MATRIX", listOf(
    Option("Dim") { overlay = pickMatrix("Matrix?") { matrixSize(it) } },
    Option("Data") { overlay = pickMatrix("Matrix?") { if (it in matrices) view = matrixGrid(it) else matrixSize(it) } },
    option(Token.MATA), option(Token.MATB), option(Token.MATC), option(Token.MATANS), option(Token.DET), option(Token.TRN),
))

/** Asks which matrix, then calls [then] with it. */
private fun pickMatrix(title: String, then: (Token) -> Unit) =
    menu(title, listOf(Token.MATA, Token.MATB, Token.MATC).map { t -> Option(t.text) { then(t) } })

/** Asks for the size of matrix [t], empties it and opens the editor. */
private fun Calculator.matrixSize(t: Token) {
    fun size(r: Int, c: Int) = Option("$r×$c") {
        matrices[t] = Matrix.build(r, c) { _, _ -> Num.ZERO }
        view = matrixGrid(t)
    }
    overlay = menu(t.text,
        listOf(size(3, 3), size(3, 2), size(3, 1), size(2, 3), size(2, 2), size(2, 1)),
        listOf(size(1, 3), size(1, 2), size(1, 1)),
    )
}

/** SHIFT 5. */
internal fun Calculator.vectorMenu() = menu("VECTOR", listOf(
    Option("Dim") { overlay = pickVector("Vector?") { vectorSize(it) } },
    Option("Data") { overlay = pickVector("Vector?") { if (it in vectors) view = vectorGrid(it) else vectorSize(it) } },
    option(Token.VCTA), option(Token.VCTB), option(Token.VCTC), option(Token.VCTANS), Option("Dot") { typeToken(Token.DOTP) },
))

/** Asks which vector, then calls [then] with it. */
private fun pickVector(title: String, then: (Token) -> Unit) =
    menu(title, listOf(Token.VCTA, Token.VCTB, Token.VCTC).map { t -> Option(t.text) { then(t) } })

/** Asks for the length of vector [t], empties it and opens the editor. */
private fun Calculator.vectorSize(t: Token) {
    fun size(n: Int) = Option("$n") { vectors[t] = Vector(List(n) { Num.ZERO }); view = vectorGrid(t) }
    overlay = menu(t.text, listOf(size(3), size(2)))
}

// ---- SETUP ----

/** SHIFT MODE. The settings themselves are in Setup.kt. */
internal fun Calculator.setupMenu(): Overlay {
    // set: an entry that changes one setting. style: one that asks for a digit first.
    fun set(label: String, change: (Setup) -> Setup) = Option(label) { setup = change(setup) }
    fun style(label: String, range: IntRange, style: NumberStyle) = Option(label) {
        overlay = DigitOverlay("$label ${range.first}~${range.last}?", range) { setup = setup.copy(style = style, digits = it) }
    }
    return menu("SETUP",
        listOf(
            Option("MthIO") { switchFormat(true) }, Option("LineIO") { switchFormat(false) },
            set("Deg") { it.copy(angle = Angle.DEG) }, set("Rad") { it.copy(angle = Angle.RAD) }, set("Gra") { it.copy(angle = Angle.GRA) },
            style("Fix", 0..9, NumberStyle.FIX), style("Sci", 0..9, NumberStyle.SCI), style("Norm", 1..2, NumberStyle.NORM),
        ),
        listOf(
            set("ab/c") { it.copy(mixedFractions = true) }, set("d/c") { it.copy(mixedFractions = false) },
            Option("CMPLX") {
                overlay = menu("CMPLX", listOf(set("a+bi") { it.copy(polar = false) }, set("r∠θ") { it.copy(polar = true) }))
            },
            Option("STAT") {
                overlay = menu("Frequency?", listOf(Option("ON") { setFrequency(true) }, Option("OFF") { setFrequency(false) }))
            },
            Option("Disp") {
                overlay = menu("Disp", listOf(set("Dot") { it.copy(decimalComma = false) }, set("Comma") { it.copy(decimalComma = true) }))
            },
            Option("◂CONT▸") { overlay = ContrastOverlay },
        ),
    )
}

/** MthIO and LineIO. */
private fun Calculator.switchFormat(textbook: Boolean) {
    if (setup.textbook != textbook) {
        // Templates and line functions do not mix, so lines from the other format are dropped.
        history.clear()
        function = Row()
        view = if (mode == Mode.TABLE) FunctionView(Editor()) else if (view is CalcView) CalcView() else view
    }
    setup = setup.copy(textbook = textbook)
}

/** Turns the FREQ column in STAT on or off. Every frequency goes back to 1. */
private fun Calculator.setFrequency(on: Boolean) {
    if (setup.frequency == on) return
    setup = setup.copy(frequency = on)
    data.forEach { it[2] = Num.ONE }
    if ((view as? GridView)?.kind == GridKind.STAT) view = statGrid()
}

// ---- CLR ----

/** SHIFT 9. */
internal fun Calculator.clearMenu() = menu("CLR", listOf(
    Option("Setup") { overlay = ConfirmOverlay("Reset Setup?") { resetSetup() } },
    Option("Memory") { overlay = ConfirmOverlay("Clear Memory?") { resetMemory() } },
    Option("All") { overlay = ConfirmOverlay("Reset All?") { resetSetup(); resetMemory(); history.clear() } },
))

/** Back to COMP and the settings it came with. */
private fun Calculator.resetSetup() {
    setup = Setup()
    mode = Mode.COMP
    view = CalcView()
}

/** Clears the letters, Ans, matrices, vectors and STAT data. */
private fun Calculator.resetMemory() {
    vars.clear()
    ans = Num.ZERO
    matrices.clear()
    vectors.clear()
    data.clear()
    // Any open grid was showing data that is now gone.
    if (view !is FunctionView && view !is CalcView) view = openingView()
}

// ---- CONST and CONV ----

/** SHIFT 7. The entries are in Tables.kt. */
internal fun Calculator.constantList() =
    PickerOverlay("CONSTANT", CONSTANTS.map { it.symbol to it.name }) { typeToken(Token.CONST, it) }

/** SHIFT 8. The entries are in Tables.kt. */
internal fun Calculator.conversionList() =
    PickerOverlay("CONVERSION", CONVERSIONS.map { "${it.from}▸${it.to}" to "" }) { typeToken(Token.CONV, it) }
