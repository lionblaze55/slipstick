package io.github.lionblaze55.slipstick.engine

import kotlin.math.abs

/**
 * The calculator itself: takes key presses, keeps all the state, and describes what to show.
 *
 * There is always one main [view] (the calculation line, a data grid, a prompt and so on) and sometimes an
 * [overlay] on top of it (a menu, a list or an error). Overlays get keys first.
 *
 * Not thread safe. The app calls [press] from a single background thread; only [cancel] may be called from elsewhere.
 */
class Calculator {
    var setup = Setup()
        private set
    var mode = Mode.COMP
        private set
    private var base = Base.DEC
    private var statType = StatType.ONE_VAR
    private var equation = 0

    private val vars = mutableMapOf<Tok, Value>()
    private var ans: Value = Num.ZERO
    private val matrices = mutableMapOf<Tok, Mat>()
    private val vectors = mutableMapOf<Tok, Vect>()

    /** STAT data as rows of x, y, frequency. */
    private val data = mutableListOf<MutableList<Num>>()
    private val history = mutableListOf<Past>()
    private var function = Row()

    private var shift = false
    private var alpha = false
    private var waiting = Waiting.NOTHING
    private var off = false

    private var view: View = CalcView()
    private var overlay: Overlay? = null

    @Volatile private var cancelRequested = false

    /** Stops a long calculation that is running in [press]. */
    fun cancel() { cancelRequested = true }

    private enum class Waiting { NOTHING, STO, RCL }
    private class Past(val row: Row, val outcome: Outcome)

    /** An answer plus how it is currently being shown. */
    private class Outcome(val value: Value, var form: Formatter.Form, var mixed: Boolean, var polar: Boolean = false) {
        /** Steps of ENG shifting, or null when not in engineering notation. */
        var eng: Int? = null
        /** Extra line shown by SOLVE: how far apart the two sides ended up. */
        var residual: Num? = null
        var solvedFor: Tok? = null
        fun copy() = Outcome(value, form, mixed, polar).also { it.eng = eng; it.residual = residual; it.solvedFor = solvedFor }
    }

    // ------------------------------------------------------------------ Views

    private sealed class View

    private class CalcView(val editor: Editor = Editor()) : View() {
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
    private class FunctionView(val editor: Editor) : View()

    private class AskView(val expression: Row?, val label: String, val current: Num, val enter: (Num) -> Unit) : View() {
        var editor: Editor? = null
    }

    private enum class GridKind { STAT, EQUATION, MATRIX, VECTOR, TABLE, RESULT }

    private class GridView(
        val kind: GridKind, val corner: String, val columns: List<String>, val rowNames: (Int) -> String,
        val cells: MutableList<MutableList<Num>>, val target: Tok? = null,
    ) : View() {
        var r = 0
        var c = 0
        var editor: Editor? = null
        val readOnly get() = kind == GridKind.TABLE || kind == GridKind.RESULT
    }

    private class AnswerView(val answers: List<Pair<String, Outcome>>, val back: View) : View() {
        var at = 0
    }

    private sealed class Overlay
    private class Option(val label: String, val pick: () -> Unit)
    private class MenuOverlay(val title: String, val pages: List<List<Option>>) : Overlay() { var page = 0 }
    private class PickerOverlay(val title: String, val entries: List<Pair<String, String>>, val pick: (Int) -> Unit) : Overlay() {
        var selected = 0
        var typed = ""
    }
    /** Waits for a single digit, 0 included. */
    private class DigitOverlay(val title: String, val range: IntRange, val pick: (Int) -> Unit) : Overlay()
    private class ErrorOverlay(val error: CalcError) : Overlay()
    private class ConfirmOverlay(val question: String, val yes: () -> Unit) : Overlay()
    private class DoneOverlay(val message: String) : Overlay()
    private object ContrastOverlay : Overlay()

    // ------------------------------------------------------------------ Keys

    fun press(key: Key) {
        cancelRequested = false
        if (off) { if (key == Key.ON) { off = false; allClear() }; return }
        when (key) {
            Key.SHIFT -> { shift = !shift; alpha = false; return }
            Key.ALPHA -> { alpha = !alpha; shift = false; return }
            else -> Unit
        }
        val layer = if (shift) Layer.SHIFT else if (alpha) Layer.ALPHA else Layer.PLAIN
        shift = false
        alpha = false
        try {
            dispatch(key, layer)
        } catch (e: CalcError) {
            // Pressing AC during a long calculation just stops it.
            if (cancelRequested) allClear() else overlay = ErrorOverlay(e)
        } catch (e: StackOverflowError) {
            overlay = ErrorOverlay(CalcError(ErrorKind.SYNTAX))
        }
    }

    // ---- Touch extras: things a finger can do that keys cannot ----

    /** Puts the cursor where the user tapped. [path] comes from [Line.pathTo]. */
    fun placeCursor(path: List<Pair<Int, Int>>, index: Int) {
        if (overlay != null) return
        (view as? CalcView)?.takeIf { it.outcome != null }?.let { edit(it, atEnd = true) }
        val e = activeEditor() ?: return
        runCatching { e.moveTo(Line.follow(e.root, path), index) }
    }

    fun selectCell(r: Int, c: Int) {
        val g = view as? GridView ?: return
        if (overlay != null || r !in 0..lastRow(g) || c !in g.columns.indices) return
        g.editor = null
        g.r = r
        g.c = c
    }

    /** Taps entry [i] of the menu or list on screen. */
    fun choose(i: Int) {
        val o = overlay
        try {
            when (o) {
                is MenuOverlay -> o.pages[o.page].getOrNull(i)?.let { overlay = null; it.pick() }
                is PickerOverlay -> if (i in o.entries.indices) { overlay = null; o.pick(i) }
                else -> Unit
            }
        } catch (e: CalcError) {
            overlay = ErrorOverlay(e)
        }
    }

    /** The answer on screen as text, or null if there is none. */
    fun answerText(decimal: Boolean): String? {
        if (view is GridView) return show(view as GridView).footer.row.plain().ifEmpty { null }
        val o = shownOutcome() ?: return null
        val shown = if (decimal && o.value !is PairValue && mode != Mode.BASE_N) o.copy().also { it.eng = null; it.form = Formatter.Form.DECIMAL } else o
        return answerRows(shown).joinToString(if (o.value is Cplx) "" else ", ") { it.plain() }
    }

