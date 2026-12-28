package io.github.lionblaze55.slipstick.engine

/*
 * The modes that work with a grid of numbers: STAT, EQN, MATRIX, VECTOR and TABLE.
 *
 * Each has a function that makes its GridView. enterCell() is the = key in any of them. The maths is
 * elsewhere: Stats.kt, Equations.kt and Ops.kt.
 *
 * GridKind      made by          = with something typed       = with nothing typed
 * STAT          statGrid()       stores it in Calculator.data  nothing
 * EQUATION      equationGrid()   stores it in the grid         solves
 * MATRIX        matrixGrid()     stores the whole matrix       next cell
 * VECTOR        vectorGrid()     stores the whole vector       next cell
 * TABLE         makeTable()      can't be typed in             next cell
 * RESULT        resultGrid()     starts a new line             next cell
 */

/** The last row the cursor can go to. STAT has an empty one at the end for the next value. */
internal fun Calculator.lastRow(g: GridView): Int =
    if (g.kind == GridKind.STAT) minOf(data.size, statLimit() - 1) else g.cells.lastIndex

/**
 * The = key in a grid: puts what was typed in the selected cell and moves on. With nothing typed it
 * solves in EQN mode and only moves on in the others.
 */
internal fun Calculator.enterCell(g: GridView) {
    val e = g.editor
    if (e == null || e.isEmpty) {
        when (g.kind) {
            GridKind.EQUATION -> solveEquation(g)
            GridKind.STAT -> Unit
            else -> stepCell(g)
        }
        return
    }
    val n = evaluate(e.root)
    when (g.kind) {
        GridKind.STAT -> {
            if (g.row == data.size) data += mutableListOf(Num.ZERO, Num.ZERO, Num.ONE)
            val slot = statSlot(g.column)
            // A frequency can be 0 but not less.
            if (slot == 2 && n.decimal < 0) mathError()
            data[g.row][slot] = n
            if (g.row < statLimit() - 1) g.row++
        }
        else -> {
            g.cells[g.row][g.column] = n
            when (g.kind) {
                GridKind.MATRIX -> matrices[g.target!!] = Matrix(g.cells.size, g.columns.size, g.cells.flatten())
                GridKind.VECTOR -> vectors[g.target!!] = Vector(g.cells[0].toList())
                else -> Unit
            }
            stepCell(g)
        }
    }
    g.editor = null
}

/** Moves on to the next cell, row by row. */
private fun Calculator.stepCell(g: GridView) {
    if (g.column < g.columns.lastIndex) g.column++ else if (g.row < g.cells.lastIndex) { g.row++; g.column = 0 }
}

// ---- STAT ----

/** The STAT editor. It shows [Calculator.data] directly, so there is nothing to copy back. */
internal fun Calculator.statGrid() = GridView(GridKind.STAT, "", statColumns(), { "${it + 1}" }, data)

/** How many rows fit: 80 with one column, 40 with two and 26 with three, as on the calculator. */
internal fun Calculator.statLimit(): Int = when (statColumns().size) {
    1 -> 80
    2 -> 40
    else -> 26
}

/** Which columns there are depends on the STAT type and on the FREQ setting. */
private fun Calculator.statColumns() = buildList {
    add("x")
    if (statType.paired) add("y")
    if (setup.frequency) add("FREQ")
}

/** Where STAT column [c] is kept in a row of [Calculator.data]: 0 is x, 1 is y, 2 is the frequency. */
internal fun Calculator.statSlot(c: Int) = when (statColumns()[c]) { "x" -> 0; "y" -> 1; else -> 2 }

/** DEL on a STAT row removes the whole row. Other grids have a fixed size, so nothing happens there. */
internal fun Calculator.deleteRow(g: GridView) {
    if (g.kind == GridKind.STAT && g.row < data.size) data.removeAt(g.row)
}

// ---- MATRIX and VECTOR ----

/** The editor for matrix [t]. Its size was chosen before, in matrixSize(). */
internal fun Calculator.matrixGrid(t: Token): GridView {
    val m = matrices[t] ?: dimensionError()
    return GridView(GridKind.MATRIX, t.text, List(m.cols) { "${it + 1}" }, { "${it + 1}" }, m.toCells(), t)
}

