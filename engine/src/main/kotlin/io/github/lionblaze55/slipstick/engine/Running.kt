package io.github.lionblaze55.slipstick.engine

/*
 * Running calculations: what = does, storing and recalling, CALC and SOLVE.
 *
 * The usual path is pressEquals -> parse -> runFirst -> finish. Everything that ends in an answer goes
 * through finish(), so that is the place that sets Ans and adds to the history.
 */

/** The = key. What it does depends on what is on screen. */
internal fun Calculator.pressEquals() {
    when (val v = view) {
        is CalcView -> when {
            v.rest.isNotEmpty() -> runFirst(v, v.rest)
            v.again != null -> v.again!!()
            v.editor.isEmpty -> Unit
            else -> runFirst(v, parse(v.editor.root))
        }
        is FunctionView -> startTable(v)
        is AskView -> v.enter(v.editor?.takeIf { !it.isEmpty }?.let { evaluate(it.root) } ?: v.current)
        is GridView -> enterCell(v)
        is AnswerView -> if (v.at < v.answers.lastIndex) v.at++ else view = v.back
    }
}

/** Everything an expression may need to look up while it runs: memories, angle unit, STAT data. */
internal fun Calculator.context() = Context(
    mode, setup, vars, ans, matrices, vectors,
    if (mode == Mode.STAT) Stats(statType, data.map { it[0] }, data.map { it[1] }, data.map { it[2] }) else null,
) { cancelRequested }

/** Turns a typed row into statements that can be run. Throws a Syntax ERROR if it makes no sense. */
internal fun Calculator.parse(row: Row) = Parser.parse(row, mode, base)

/** Evaluates a value typed into a prompt or grid cell. */
internal fun Calculator.evaluate(row: Row): Num {
    val s = parse(row).singleOrNull() ?: syntaxError()
    if (s.right != null || s.display != null) syntaxError()
    return s.left.num(context()).withDms(false)
}

/** Runs the first of [statements] and keeps the others for the next press of =. */
internal fun Calculator.runFirst(v: CalcView, statements: List<Statement>) {
    val s = statements.first()
    // An equation has no value. It is there for CALC and SOLVE.
    if (s.right != null || s.solveFor != null) syntaxError(v.editor.root, 0)
    finish(v, s.left.eval(context()), s.display, statements.drop(1))
}

/**
 * Shows [value] as the answer to the current line and remembers it.
 *
 * [display] is ▸r∠θ or ▸a+bi if one was typed. [rest] is what is left after a colon. [again] is what
 * the next press of = should do instead of running the line, used by CALC and SOLVE. [suffix] is
 * drawn after the line, like the →A of STO.
 */
internal fun Calculator.finish(
    v: CalcView, value: Value, display: Token?,
    rest: List<Statement> = emptyList(), again: (() -> Unit)? = null, suffix: String = "",
) {
    when (value) {
        is Matrix -> { matrices[Token.MATANS] = value; view = resultGrid(value); return }
        is Vector -> { vectors[Token.VCTANS] = value; view = resultGrid(value); return }
        is ValuePair -> { vars[Token.X] = value.first; vars[Token.Y] = value.second; ans = value.first }
        is Num, is Complex -> ans = value
    }
    val o = outcome(value, v.editor.root, display)
    remember(v.editor.root, o)
    v.outcome = o
    v.rest = rest
    v.past = -1
    v.again = again
    v.suffix = suffix
}

/** Wraps an answer with the way it should first be shown, going by the setup and by what was typed. */
internal fun Calculator.outcome(value: Value, row: Row, display: Token? = null): Outcome {
    val form = when {
        value is Num && value.dms -> Formatter.Form.SEXAGESIMAL
        // Line format only answers in fractions when a fraction was typed.
        !setup.textbook && !row.any { it == Token.FRACBAR } -> Formatter.Form.DECIMAL
        else -> Formatter.Form.STANDARD
    }
    val polar = if (display == null) setup.polar else display == Token.TO_POLAR
    return Outcome(value, form, setup.mixedFractions, polar)
}

/** Adds to the history. Running the same line twice in a row keeps only the newer one. */
private fun Calculator.remember(row: Row, o: Outcome) {
    val code = RowCodec.encode(row)
    if (history.isNotEmpty() && RowCodec.encode(history.last().row) == code) history.removeAt(history.lastIndex)
    history += HistoryEntry(row.copy(), o)
    if (history.size > HISTORY_LIMIT) history.removeAt(0)
}

// ---- Memory ----