    /** Types a pasted number or simple sum. Returns false, changing nothing, if it holds anything else. */
    fun paste(text: String): Boolean {
        val clean = text.trim().replace('−', '-').replace('×', '*').replace('÷', '/').replace(" ", "")
        if (overlay != null || clean.isEmpty() || clean.length > 100) return false
        val toks = clean.map { PASTE[it.uppercaseChar()] ?: return false }
        toks.forEach { typeToken(it) }
        return true
    }

    private fun dispatch(key: Key, layer: Layer) {
        if (key == Key.AC && layer == Layer.SHIFT) { off = true; overlay = null; waiting = Waiting.NOTHING; return }
        if (key == Key.ON) { allClear(); return }
        overlay?.let { return overlayKey(it, key, layer) }

        if (waiting != Waiting.NOTHING) {
            val w = waiting
            waiting = Waiting.NOTHING
            val t = Typing.VARIABLE_KEYS[key]
            if (t != null) return if (w == Waiting.STO) store(t) else recall(t)
            if (key == Key.AC) return
        }

        if (command(key, layer)) return
        if (mode == Mode.BASE_N && layer == Layer.PLAIN) BASE_KEYS[key]?.let { return changeBase(it) }
        // With an answer on screen, ° toggles the degrees-minutes-seconds view instead of typing.
        if (key == Key.DMS && layer != Layer.ALPHA && mode != Mode.BASE_N) (view as? CalcView)?.outcome?.let { return toggleSexagesimal(it) }
        Typing.lookup(key, layer, mode, setup.textbook)?.let { type(it) }
    }

    /** Keys that do something rather than type something. Returns false if this is not one of them. */
    private fun command(key: Key, layer: Layer): Boolean {
        when (layer) {
            Layer.PLAIN -> when (key) {
                Key.EQUALS -> equals()
                Key.AC -> allClear()
                Key.DEL -> delete()
                Key.UP, Key.DOWN, Key.LEFT, Key.RIGHT -> move(key)
                Key.MODE -> overlay = modeMenu()
                Key.CALC -> calc()
                Key.HYP -> if (mode == Mode.BASE_N) return false else overlay = tokenMenu("hyp", HYPERBOLIC)
                Key.RCL -> waiting = Waiting.RCL
                Key.ENG -> engineering(1)
                Key.S_D -> toggleForm()
                Key.M_PLUS -> addToMemory(1)
                else -> return false
            }
            Layer.SHIFT -> when (key) {
                Key.CALC -> solve()
                Key.MODE -> overlay = setupMenu()
                Key.RCL -> waiting = Waiting.STO
                Key.ENG -> engineering(-1)
                Key.S_D -> toggleMixed()
                Key.M_PLUS -> addToMemory(-1)
                Key.DEL -> toggleInsert()
                Key.N7 -> if (mode != Mode.BASE_N) overlay = constantList()
                Key.N8 -> if (mode != Mode.BASE_N) overlay = conversionList()
                Key.N9 -> overlay = clearMenu()
                Key.N1 -> if (mode == Mode.STAT) overlay = statMenu()
                Key.N2 -> if (mode == Mode.CMPLX) overlay = tokenMenu("CMPLX", listOf(Tok.ARG, Tok.CONJG, Tok.TO_POLAR, Tok.TO_RECT))
                Key.N3 -> if (mode == Mode.BASE_N) overlay = baseMenu()
                Key.N4 -> if (mode == Mode.MATRIX) overlay = matrixMenu()
                Key.N5 -> if (mode == Mode.VECTOR) overlay = vectorMenu()
                Key.ANS -> if (mode != Mode.BASE_N) overlay = tokenMenu("DRG▸", listOf(Tok.DEG, Tok.RAD, Tok.GRA))
                Key.UP, Key.DOWN, Key.LEFT, Key.RIGHT -> move(key)
                else -> return false
            }
            Layer.ALPHA -> return false
        }
        return true
    }

    /** The editor that typing should go into, or null where nothing can be typed. */
    private fun editorFor(continues: Boolean): Editor? = when (val v = view) {
        is CalcView -> {
            if (v.outcome == null) v.editor
            else freshLine(if (continues) Tok.ANS else null)
        }
        is FunctionView -> v.editor
        is AskView -> v.editor ?: Editor().also { v.editor = it }
        is GridView -> when {
            v.kind == GridKind.RESULT -> freshLine(if (continues) v.target else null)
            v.readOnly -> null
            else -> v.editor ?: Editor().also { v.editor = it }
        }
        is AnswerView -> null
    }

    private fun freshLine(first: Tok?): Editor {
        val v = CalcView()
        view = v
        first?.let { v.editor.insert(it) }
        return v.editor
    }

    private fun type(e: Typing.Entry) {
        val ed = editorFor(Typing.continues(e)) ?: return
        when (e) {
            is Typing.Symbol -> ed.insert(e.t)
            is Typing.Template -> ed.insert(e.shape)
        }
        touched()
    }

    private fun typeToken(t: Tok, n: Int = 0) {
        val ed = editorFor(Typing.continues(t) || t.kind == Kind.COMMAND) ?: return
        ed.insert(t, n)
        touched()
    }

    /** Editing a recalled line turns it into a new one. */
    private fun touched() {
        (view as? CalcView)?.let { it.past = -1; it.suffix = ""; it.again = null }
    }

    private fun activeEditor(): Editor? = when (val v = view) {
        is CalcView -> v.editor
        is FunctionView -> v.editor
        is AskView -> v.editor
        is GridView -> v.editor
        is AnswerView -> null
    }

    private fun toggleInsert() {
        val e = activeEditor() ?: return
        if (setup.textbook) e.absorbNext = !e.absorbNext else e.overwrite = !e.overwrite
    }

    private fun delete() {
        val v = view
        when {
            v is CalcView && v.outcome != null -> edit(v, atEnd = true)
            v is GridView && v.editor == null -> deleteRow(v)
            v is GridView -> { v.editor!!.delete(); if (v.editor!!.isEmpty) v.editor = null }
            v is AskView -> v.editor?.let { it.delete(); if (it.isEmpty) v.editor = null }
            else -> { activeEditor()?.delete(); touched() }
        }
    }