/** The editor for vector [t], a grid with one row. */
internal fun Calculator.vectorGrid(t: Token): GridView {
    val v = vectors[t] ?: dimensionError()
    return GridView(GridKind.VECTOR, t.text, List(v.items.size) { "${it + 1}" }, { "" }, mutableListOf(v.items.toMutableList()), t)
}

/** Shows a matrix answer. */
internal fun Calculator.resultGrid(m: Matrix) =
    GridView(GridKind.RESULT, "MatAns", List(m.cols) { "${it + 1}" }, { "${it + 1}" }, m.toCells(), Token.MATANS)

/** Shows a vector answer. */
internal fun Calculator.resultGrid(v: Vector) =
    GridView(GridKind.RESULT, "VctAns", List(v.items.size) { "${it + 1}" }, { "" }, mutableListOf(v.items.toMutableList()), Token.VCTANS)

private fun Matrix.toCells() = MutableList(rows) { r -> MutableList(cols) { c -> this[r, c] } }

// ---- EQN ----

/** The four equation types, numbered 1 to 4 in the menu. */
internal val EQUATIONS = listOf(
    "aₙX+bₙY=cₙ",
    "aₙX+bₙY+cₙZ=dₙ",
    "aX²+bX+c=0",
    "aX³+bX²+cX+d=0",
)

/** An empty grid for the coefficients of equation type [type], 1 to 4 as in [EQUATIONS]. */
internal fun Calculator.equationGrid(type: Int): GridView {
    equation = type
    val rows = if (type <= 2) type + 1 else 1
    val cols = when (type) { 1, 3 -> 3; else -> 4 }
    return GridView(
        GridKind.EQUATION, "", listOf("a", "b", "c", "d").take(cols), { if (type <= 2) "${it + 1}" else "" },
        MutableList(rows) { MutableList(cols) { Num.ZERO } },
    )
}

/** Solves with the numbers in the grid and shows the answers. AC goes back to the grid. */
private fun Calculator.solveEquation(g: GridView) {
    val m = g.cells
    val answers: List<Pair<String, Value>> = when (equation) {
        1, 2 -> Equations.linear(m).mapIndexed { i, x -> "XYZ"[i].toString() to x }
        3 -> number(Equations.quadratic(m[0][0], m[0][1], m[0][2]))
        else -> number(Equations.cubic(m[0][0], m[0][1], m[0][2], m[0][3]))
    }
    view = AnswerView(
        answers.map { (label, x) ->
            "$label=" to outcome(x, Row()).also { if (!setup.textbook) it.form = Formatter.Form.DECIMAL }
        },
        back = g,
    )
}

/** Labels roots X, or X₁, X₂ and X₃ when there are several. */
private fun number(roots: List<Value>) = roots.mapIndexed { i, x -> (if (roots.size == 1) "X" else "X" + "₁₂₃"[i]) to x }

// ---- TABLE ----

/** = after typing f(X): asks for the start, end and step, then makes the table. */
internal fun Calculator.startTable(v: FunctionView) {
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

/** Works out [f] from [a] to [b] and shows the table. */
private fun Calculator.makeTable(f: Node, a: Num, b: Num, step: Num) {
    if (step.decimal <= 0 || b.decimal < a.decimal) mathError()
    // The tiny extra keeps a last row that only misses the end through rounding.
    if ((b.decimal - a.decimal) / step.decimal > TABLE_LIMIT - 1 + 1e-9) throw CalcError(ErrorKind.MEMORY)
    val c = context()
    val cells = mutableListOf<MutableList<Num>>()
    c.withVariable(Token.X) {
        var x = a
        while (x.decimal <= b.decimal) {
            vars[Token.X] = x
            // One undefined point should not lose the rest of the table.
            val y = try { f.num(c) } catch (e: CalcError) { if (e.kind == ErrorKind.MATH) UNDEFINED else throw e }
            cells += mutableListOf(x, y)
            x = Ops.add(x, step)
        }
    }
    view = GridView(GridKind.TABLE, "", listOf("X", "F(X)"), { "${it + 1}" }, cells)
}

/** The calculator has room for 30 rows. */
private const val TABLE_LIMIT = 30

/** Stands in a table where the function has no value. Compared with ===, so it is never mistaken for a real 0. */
internal val UNDEFINED = Num.of(0L)