/** STO: puts the value of the line, or Ans, into a letter. */
internal fun Calculator.store(t: Token) {
    val line = lineOrAns(view as? CalcView ?: return)
    val value = valueOf(line)
    if (value !is Num && value !is Complex) mathError()
    vars[t] = value
    view = line
    finish(line, value, null, suffix = "→${t.text}")
}

/** RCL: shows what is in a letter, as a line of its own. */
internal fun Calculator.recall(t: Token) {
    val v = view
    // In a prompt or grid, RCL types the variable instead of leaving the screen.
    if (v !is CalcView && (v as? GridView)?.kind != GridKind.RESULT) return typeToken(t)
    val line = CalcView()
    line.editor.insert(t)
    view = line
    finish(line, vars[t] ?: Num.ZERO, null)
}

/** M+ and M−: adds the value of the line, or Ans, to M. [sign] is 1 or -1. */
internal fun Calculator.addToMemory(sign: Int) {
    val line = lineOrAns(view as? CalcView ?: return)
    val value = valueOf(line)
    val m = vars[Token.M] ?: Num.ZERO
    vars[Token.M] = if (sign > 0) Ops.add(m, value) else Ops.sub(m, value)
    view = line
    finish(line, value, null, suffix = if (sign > 0) "M+" else "M−")
}

/** What a line comes to. It has to be one expression, not an equation or several statements. */
private fun Calculator.valueOf(line: CalcView): Value =
    parse(line.editor.root).singleOrNull()?.takeIf { it.right == null }?.left?.eval(context()) ?: syntaxError()

/** The current line, or a new one holding Ans when there is nothing unfinished to use. */
private fun Calculator.lineOrAns(v: CalcView): CalcView =
    if (v.outcome == null && !v.editor.isEmpty) v else CalcView().also { it.editor.insert(Token.ANS) }

// ---- CALC and SOLVE ----

/**
 * CALC: asks for each letter in the line, then runs it with those values.
 * Pressing = on the answer asks again, which is what the inner function go() is for.
 */
internal fun Calculator.calc() {
    val v = view as? CalcView ?: return
    if (mode != Mode.COMP && mode != Mode.CMPLX || v.editor.isEmpty) return
    val row = v.editor.root.copy()
    // Only to find mistakes before asking for anything.
    parse(row)
    fun go() {
        // For Y=2X+1 only the right-hand side needs values.
        val eq = row.items.indexOfFirst { it is Symbol && it.token == Token.EQ }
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

/**
 * SOLVE: asks for the other letters and a starting guess, then finds the letter that makes both sides equal.
 * A line without an = sign is solved as line = 0. The maths is in [Numeric.solve].
 */
internal fun Calculator.solve() {
    val v = view as? CalcView ?: return
    if (mode != Mode.COMP || v.editor.isEmpty) return
    val row = v.editor.root.copy()
    val s = parse(row).singleOrNull() ?: syntaxError()
    if (row.any { it in UNSOLVABLE }) syntaxError()
    val t = s.solveFor ?: Token.X
    // The ",B" on the end names the unknown; it does not count as using it.
    val letters = lettersIn(row)
    val body = if (s.solveFor == null) row else Row().also { r -> row.items.dropLast(2).forEach { r.items.add(it) } }
    if (t !in lettersIn(body)) throw CalcError(ErrorKind.VARIABLE)
    fun go() {
        askAll(row, letters - t + t, { if (it == t) "Solve for ${it.text}" else "${it.text}?" }) {
            val guess = (vars[t] as? Num ?: Num.ZERO).decimal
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

/** The letters used in an expression, in the order they appear. */
private fun Calculator.lettersIn(row: Row): List<Token> {
    val out = LinkedHashSet<Token>()
    row.any { if (it in Parser.VARIABLES) out += it; false }
    return out.toList()
}

/** Asks for one letter after the other, then calls [done]. The answers are stored in the letters. */
private fun Calculator.askAll(row: Row, letters: List<Token>, labels: (Token) -> String, done: () -> Unit) {
    val t = letters.firstOrNull() ?: return done()
    view = AskView(row.copy(), labels(t), vars[t] as? Num ?: Num.ZERO) { n ->
        vars[t] = n
        askAll(row, letters.drop(1), labels, done)
    }
}

/** Functions that SOLVE refuses, like the calculator does. */
private val UNSOLVABLE = setOf(Token.INTF, Token.DERF, Token.SUMF, Token.POL, Token.REC, Token.COLON)

/** How many calculations the up key can go back. */
private const val HISTORY_LIMIT = 100
