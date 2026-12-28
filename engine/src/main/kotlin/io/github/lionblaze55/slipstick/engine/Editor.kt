package io.github.lionblaze55.slipstick.engine

/**
 * The input line: an expression and a cursor.
 *
 * The cursor is a [row] plus an [index] into it. Since every template slot is its own row, moving through a
 * fraction or an integral is just a matter of hopping between rows.
 */
class Editor(val root: Row = Row()) {
    var row: Row = root
        private set
    var index: Int = root.items.size
        private set

    /** Line format: newly typed symbols replace the one under the cursor. */
    var overwrite = false

    /** Set by INS in textbook format: the next template swallows the value to the right of the cursor. */
    var absorbNext = false

    val isEmpty get() = root.isEmpty
    val isFull get() = root.size() >= MAX_ITEMS

    fun moveTo(r: Row, i: Int) {
        row = r
        index = i.coerceIn(0, r.items.size)
    }

    fun home() = moveTo(root, 0)
    fun end() = moveTo(root, root.items.size)

    fun insert(t: Tok, n: Int = 0) {
        if (isFull) return
        absorbNext = false
        if (overwrite && index < row.items.size) row.items.removeAt(index)
        row.insert(index++, Sym(t, n))
    }

    fun insertAll(source: Row) {
        for (i in source.copy().items) { row.insert(index++, i) }
    }

    /** Adds a template and puts the cursor in its first empty slot. */
    fun insert(shape: Shape) {
        if (isFull) return
        val t = Tpl(shape)
        if (absorbNext) {
            absorbNext = false
            val end = operandEnd(row, index)
            val main = t.slots[if (shape == Shape.ROOT || shape == Shape.LOGB) 1 else 0]
            move(index, end, main)
        } else if (shape == Shape.FRAC) {
            // Typing 1 then the fraction key puts the 1 on top.
            val start = operandStart(row, index)
            if (start < index) { val n = index; index = start; move(start, n, t.slots[0]) }
        }
        row.insert(index, t)
        val first = t.slots.firstOrNull { it.isEmpty } ?: return moveTo(row, index + 1)
        moveTo(first, 0)
    }

    private fun move(from: Int, to: Int, target: Row) {
        repeat(to - from) { target.add(row.items.removeAt(from)) }
    }

    fun left(): Boolean {
        if (index > 0) {
            val prev = row.items[index - 1]
            if (prev is Tpl) moveTo(order(prev).last(), Int.MAX_VALUE) else index--
            return true
        }
        val t = row.parent ?: return false
        val slots = order(t)
        val at = slots.indexOf(row)
        if (at > 0) moveTo(slots[at - 1], Int.MAX_VALUE) else row.outer!!.let { moveTo(it, it.items.indexOf(t)) }
        return true
    }

    fun right(): Boolean {
        if (index < row.items.size) {
            val next = row.items[index]
            if (next is Tpl) moveTo(order(next).first(), 0) else index++
            return true
        }
        val t = row.parent ?: return false
        val slots = order(t)
        val at = slots.indexOf(row)
        if (at < slots.lastIndex) moveTo(slots[at + 1], 0) else row.outer!!.let { moveTo(it, it.items.indexOf(t) + 1) }
        return true
    }

    fun up() = vertical(up = true)
    fun down() = vertical(up = false)

    /** Looks outwards from the cursor for a template with a slot above or below the current one. */
    private fun vertical(up: Boolean): Boolean {
        var r = row
        while (true) {
            val t = r.parent ?: return false
            neighbour(t.shape, r.slot, up)?.let { moveTo(t.slots[it], if (up) Int.MAX_VALUE else 0); return true }
            r = r.outer ?: return false
        }
    }

    fun delete() {
        absorbNext = false
        if (overwrite && index < row.items.size) { row.items.removeAt(index); return }
        if (index > 0) {
            val prev = row.items[index - 1]
            when {
                prev !is Tpl || prev.slots.all { it.isEmpty } -> row.items.removeAt(--index)
                // Step into a filled template instead of wiping it out in one press.
                else -> moveTo(order(prev).last(), Int.MAX_VALUE)
            }
            return
        }
        val t = row.parent ?: run { if (index < row.items.size) row.items.removeAt(index); return }
        val slots = order(t)
        val at = slots.indexOf(row)
        val outer = row.outer!!
        val pos = outer.items.indexOf(t)
        if (at > 0) {
            moveTo(slots[at - 1], Int.MAX_VALUE)
            // Deleting back out of an empty last slot of a fraction gives the numerator back.
            if (slots.drop(at).all { it.isEmpty } && t.shape == Shape.FRAC) unwrap(t, outer, pos, atEnd = true)
        } else {
            unwrap(t, outer, pos, atEnd = false)
        }
    }