    /** DEL on a STAT row removes the whole row. */
    private fun deleteRow(g: GridView) {
        if (g.kind == GridKind.STAT && g.r < data.size) data.removeAt(g.r)
    }

    /** Puts the cursor back into a finished calculation. */
    private fun edit(v: CalcView, atEnd: Boolean) {
        val n = CalcView(Editor(v.editor.root.copy()))
        if (!atEnd) n.editor.home()
        view = n
    }

    private fun move(key: Key) {
        when (val v = view) {
            is CalcView -> when (key) {
                Key.LEFT, Key.RIGHT -> when {
                    v.outcome != null -> edit(v, atEnd = key == Key.LEFT)
                    key == Key.LEFT -> if (!v.editor.left()) v.editor.end()
                    else -> if (!v.editor.right()) v.editor.home()
                }
                else -> {
                    val moved = v.outcome == null && (if (key == Key.UP) v.editor.up() else v.editor.down())
                    if (!moved) browse(v, if (key == Key.UP) -1 else 1)
                }
            }
            is FunctionView -> moveIn(v.editor, key)
            is AskView -> v.editor?.let { moveIn(it, key) }
            is GridView -> when {
                v.editor != null -> moveIn(v.editor!!, key)
                key == Key.LEFT -> if (v.c > 0) v.c--
                key == Key.RIGHT -> if (v.c < v.columns.lastIndex) v.c++
                key == Key.UP -> if (v.r > 0) v.r--
                else -> if (v.r < lastRow(v)) v.r++
            }
            is AnswerView -> if (key == Key.UP) { if (v.at > 0) v.at-- } else if (key == Key.DOWN) { if (v.at < v.answers.lastIndex) v.at++ }
        }
    }

    private fun moveIn(e: Editor, key: Key) {
        when (key) {
            Key.LEFT -> e.left()
            Key.RIGHT -> e.right()
            Key.UP -> e.up()
            else -> e.down()
        }
    }

    private fun lastRow(g: GridView) = if (g.kind == GridKind.STAT) minOf(data.size, statLimit() - 1) else g.cells.lastIndex

    private fun browse(v: CalcView, step: Int) {
        val at = when {
            // Straight after an answer, the newest entry is the one on screen.
            v.past < 0 && v.outcome != null && step < 0 -> history.lastIndex - 1
            v.past < 0 -> if (step < 0) history.lastIndex else return
            else -> v.past + step
        }
        val p = history.getOrNull(at) ?: return
        view = CalcView(Editor(p.row.copy())).also { it.outcome = p.outcome.copy(); it.past = at }
    }

    /** AC. What it clears depends on where you are. */
    private fun allClear() {
        waiting = Waiting.NOTHING
        val hadOverlay = overlay != null
        val wasError = overlay is ErrorOverlay
        overlay = null
        if (hadOverlay && !wasError) return
        val v = view
        view = when {
            v is GridView && v.editor != null -> { v.editor = null; v }
            v is GridView && v.kind == GridKind.TABLE -> FunctionView(Editor(function.copy()))
            v is GridView && v.kind == GridKind.EQUATION -> v
            v is AnswerView -> v.back
            v is AskView && v.editor != null && !wasError -> { v.editor = null; v }
            v is AskView && mode == Mode.TABLE -> FunctionView(Editor(function.copy()))
            v is FunctionView && wasError -> v
            v is FunctionView -> FunctionView(Editor())
            else -> CalcView()
        }
    }

    // ------------------------------------------------------------------ Running calculations

    private fun context() = Context(
        mode, setup, vars, ans, matrices, vectors,
        if (mode == Mode.STAT) Stats(statType, data.map { it[0] }, data.map { it[1] }, data.map { it[2] }) else null,
    ) { cancelRequested }

    private fun parse(row: Row) = Parser.parse(row, mode, base)

    private fun equals() {
        when (val v = view) {
            is CalcView -> when {
                v.rest.isNotEmpty() -> run(v, v.rest)
                v.again != null -> v.again!!()
                v.editor.isEmpty -> Unit
                else -> run(v, parse(v.editor.root))
            }
            is FunctionView -> startTable(v)
            is AskView -> v.enter(v.editor?.takeIf { !it.isEmpty }?.let { evaluate(it.root) } ?: v.current)
            is GridView -> enterCell(v)
            is AnswerView -> if (v.at < v.answers.lastIndex) v.at++ else view = v.back
        }
    }

    /** Evaluates a value typed into a prompt or grid cell. */
    private fun evaluate(row: Row): Num {
        val s = parse(row).singleOrNull() ?: syntaxError()
        if (s.right != null || s.display != null) syntaxError()
        return s.left.num(context()).withDms(false)
    }

    /** Runs the first of [statements] and leaves the others for the next press of =. */
    private fun run(v: CalcView, statements: List<Statement>) {
        val s = statements.first()
        if (s.right != null || s.solveFor != null) syntaxError(v.editor.root, 0)
        finish(v, s.left.eval(context()), s.display, statements.drop(1))
    }

    /** Shows [value] as the answer to the current line, and remembers it. */
    private fun finish(v: CalcView, value: Value, display: Tok?, rest: List<Statement> = emptyList(), again: (() -> Unit)? = null, suffix: String = "") {
        when (value) {
            is Mat -> { matrices[Tok.MATANS] = value; view = resultGrid(value); return }
            is Vect -> { vectors[Tok.VCTANS] = value; view = resultGrid(value); return }
            is PairValue -> { vars[Tok.X] = value.first; vars[Tok.Y] = value.second; ans = value.first }
            is Num, is Cplx -> ans = value
        }
        val o = outcome(value, v.editor.root, display)
        remember(v.editor.root, o)
        v.outcome = o
        v.rest = rest
        v.past = -1
        v.again = again
        v.suffix = suffix
    }

    private fun outcome(value: Value, row: Row, display: Tok? = null): Outcome {
        val form = when {
            value is Num && value.dms -> Formatter.Form.SEXAGESIMAL
            // Line format only answers in fractions when a fraction was typed.
            !setup.textbook && !row.any { it == Tok.FRACBAR } -> Formatter.Form.DECIMAL
            else -> Formatter.Form.STANDARD
        }
        val polar = if (display == null) setup.polar else display == Tok.TO_POLAR
        return Outcome(value, form, setup.mixedFractions, polar)
    }

