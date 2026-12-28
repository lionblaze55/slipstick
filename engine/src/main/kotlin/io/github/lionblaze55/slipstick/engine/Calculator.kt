package io.github.lionblaze55.slipstick.engine

/**
 * The calculator: takes key presses, keeps all the state, and describes what to show.
 *
 * The app only needs what is public here: [press] for a key, [display] for what to draw, [save] and
 * [restore] to keep everything between launches, and a few things a finger can do that keys cannot.
 *
 * A key goes through these steps:
 *  1. [press] notes SHIFT and ALPHA and catches errors.
 *  2. [dispatch] offers it to an open menu first, then to a waiting STO or RCL.
 *  3. [command] handles keys that do something, such as = and DEL.
 *  4. Anything left types something. [Typing] in Key.kt knows what.
 *
 * The class is spread over several files, as extension functions on Calculator, to keep each one short:
 *  - Calculator.kt: the state, the keys, typing and moving the cursor
 *  - Views.kt: the kinds of screens there are
 *  - Running.kt: =, memory, CALC and SOLVE
 *  - Answers.kt: S⇔D, ENG and other ways to show an answer
 *  - Grids.kt: STAT, EQN, MATRIX, VECTOR and TABLE
 *  - Menus.kt: every menu
 *  - DisplayBuilder.kt: what the screen should show
 *  - Saving.kt: saving and restoring
 * That is why the state below is internal rather than private. Nothing outside the engine can reach it.
 *
 * Not thread safe. The app calls everything from one background thread. Only [cancel] may be called
 * from another.
 */
class Calculator {
    // ---- Settings and modes ----

    var setup = Setup()
        internal set
    var mode = Mode.COMP
        internal set

    /** The number base in BASE-N mode. */
    internal var base = Base.DEC
    internal var statType = StatType.ONE_VAR

    /** Which of the [EQUATIONS] is being solved, from 1. */
    internal var equation = 1

    // ---- What is in memory ----

    /** The letters A, B, C, D, X, Y and M. One that isn't here is 0. */
    internal val vars = mutableMapOf<Token, Value>()
    internal var ans: Value = Num.ZERO
    internal val matrices = mutableMapOf<Token, Matrix>()
    internal val vectors = mutableMapOf<Token, Vector>()

    /** STAT data as rows of x, y, frequency. All three are always there, even when a column is hidden. */
    internal val data = mutableListOf<MutableList<Num>>()

    /** Finished calculations, oldest first. */
    internal val history = mutableListOf<HistoryEntry>()

    /** The f(X) of TABLE mode, and the start, end and step last used with it. */
    internal var function = Row()
    internal val tableRange = mutableListOf(Num.of(1), Num.of(5), Num.of(1))

    // ---- What is on screen ----

    internal var view: View = CalcView()
    internal var overlay: Overlay? = null

    /** SHIFT and ALPHA last for one key. At most one of them is on. */
    internal var shift = false
    internal var alpha = false
    internal var waiting = Waiting.NOTHING

    /** After SHIFT AC. Only ON does anything then. */
    internal var off = false

    /** Set from another thread by [cancel] and looked at in [Context.tick]. */
    @Volatile internal var cancelRequested = false

    // ---- For the app ----

    /** What to draw right now. It never changes after this, so it can be read from any thread. */
    fun display(): Display = buildDisplay()

    /** Everything worth keeping between launches, as plain strings. */
    fun save(): Map<String, String> = saveState()

    /** Restores what [save] produced. Anything unreadable is skipped rather than stopping the app from opening. */
    fun restore(saved: Map<String, String>) = restoreState(saved)

    /** The answer on screen as text, or null if there is none. */
    fun answerText(decimal: Boolean): String? = textOfAnswer(decimal)

    /** Stops a long calculation that is running in [press]. */
    fun cancel() { cancelRequested = true }

    /** Presses one key. Errors become an error message on screen, so this never throws. */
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

    /** Moves to a tapped cell of a grid. */
    fun selectCell(r: Int, c: Int) {
        val g = view as? GridView ?: return
        if (overlay != null || r !in 0..lastRow(g) || c !in g.columns.indices) return
        g.editor = null
        g.row = r
        g.column = c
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

    /** Types a pasted number or simple sum. Returns false, changing nothing, if it holds anything else. */
    fun paste(text: String): Boolean {
        val clean = text.trim().replace('−', '-').replace('×', '*').replace('÷', '/').replace(" ", "")
        if (overlay != null || clean.isEmpty() || clean.length > 100) return false
        val toks = clean.map { PASTE[it.uppercaseChar()] ?: return false }
        toks.forEach { typeToken(it) }
        return true
    }

    // ---- What a key does ----

    /** Finds out who gets the key. The order matters: see the steps at the top of this file. */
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
        if (key == Key.DMS && layer != Layer.ALPHA && mode != Mode.BASE_N) {
            (view as? CalcView)?.outcome?.let { return toggleSexagesimal(it) }
        }
        Typing.lookup(key, layer, mode, setup.textbook)?.let { type(it) }
    }

    /**
     * Keys that do something rather than type something. Returns false if this is not one of them.
     * This is the table to change when a key should do something else.
     */
    private fun command(key: Key, layer: Layer): Boolean {
        when (layer) {
            Layer.PLAIN -> when (key) {
                Key.EQUALS -> pressEquals()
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
                Key.N2 -> if (mode == Mode.CMPLX) {
                    overlay = tokenMenu("CMPLX", listOf(Token.ARG, Token.CONJG, Token.TO_POLAR, Token.TO_RECT))
                }
                Key.N3 -> if (mode == Mode.BASE_N) overlay = baseMenu()
                Key.N4 -> if (mode == Mode.MATRIX) overlay = matrixMenu()
                Key.N5 -> if (mode == Mode.VECTOR) overlay = vectorMenu()
                Key.ANS -> if (mode != Mode.BASE_N) overlay = tokenMenu("DRG▸", listOf(Token.DEG, Token.RAD, Token.GRA))
                Key.UP, Key.DOWN, Key.LEFT, Key.RIGHT -> move(key)
                else -> return false
            }
            Layer.ALPHA -> return false
        }
        return true
    }