    /** Removes a template but keeps whatever was typed in its slots. */
    private fun unwrap(t: Tpl, outer: Row, pos: Int, atEnd: Boolean) {
        outer.items.removeAt(pos)
        var at = pos
        for (s in order(t)) for (i in s.items) outer.insert(at++, i)
        moveTo(outer, if (atEnd) at else pos)
    }

    fun clear() {
        root.items.clear()
        overwrite = false
        absorbNext = false
        moveTo(root, 0)
    }

    companion object {
        const val MAX_ITEMS = 200

        /** Slots in the order the left and right keys visit them. */
        fun order(t: Tpl): List<Row> = t.slots

        private fun neighbour(s: Shape, slot: Int, up: Boolean): Int? = when (s) {
            Shape.FRAC -> if (up && slot == 1) 0 else if (!up && slot == 0) 1 else null
            Shape.MIXED -> when {
                up && slot == 2 -> 1
                !up && slot == 1 -> 2
                else -> null
            }
            Shape.INT, Shape.SUM -> when {
                up && slot == 0 || up && slot == 1 -> 2
                !up && slot == 0 || !up && slot == 2 -> 1
                else -> null
            }
            Shape.DER -> if (!up && slot == 0) 1 else if (up && slot == 1) 0 else null
            Shape.LOGB -> if (!up && slot == 1) 0 else if (up && slot == 0) 1 else null
            Shape.ROOT -> if (up && slot == 1) 0 else if (!up && slot == 0) 1 else null
            else -> null
        }

        /** Start of the value ending just before [at]: a number, variable, bracketed group or template. */
        fun operandStart(row: Row, at: Int): Int {
            var i = at
            // Step back over anything attached to the value, such as ² or a raised power.
            while (i > 0) {
                val p = row.items[i - 1]
                if (p is Tpl && p.shape == Shape.POW || p is Sym && p.t in POSTFIXES) i-- else break
            }
            if (i == 0) return at
            val p = row.items[i - 1]
            return when {
                p is Tpl -> i - 1
                p is Sym && p.t.kind == Kind.DIGIT -> {
                    while (i > 0 && isNumberPart(row, i - 1)) i--
                    i
                }
                p is Sym && p.t.kind == Kind.OPERAND -> i - 1
                p is Sym && p.t == Tok.RP -> {
                    var depth = 0
                    while (i > 0) {
                        val s = (row.items[--i] as? Sym)?.t ?: continue
                        if (s == Tok.RP) depth++
                        if (s == Tok.LP || s.kind == Kind.FUNC) if (--depth == 0) return i
                    }
                    at
                }
                else -> at
            }
        }

        private fun isNumberPart(row: Row, i: Int): Boolean {
            val t = (row.items[i] as? Sym)?.t ?: return false
            if (t.kind == Kind.DIGIT) return true
            return t == Tok.NEG && i > 0 && (row.items[i - 1] as? Sym)?.t == Tok.EXP
        }

        /** End of the value starting at [at]; the mirror of [operandStart]. */
        fun operandEnd(row: Row, at: Int): Int {
            var i = at
            if (i >= row.items.size) return at
            val p = row.items[i]
            when {
                p is Tpl -> i++
                p is Sym && p.t.kind == Kind.DIGIT -> while (i < row.items.size && isNumberPart(row, i)) i++
                p is Sym && p.t.kind == Kind.OPERAND -> i++
                p is Sym && (p.t == Tok.LP || p.t.kind == Kind.FUNC) -> {
                    var depth = 0
                    while (i < row.items.size) {
                        val s = (row.items[i++] as? Sym)?.t ?: continue
                        if (s == Tok.LP || s.kind == Kind.FUNC) depth++
                        if (s == Tok.RP && --depth == 0) break
                    }
                }
            }
            return i
        }

        private val POSTFIXES = setOf(Tok.SQ, Tok.CUBE, Tok.INV, Tok.FACT, Tok.PCT)
    }
}