    private fun remember(row: Row, o: Outcome) {
        val code = RowCodec.encode(row)
        if (history.isNotEmpty() && RowCodec.encode(history.last().row) == code) history.removeAt(history.lastIndex)
        history += Past(row.copy(), o)
        if (history.size > HISTORY_LIMIT) history.removeAt(0)
    }

    private fun store(t: Tok) {
        val line = lineOrAns(view as? CalcView ?: return)
        val value = parse(line.editor.root).singleOrNull()?.takeIf { it.right == null }?.left?.eval(context()) ?: syntaxError()
        if (value !is Num && value !is Cplx) mathError()
        vars[t] = value
        view = line
        finish(line, value, null, suffix = "→${t.text}")
    }

    private fun recall(t: Tok) {
        val v = view
        // In a prompt or grid, RCL types the variable instead of leaving the screen.
        if (v !is CalcView && (v as? GridView)?.kind != GridKind.RESULT) return typeToken(t)
        val line = CalcView()
        line.editor.insert(t)
        view = line
        finish(line, vars[t] ?: Num.ZERO, null)
    }

    /** The current line, or a new one holding Ans when there is nothing unfinished to use. */
    private fun lineOrAns(v: CalcView): CalcView =
        if (v.outcome == null && !v.editor.isEmpty) v else CalcView().also { it.editor.insert(Tok.ANS) }

    private fun addToMemory(sign: Int) {
        val line = lineOrAns(view as? CalcView ?: return)
        val value = parse(line.editor.root).singleOrNull()?.takeIf { it.right == null }?.left?.eval(context()) ?: syntaxError()
        val m = vars[Tok.M] ?: Num.ZERO
        vars[Tok.M] = if (sign > 0) Ops.add(m, value) else Ops.sub(m, value)
        view = line
        finish(line, value, null, suffix = if (sign > 0) "M+" else "M−")
    }

    // ---- CALC and SOLVE ----

    /** The letters used in an expression, in the order they appear. */
    private fun lettersIn(row: Row): List<Tok> {
        val out = LinkedHashSet<Tok>()
        row.any { if (it in Parser.VARIABLES) out += it; false }
        return out.toList()
    }

    private fun askAll(row: Row, letters: List<Tok>, labels: (Tok) -> String, done: () -> Unit) {
        val t = letters.firstOrNull() ?: return done()
        view = AskView(row.copy(), labels(t), vars[t] as? Num ?: Num.ZERO) { n ->
            vars[t] = n
            askAll(row, letters.drop(1), labels, done)
        }
    }

    private fun calc() {
        val v = view as? CalcView ?: return
        if (mode != Mode.COMP && mode != Mode.CMPLX || v.editor.isEmpty) return
        val row = v.editor.root.copy()
        parse(row)
        fun go() {
            // For Y=2X+1 only the right-hand side needs values.
            val eq = row.items.indexOfFirst { it is Sym && it.t == Tok.EQ }
            val used = if (eq < 0) row else Row().also { r -> row.items.drop(eq + 1).forEach { r.items.add(it) } }
            askAll(row, lettersIn(used), { "${it.text}?" }) {
                val line = CalcView(Editor(row.copy()))
                view = line
                val all = parse(row)
                val s = all.first()
                finish(line, (s.right ?: s.left).eval(context()), s.display, all.drop(1), again = ::go)
            }
        }
        go()
    }

    private fun solve() {
        val v = view as? CalcView ?: return
        if (mode != Mode.COMP || v.editor.isEmpty) return
        val row = v.editor.root.copy()
        val s = parse(row).singleOrNull() ?: syntaxError()
        if (row.any { it in UNSOLVABLE }) syntaxError()
        val t = s.solveFor ?: Tok.X
        // The ",B" on the end names the unknown; it does not count as using it.
        val letters = lettersIn(row)
        val body = if (s.solveFor == null) row else Row().also { r -> row.items.dropLast(2).forEach { r.items.add(it) } }
        if (t !in lettersIn(body)) throw CalcError(ErrorKind.VARIABLE)
        fun go() {
            askAll(row, letters - t + t, { if (it == t) "Solve for ${it.text}" else "${it.text}?" }) {
                val guess = (vars[t] as? Num ?: Num.ZERO).v
                val root = Numeric.solve(context(), s.left, s.right, t, guess)
                vars[t] = root.x
                val line = CalcView(Editor(row.copy()))
                view = line
                finish(line, root.x, null, again = ::go)
                line.outcome!!.also { it.residual = root.residual; it.solvedFor = t; it.form = Formatter.Form.DECIMAL }
            }
        }
        go()
    }

    // ---- Changing how an answer is shown ----

    private fun shownOutcome(): Outcome? = when (val v = view) {
        is CalcView -> v.outcome
        is AnswerView -> v.answers[v.at].second
        else -> null
    }

    private fun toggleForm() {
        val o = shownOutcome() ?: return
        if (mode == Mode.BASE_N) return
        o.eng = null
        o.form = if (o.form == Formatter.Form.STANDARD) Formatter.Form.DECIMAL else Formatter.Form.STANDARD
    }

    private fun toggleMixed() {
        val o = shownOutcome() ?: return
        if (o.form != Formatter.Form.STANDARD) o.form = Formatter.Form.STANDARD else o.mixed = !o.mixed
        o.eng = null
    }

    private fun toggleSexagesimal(o: Outcome) {
        if (o.value !is Num) return
        o.eng = null
        o.form = if (o.form == Formatter.Form.SEXAGESIMAL) Formatter.Form.DECIMAL else Formatter.Form.SEXAGESIMAL
    }

    private fun engineering(step: Int) {
        val o = shownOutcome() ?: return
        if (o.value !is Num || mode == Mode.BASE_N) return
        o.eng = (o.eng?.plus(step) ?: if (step > 0) 0 else -1).coerceIn(-4, 4)
    }

    private fun changeBase(b: Base) {
        base = b
        // Digits typed in one base may mean nothing in another, so an unfinished line starts over.
        (view as? CalcView)?.let { if (it.outcome == null) view = CalcView() }
    }