    /** DEC, HEX, BIN and OCT in BASE-N mode. */
    private fun changeBase(b: Base) {
        base = b
        // Digits typed in one base may mean nothing in another, so an unfinished line starts over.
        (view as? CalcView)?.let { if (it.outcome == null) view = CalcView() }
    }

    // ---- Typing ----

    /** Types what a key stands for. */
    private fun type(e: Typing.Entry) {
        val ed = editorFor(Typing.continues(e)) ?: return
        when (e) {
            is Typing.SymbolEntry -> ed.insert(e.token)
            is Typing.TemplateEntry -> ed.insert(e.shape)
        }
        touched()
    }

    /** Types one symbol. [entry] is only for constants and conversions, see [Symbol.entry]. */
    internal fun typeToken(t: Token, entry: Int = 0) {
        val ed = editorFor(Typing.continues(t) || t.kind == Kind.COMMAND) ?: return
        ed.insert(t, entry)
        touched()
    }

    /**
     * The editor that typing should go into, or null where nothing can be typed. Makes one if needed.
     * Typing after an answer starts a new line. If [continues] is true that line starts with Ans.
     */
    private fun editorFor(continues: Boolean): Editor? = when (val v = view) {
        is CalcView -> {
            if (v.outcome == null) v.editor
            else freshLine(if (continues) Token.ANS else null)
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

    /** Starts a new line, with [first] already typed if there is one. */
    private fun freshLine(first: Token?): Editor {
        val v = CalcView()
        view = v
        first?.let { v.editor.insert(it) }
        return v.editor
    }

    /** The editor with the cursor, or null when nothing is being typed. */
    internal fun activeEditor(): Editor? = when (val v = view) {
        is CalcView -> v.editor
        is FunctionView -> v.editor
        is AskView -> v.editor
        is GridView -> v.editor
        is AnswerView -> null
    }

    /** Editing a recalled line turns it into a new one. */
    private fun touched() {
        (view as? CalcView)?.let { it.past = -1; it.suffix = ""; it.again = null }
    }

    /** INS. In textbook format it lets the next template swallow a value, in line format it types over. */
    private fun toggleInsert() {
        val e = activeEditor() ?: return
        if (setup.textbook) e.absorbNext = !e.absorbNext else e.overwrite = !e.overwrite
    }

    /** DEL. */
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

    /** Puts the cursor back into a finished calculation. */
    private fun edit(v: CalcView, atEnd: Boolean) {
        val n = CalcView(Editor(v.editor.root.copy()))
        if (!atEnd) n.editor.home()
        view = n
    }

    // ---- Moving ----

    /** The direction pad. */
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
                key == Key.LEFT -> if (v.column > 0) v.column--
                key == Key.RIGHT -> if (v.column < v.columns.lastIndex) v.column++
                key == Key.UP -> if (v.row > 0) v.row--
                else -> if (v.row < lastRow(v)) v.row++
            }
            is AnswerView -> when (key) {
                Key.UP -> if (v.at > 0) v.at--
                Key.DOWN -> if (v.at < v.answers.lastIndex) v.at++
                else -> Unit
            }
        }
    }

    /** Moves inside a prompt, a cell or f(X), where there is no history to go to. */
    private fun moveIn(e: Editor, key: Key) {
        when (key) {
            Key.LEFT -> e.left()
            Key.RIGHT -> e.right()
            Key.UP -> e.up()
            else -> e.down()
        }
    }

    /** Up and down through the history. [step] is -1 for older. */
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
    internal fun allClear() {
        waiting = Waiting.NOTHING
        val hadOverlay = overlay != null
        val wasError = overlay is ErrorOverlay
        overlay = null
        if (hadOverlay && !wasError) return
        val v = view
        view = when {
            v is GridView && v.editor != null -> { v.editor = null; v }
            v is GridView && v.kind == GridKind.TABLE -> openingView()
            // Leaving would lose the numbers, so AC stays here.
            v is GridView && v.kind == GridKind.EQUATION -> v
            v is AnswerView -> v.back
            v is AskView && v.editor != null && !wasError -> { v.editor = null; v }
            v is AskView && mode == Mode.TABLE -> openingView()
            v is FunctionView && wasError -> v
            v is FunctionView -> FunctionView(Editor())
            else -> CalcView()
        }
    }

    private companion object {
        /** In BASE-N mode these keys choose the base without SHIFT. */
        val BASE_KEYS = mapOf(Key.SQUARE to Base.DEC, Key.POWER to Base.HEX, Key.LOG to Base.BIN, Key.LN to Base.OCT)

        /** The HYP menu. */
        val HYPERBOLIC = listOf(Token.SINH, Token.COSH, Token.TANH, Token.ASINH, Token.ACOSH, Token.ATANH)

        /** Characters that can be pasted. */
            val PASTE = ('0'..'9').associateWith { Token.digit(it - '0') } + mapOf(
                '.' to Token.DOT, 'E' to Token.EXP, '+' to Token.ADD, '-' to Token.SUB,
            '*' to Token.MUL, '/' to Token.DIV, '(' to Token.LP, ')' to Token.RP,
            )
    }
}