    // ------------------------------------------------------------------ Grids

    private fun statLimit() = when (1 + (if (statType.paired) 1 else 0) + (if (setup.frequency) 1 else 0)) { 1 -> 80; 2 -> 40; else -> 26 }

    private fun statColumns() = buildList {
        add("x")
        if (statType.paired) add("y")
        if (setup.frequency) add("FREQ")
    }

    /** Which of the stored x, y, frequency values a STAT column shows. */
    private fun statSlot(c: Int) = when (statColumns()[c]) { "x" -> 0; "y" -> 1; else -> 2 }

    private fun statGrid() = GridView(GridKind.STAT, "", statColumns(), { "${it + 1}" }, data)

    private fun matrixGrid(t: Tok): GridView {
        val m = matrices[t] ?: dimensionError()
        return GridView(GridKind.MATRIX, t.text, List(m.cols) { "${it + 1}" }, { "${it + 1}" }, m.toCells(), t)
    }

    private fun Mat.toCells() = MutableList(rows) { r -> MutableList(cols) { c -> this[r, c] } }

    private fun vectorGrid(t: Tok): GridView {
        val v = vectors[t] ?: dimensionError()
        return GridView(GridKind.VECTOR, t.text, List(v.items.size) { "${it + 1}" }, { "" }, mutableListOf(v.items.toMutableList()), t)
    }

    private fun resultGrid(m: Mat) =
        GridView(GridKind.RESULT, "MatAns", List(m.cols) { "${it + 1}" }, { "${it + 1}" }, m.toCells(), Tok.MATANS)

    private fun resultGrid(v: Vect) =
        GridView(GridKind.RESULT, "VctAns", List(v.items.size) { "${it + 1}" }, { "" }, mutableListOf(v.items.toMutableList()), Tok.VCTANS)

    private fun equationGrid(type: Int): GridView {
        equation = type
        val rows = if (type <= 2) type + 1 else 1
        val cols = when (type) { 1, 3 -> 3; else -> 4 }
        return GridView(
            GridKind.EQUATION, "", listOf("a", "b", "c", "d").take(cols), { if (type <= 2) "${it + 1}" else "" },
            MutableList(rows) { MutableList(cols) { Num.ZERO } },
        )
    }

    private fun enterCell(g: GridView) {
        val e = g.editor
        if (e == null || e.isEmpty) {
            if (g.kind == GridKind.EQUATION) solveEquation(g) else if (g.kind != GridKind.STAT) stepCell(g)
            return
        }
        val n = evaluate(e.root)
        when (g.kind) {
            GridKind.STAT -> {
                if (g.r == data.size) data += mutableListOf(Num.ZERO, Num.ZERO, Num.ONE)
                val slot = statSlot(g.c)
                if (slot == 2 && n.v < 0) mathError()
                data[g.r][slot] = n
                if (g.r < statLimit() - 1) g.r++
            }
            else -> {
                g.cells[g.r][g.c] = n
                when (g.kind) {
                    GridKind.MATRIX -> matrices[g.target!!] = Mat(g.cells.size, g.columns.size, g.cells.flatten())
                    GridKind.VECTOR -> vectors[g.target!!] = Vect(g.cells[0].toList())
                    else -> Unit
                }
                stepCell(g)
            }
        }
        g.editor = null
    }

    /** Moves on to the next cell, row by row. */
    private fun stepCell(g: GridView) {
        if (g.c < g.columns.lastIndex) g.c++ else if (g.r < g.cells.lastIndex) { g.r++; g.c = 0 }
    }

    private fun solveEquation(g: GridView) {
        val m = g.cells
        val answers: List<Pair<String, Value>> = when (equation) {
            1, 2 -> Equations.linear(m).mapIndexed { i, x -> "XYZ"[i].toString() to x }
            3 -> number(Equations.quadratic(m[0][0], m[0][1], m[0][2]))
            else -> number(Equations.cubic(m[0][0], m[0][1], m[0][2], m[0][3]))
        }
        view = AnswerView(answers.map { (l, x) -> "$l=" to outcome(x, Row()).also { if (!setup.textbook) it.form = Formatter.Form.DECIMAL } }, g)
    }

    private fun number(roots: List<Value>) = roots.mapIndexed { i, x -> (if (roots.size == 1) "X" else "X" + "₁₂₃"[i]) to x }

    private fun startTable(v: FunctionView) {
        if (v.editor.isEmpty) return
        val s = parse(v.editor.root).singleOrNull()?.takeIf { it.right == null } ?: syntaxError(v.editor.root, 0)
        function = v.editor.root.copy()
        view = AskView(null, "Start?", tableRange[0]) { a ->
            tableRange[0] = a
            view = AskView(null, "End?", tableRange[1]) { b ->
                tableRange[1] = b
                view = AskView(null, "Step?", tableRange[2]) { step ->
                    tableRange[2] = step
                    makeTable(s.left, a, b, step)
                }
            }
        }
    }

    private val tableRange = mutableListOf(Num.of(1), Num.of(5), Num.of(1))

    private fun makeTable(f: Node, a: Num, b: Num, step: Num) {
        if (step.v <= 0 || b.v < a.v) mathError()
        if ((b.v - a.v) / step.v > TABLE_LIMIT - 1 + 1e-9) throw CalcError(ErrorKind.MEMORY)
        val c = context()
        val cells = mutableListOf<MutableList<Num>>()
        c.withVariable(Tok.X) {
            var x = a
            while (x.v <= b.v) {
                vars[Tok.X] = x
                // One undefined point should not lose the rest of the table.
                val y = try { f.num(c) } catch (e: CalcError) { if (e.kind == ErrorKind.MATH) UNDEFINED else throw e }
                cells += mutableListOf(x, y)
                x = Ops.add(x, step)
            }
        }
        view = GridView(GridKind.TABLE, "", listOf("X", "F(X)"), { "${it + 1}" }, cells)
    }

    // ------------------------------------------------------------------ Menus

    private fun menu(title: String, vararg pages: List<Option>) = MenuOverlay(title, pages.toList())

    /** A menu whose entries simply type a symbol. */
    private fun tokenMenu(title: String, toks: List<Tok>) = menu(title, toks.map { t -> option(t) })
    private fun option(t: Tok) = Option(t.text.trimEnd('(')) { typeToken(t) }

    private fun overlayKey(o: Overlay, key: Key, layer: Layer) {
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

    private fun pickerKey(o: PickerOverlay, key: Key) {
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
    private fun goToError(e: CalcError) {
        overlay = null
        val v = view
        if (v is CalcView) { v.outcome = null; v.rest = emptyList(); v.again = null }
        val ed = activeEditor() ?: return
        val inTree = e.row?.let { r -> generateSequence(r) { it.outer }.last() === ed.root } == true
        if (inTree) ed.moveTo(e.row!!, e.index) else ed.end()
    }

    private fun modeMenu() = menu("MODE", Mode.entries.map { m -> Option(m.label) { enter(m) } })

    private fun enter(m: Mode) {
        mode = m
        base = Base.DEC
        view = CalcView()
        when (m) {
            Mode.STAT -> overlay = statTypeMenu()
            Mode.EQN -> {
                view = equationGrid(1)
                overlay = menu("EQN", (1..4).map { t -> Option(EQUATIONS[t - 1]) { view = equationGrid(t) } })
            }
            Mode.MATRIX -> overlay = pickMatrix("Matrix?") { matrixSize(it) }
            Mode.VECTOR -> overlay = pickVector("Vector?") { vectorSize(it) }
            Mode.TABLE -> view = FunctionView(Editor(function.copy()))
            else -> Unit
        }
    }

    private fun statTypeMenu() = menu("STAT", StatType.entries.map { t ->
        Option(t.label) {
            if (t.paired != statType.paired) data.clear()
            statType = t
            view = statGrid()
        }
    })

    private fun statMenu(): Overlay {
        fun sub(title: String, vararg t: Tok) = { overlay = tokenMenu(title, t.toList()) }
        val paired = statType.paired
        val quad = statType == StatType.QUADRATIC
        return menu("STAT", listOf(
            Option("Type") { overlay = statTypeMenu() },
            Option("Data") { view = statGrid() },
            Option("Edit") {
                overlay = menu("Edit", listOf(
                    Option("Ins") {
                        val g = view as? GridView
                        if (g?.kind == GridKind.STAT && g.r < data.size && data.size < statLimit()) data.add(g.r, mutableListOf(Num.ZERO, Num.ZERO, Num.ONE))
                    },
                    Option("Del-A") { data.clear(); view = statGrid() },
                ))
            },
            Option("Sum", if (paired) sub("Sum", Tok.S_X2, Tok.S_X, Tok.S_Y2, Tok.S_Y, Tok.S_XY, Tok.S_X3, Tok.S_X2Y, Tok.S_X4) else sub("Sum", Tok.S_X2, Tok.S_X)),
            Option("Var", if (paired) sub("Var", Tok.S_N, Tok.S_MX, Tok.S_SX, Tok.S_SX1, Tok.S_MY, Tok.S_SY, Tok.S_SY1) else sub("Var", Tok.S_N, Tok.S_MX, Tok.S_SX, Tok.S_SX1)),
            Option("MinMax", if (paired) sub("MinMax", Tok.S_MINX, Tok.S_MAXX, Tok.S_MINY, Tok.S_MAXY) else sub("MinMax", Tok.S_MINX, Tok.S_MAXX)),
            when {
                !paired -> Option("Distr", sub("Distr", Tok.PT, Tok.QT, Tok.RT, Tok.TNORM))
                quad -> Option("Reg", sub("Reg", Tok.S_A, Tok.S_B, Tok.S_C, Tok.XHAT1, Tok.XHAT2, Tok.YHAT))
                else -> Option("Reg", sub("Reg", Tok.S_A, Tok.S_B, Tok.S_R, Tok.XHAT, Tok.YHAT))
            },
        ))
    }

    private fun baseMenu() = menu("BASE",
        listOf(Tok.AND, Tok.OR, Tok.XOR, Tok.XNOR, Tok.NOT, Tok.NEGF).map(::option),
        listOf(Tok.BD, Tok.BH, Tok.BB, Tok.BO).map(::option),
    )

    private fun pickMatrix(title: String, then: (Tok) -> Unit) =
        menu(title, listOf(Tok.MATA, Tok.MATB, Tok.MATC).map { t -> Option(t.text) { then(t) } })

    private fun matrixSize(t: Tok) {
        fun size(r: Int, c: Int) = Option("$r×$c") {
            matrices[t] = Mat.build(r, c) { _, _ -> Num.ZERO }
            view = matrixGrid(t)
        }
        overlay = menu(t.text, listOf(size(3, 3), size(3, 2), size(3, 1), size(2, 3), size(2, 2), size(2, 1)), listOf(size(1, 3), size(1, 2), size(1, 1)))
    }

    private fun matrixMenu() = menu("MATRIX", listOf(
        Option("Dim") { overlay = pickMatrix("Matrix?") { matrixSize(it) } },
        Option("Data") { overlay = pickMatrix("Matrix?") { if (it in matrices) view = matrixGrid(it) else matrixSize(it) } },
        option(Tok.MATA), option(Tok.MATB), option(Tok.MATC), option(Tok.MATANS), option(Tok.DET), option(Tok.TRN),
    ))

    private fun pickVector(title: String, then: (Tok) -> Unit) =
        menu(title, listOf(Tok.VCTA, Tok.VCTB, Tok.VCTC).map { t -> Option(t.text) { then(t) } })

    private fun vectorSize(t: Tok) {
        fun size(n: Int) = Option("$n") { vectors[t] = Vect(List(n) { Num.ZERO }); view = vectorGrid(t) }
        overlay = menu(t.text, listOf(size(3), size(2)))
    }

    private fun vectorMenu() = menu("VECTOR", listOf(
        Option("Dim") { overlay = pickVector("Vector?") { vectorSize(it) } },
        Option("Data") { overlay = pickVector("Vector?") { if (it in vectors) view = vectorGrid(it) else vectorSize(it) } },
        option(Tok.VCTA), option(Tok.VCTB), option(Tok.VCTC), option(Tok.VCTANS), Option("Dot") { typeToken(Tok.DOTP) },
    ))

    private fun setupMenu(): Overlay {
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
                Option("CMPLX") { overlay = menu("CMPLX", listOf(set("a+bi") { it.copy(polar = false) }, set("r∠θ") { it.copy(polar = true) })) },
                Option("STAT") { overlay = menu("Frequency?", listOf(Option("ON") { setFrequency(true) }, Option("OFF") { setFrequency(false) })) },
                Option("Disp") { overlay = menu("Disp", listOf(set("Dot") { it.copy(decimalComma = false) }, set("Comma") { it.copy(decimalComma = true) })) },
                Option("◂CONT▸") { overlay = ContrastOverlay },
            ),
        )
    }

    private fun switchFormat(textbook: Boolean) {
        if (setup.textbook != textbook) {
            // Templates and line functions do not mix, so lines from the other format are dropped.
            history.clear()
            function = Row()
            view = if (mode == Mode.TABLE) FunctionView(Editor()) else if (view is CalcView) CalcView() else view
        }
        setup = setup.copy(textbook = textbook)
    }

    private fun setFrequency(on: Boolean) {
        if (setup.frequency == on) return
        setup = setup.copy(frequency = on)
        data.forEach { it[2] = Num.ONE }
        if ((view as? GridView)?.kind == GridKind.STAT) view = statGrid()
    }

    private fun clearMenu() = menu("CLR", listOf(
        Option("Setup") { overlay = ConfirmOverlay("Reset Setup?") { resetSetup() } },
        Option("Memory") { overlay = ConfirmOverlay("Clear Memory?") { resetMemory() } },
        Option("All") { overlay = ConfirmOverlay("Reset All?") { resetSetup(); resetMemory(); history.clear() } },
    ))

    private fun resetSetup() {
        setup = Setup()
        mode = Mode.COMP
        view = CalcView()
    }

    private fun resetMemory() {
        vars.clear()
        ans = Num.ZERO
        matrices.clear()
        vectors.clear()
        data.clear()
        // Any open grid was showing data that is now gone.
        view = when (view) {
            is FunctionView, is CalcView -> view
            else -> if (mode == Mode.EQN) equationGrid(maxOf(1, equation)) else if (mode == Mode.TABLE) FunctionView(Editor(function.copy())) else CalcView()
        }
    }

    private fun constantList() = PickerOverlay("CONSTANT", CONSTANTS.map { it.symbol to it.name }) { typeToken(Tok.CONST, it) }
    private fun conversionList() = PickerOverlay("CONVERSION", CONVERSIONS.map { "${it.from}▸${it.to}" to "" }) { typeToken(Tok.CONV, it) }

    // ------------------------------------------------------------------ Showing it

    fun display(): Display {
        val v = view
        val calc = v as? CalcView
        val o = overlay
        val status = Status(
            shift, alpha, (vars[Tok.M] as? Num)?.isZero == false || vars[Tok.M] is Cplx,
            waiting == Waiting.STO, waiting == Waiting.RCL, mode, setup.angle, setup.style, setup.textbook,
            if (mode == Mode.BASE_N) base else null,
            up = when {
                o is MenuOverlay -> o.page > 0
                o != null -> false
                calc != null -> if (calc.past >= 0) calc.past > 0 else history.size > if (calc.outcome != null) 1 else 0
                v is AnswerView -> v.at > 0
                v is GridView -> v.r > 0
                else -> false
            },
            down = when {
                o is MenuOverlay -> o.page < o.pages.lastIndex
                o != null -> false
                calc != null -> calc.past in 0 until history.lastIndex
                v is AnswerView -> v.at < v.answers.lastIndex
                v is GridView -> v.r < lastRow(v)
                else -> false
            },
            more = calc?.rest?.isNotEmpty() == true,
            contrast = setup.contrast,
        )
        return Display(status, o?.let(::show) ?: show(v), off)
    }

    private fun show(o: Overlay): Content = when (o) {
        is MenuOverlay -> Content.Menu(o.title, o.pages[o.page].map { it.label }, o.page, o.pages.size)
        is DigitOverlay -> Content.Notice(o.title, emptyList())
        is PickerOverlay -> Content.Picker(o.title, o.entries, o.selected, o.typed)
        is ErrorOverlay -> Content.Notice(o.error.kind.label, listOf("[AC]  Cancel", "[◂][▸]  Go to error"))
        is ConfirmOverlay -> Content.Notice(o.question, listOf("[=]  Yes", "[AC]  Cancel"))
        is DoneOverlay -> Content.Notice(o.message, listOf("Press any key"))
        is ContrastOverlay -> Content.Notice("Contrast", listOf("◂ LIGHT    DARK ▸", "●".repeat(setup.contrast) + "○".repeat(10 - setup.contrast)))
    }

    private fun show(v: View): Content = when (v) {
        is CalcView -> {
            val o = v.outcome
            if (o == null) Content.Entry(Line.of(v.editor), emptyList())
            else Content.Entry(Line(v.editor.root.copy().also { if (v.suffix.isNotEmpty()) it.text(v.suffix) }), answerRows(o))
        }
        is FunctionView -> Content.Entry(Line.of(v.editor), emptyList(), "f(X)=")
        is AskView -> Content.Ask(v.expression?.copy(), v.label, v.editor?.let(Line::of) ?: Line(Formatter(setup).decimal(v.current.v)))
        is AnswerView -> v.answers[v.at].let { (l, o) -> Content.Answer(l, answerRows(o)) }
        is GridView -> show(v)
    }

    private fun show(g: GridView): Content.Grid {
        val f = Formatter(setup)
        fun value(r: Int, c: Int): Num? = if (g.kind == GridKind.STAT) data.getOrNull(r)?.get(statSlot(c)) else g.cells[r][c]
        fun cell(r: Int, c: Int): Row? = value(r, c)?.let { if (it === UNDEFINED) Row().text("ERROR") else f.decimal(it.v) }
        val rows = lastRow(g) + 1
        val selected = value(g.r, g.c)
        val footer = g.editor?.let(Line::of) ?: Line(
            when {
                selected == null -> Row()
                selected === UNDEFINED -> Row().text("ERROR")
                setup.textbook -> f.real(selected)
                else -> f.decimal(selected.v)
            }
        )
        return Content.Grid(g.corner, g.columns, List(rows, g.rowNames), List(rows) { r -> List(g.columns.size) { c -> cell(r, c) } }, g.r, g.c, footer)
    }

    private fun answerRows(o: Outcome): List<Row> {
        val f = Formatter(setup)
        val x = o.value
        return when {
            mode == Mode.BASE_N && x is Num -> listOf(Row().text(
                if (x.isInt && abs(x.v) <= 2147483648.0) f.based(x.v.toLong().toInt(), base) else "Math ERROR"))
            x is Num && o.eng != null -> listOf(f.engineering(x.v, o.eng!!))
            o.solvedFor != null -> listOf(
                Row().text("${o.solvedFor!!.text}=").also { f.real(x as Num, o.form).copyInto(it) },
                Row().text("L−R=").also { r -> f.decimal(o.residual!!.v).copyInto(r) },
            )
            x is Num -> listOf(f.real(x, o.form, o.mixed))
            x is Cplx -> f.complex(x, o.form, o.polar, setup.angle)
            x is PairValue -> listOf(
                Row().text(if (x.polar) "r=" else "X=").also { f.real(x.first, o.form).copyInto(it) },
                Row().text(if (x.polar) "θ=" else "Y=").also { f.real(x.second, o.form).copyInto(it) },
            )
            else -> emptyList()
        }
    }

    // ------------------------------------------------------------------ Saving

    /** Everything worth keeping between launches, as plain strings. */
    fun save(): Map<String, String> = buildMap {
        put("setup", with(setup) { listOf(textbook, angle, style, digits, mixedFractions, polar, frequency, decimalComma, contrast).joinToString(",") })
        put("mode", mode.name)
        put("stat", statType.name)
        put("ans", ValueCodec.encode(ans))
        put("vars", vars.entries.joinToString("|") { "${it.key.name}=${ValueCodec.encode(it.value)}" })
        put("mats", matrices.entries.joinToString("|") { (k, m) -> "${k.name}=${m.rows}x${m.cols}=" + m.cells.joinToString(" ") { ValueCodec.encode(it) } })
        put("vcts", vectors.entries.joinToString("|") { (k, m) -> "${k.name}=" + m.items.joinToString(" ") { ValueCodec.encode(it) } })
        put("data", data.joinToString("|") { r -> r.joinToString(" ") { ValueCodec.encode(it) } })
        put("function", RowCodec.encode(function))
        // Only real and complex answers are kept; the rest are cheap to work out again.
        put("history", history.filter { it.outcome.value is Num || it.outcome.value is Cplx }
            .joinToString("\n") { "${RowCodec.encode(it.row)}\t${ValueCodec.encode(it.outcome.value)}\t${it.outcome.form}" })
        (view as? CalcView)?.takeIf { it.outcome == null }?.let { put("line", RowCodec.encode(it.editor.root)) }
    }

    /** Restores what [save] produced. Anything unreadable is skipped rather than stopping the app from opening. */
    fun restore(m: Map<String, String>) {
        fun part(key: String, f: (String) -> Unit) { m[key]?.takeIf { it.isNotEmpty() }?.let { runCatching { f(it) } } }
        part("setup") {
            val p = it.split(',')
            setup = Setup(p[0].toBoolean(), Angle.valueOf(p[1]), NumberStyle.valueOf(p[2]), p[3].toInt(), p[4].toBoolean(), p[5].toBoolean(), p[6].toBoolean(), p[7].toBoolean(), p[8].toInt())
        }
        part("stat") { statType = StatType.valueOf(it) }
        part("ans") { ans = ValueCodec.decode(it) }
        part("vars") { s -> s.split('|').forEach { vars[Tok.valueOf(it.substringBefore('='))] = ValueCodec.decode(it.substringAfter('=')) } }
        part("mats") { s ->
            s.split('|').forEach {
                val (k, size, cells) = it.split('=')
                val (r, c) = size.split('x').map(String::toInt)
                matrices[Tok.valueOf(k)] = Mat(r, c, cells.split(' ').map { x -> ValueCodec.decode(x) as Num })
            }
        }
        part("vcts") { s -> s.split('|').forEach { vectors[Tok.valueOf(it.substringBefore('='))] = Vect(it.substringAfter('=').split(' ').map { x -> ValueCodec.decode(x) as Num }) } }
        part("data") { s -> s.split('|').forEach { r -> data += r.split(' ').map { ValueCodec.decode(it) as Num }.toMutableList() } }
        part("function") { function = RowCodec.decode(it) }
        part("history") { s ->
            s.lines().forEach { l ->
                val (row, value, form) = l.split('\t')
                history += Past(RowCodec.decode(row), Outcome(ValueCodec.decode(value), Formatter.Form.valueOf(form), setup.mixedFractions, setup.polar))
            }
        }
        part("mode") {
            mode = Mode.valueOf(it)
            view = when (mode) {
                Mode.EQN -> equationGrid(1)
                Mode.TABLE -> FunctionView(Editor(function.copy()))
                else -> CalcView()
            }
        }
        part("line") { if (view is CalcView) view = CalcView(Editor(RowCodec.decode(it))) }
    }

    private companion object {
        const val HISTORY_LIMIT = 100
        const val TABLE_LIMIT = 30

        /** Marks a table row where the function has no value. */
        val UNDEFINED = Num.of(0L)

        val PASTE = ('0'..'9').associateWith { Tok.digit(it - '0') } + mapOf(
            '.' to Tok.DOT, 'E' to Tok.EXP, '+' to Tok.ADD, '-' to Tok.SUB, '*' to Tok.MUL, '/' to Tok.DIV, '(' to Tok.LP, ')' to Tok.RP,
        )

        val BASE_KEYS = mapOf(Key.SQUARE to Base.DEC, Key.POWER to Base.HEX, Key.LOG to Base.BIN, Key.LN to Base.OCT)
        val HYPERBOLIC = listOf(Tok.SINH, Tok.COSH, Tok.TANH, Tok.ASINH, Tok.ACOSH, Tok.ATANH)
        val UNSOLVABLE = setOf(Tok.INTF, Tok.DERF, Tok.SUMF, Tok.POL, Tok.REC, Tok.COLON)
        val EQUATIONS = listOf("aₙX+bₙY=cₙ", "aₙX+bₙY+cₙZ=dₙ", "aX²+bX+c=0", "aX³+bX²+cX+d=0")
    }
}
