package io.github.lionblaze55.slipstick.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import io.github.lionblaze55.slipstick.engine.Item
import io.github.lionblaze55.slipstick.engine.Row
import io.github.lionblaze55.slipstick.engine.Shape
import io.github.lionblaze55.slipstick.engine.Symbol
import io.github.lionblaze55.slipstick.engine.Token
import io.github.lionblaze55.slipstick.engine.Template
import io.github.lionblaze55.slipstick.engine.PlainText

/*
 * Draws maths: fractions, roots, integrals and everything else on the display and the keys.
 *
 * It works like building with boxes. Typesetter makes small MathBoxes, such as a piece of text, and puts them
 * together into larger ones, such as a fraction. A box knows its size and can draw itself, so whoever uses it
 * doesn't care what's inside. Typesetter.row() turns a whole expression from the engine into one box.
 *
 * All the 0.72f and similar numbers are parts of the text size, found by trying what looks right. Change one,
 * run the app and look at a fraction in a root in a fraction.
 */

/**
 * A piece of laid-out maths. Sizes are in pixels; [up] and [down] are measured from the baseline.
 * Boxes nest: a fraction is a box holding two row boxes and a line.
 */
class MathBox(
    val w: Float, val up: Float, val down: Float,
    private val kids: List<Placed> = emptyList(),
    /** Cursor stops, one before each item and one at the end, for boxes made from a [Row]. */
    private val source: Row? = null, private val stops: FloatArray = FloatArray(0),
    private val paint: (Canvas.(Float, Float) -> Unit)? = null,
) {
    class Placed(val box: MathBox, val dx: Float, val dy: Float)

    val h get() = up + down

    /** Draws with the baseline starting at ([x], [y]). */
    fun draw(c: Canvas, x: Float, y: Float) {
        paint?.invoke(c, x, y)
        for (k in kids) k.box.draw(c, x + k.dx, y + k.dy)
    }

    /** A place the cursor can be. */
    class Stop(val row: Row, val index: Int, val x: Float, val top: Float, val bottom: Float)

    fun stops(x: Float, y: Float, out: MutableList<Stop> = mutableListOf()): List<Stop> {
        source?.let { r -> stops.forEachIndexed { i, sx -> out += Stop(r, i, x + sx, y - up, y + down) } }
        for (k in kids) k.box.stops(x + k.dx, y + k.dy, out)
        return out
    }
}

/** The three typefaces used on the keys and the display. */
class Faces(val regular: Typeface, val medium: Typeface, val bold: Typeface, val italic: Typeface)

/**
 * Builds [MathBox]es in one colour.
 *
 * symbol() draws one token, template() one template, and row() a list of them. A new token is drawn as its
 * plain text unless symbol() says otherwise. A new template needs a line in template().
 */
class Typesetter(private val faces: Faces, private val color: Int, private val accent: Int = color) {
    private fun ink(face: Typeface, size: Float, tint: Int = color) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = face
        textSize = size
        color = tint
    }

    private fun line(width: Float, tint: Int = color) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = tint
    }

    private fun solid(tint: Int = color) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint }

    /** Rows line up on shared heights, so every piece of text reports the same size whatever letters it has. */
    private fun rise(size: Float) = size * 0.78f
    private fun drop(size: Float) = size * 0.22f
    private fun stroke(size: Float) = maxOf(1.2f, size * 0.062f)

    // ---- Simple pieces ----

    private fun glyphs(s: String, size: Float, face: Typeface): MathBox {
        val p = ink(face, size)
        return MathBox(p.measureText(s), rise(size), drop(size)) { x, y -> drawText(s, x, y, p) }
    }

    /** Text, with the symbols the typeface lacks drawn by hand. */
    fun text(s: String, size: Float, face: Typeface = faces.medium): MathBox {
        val parts = mutableListOf<MathBox>()
        val run = StringBuilder()
        fun flush() { if (run.isNotEmpty()) { parts += glyphs(run.toString(), size, face); run.clear() } }
        for (ch in s) {
            val special = symbol(ch, size)
            if (special == null) run.append(ch) else { flush(); parts += special }
        }
        flush()
        return parts.singleOrNull() ?: beside(parts)
    }

    fun italic(s: String, size: Float) = text(s, size * 1.06f, faces.italic)
    fun bold(s: String, size: Float) = text(s, size, faces.bold)

    private fun symbol(ch: Char, size: Float): MathBox? = when (ch) {
        '∠' -> shape(size, 0.72f) { p -> p.moveTo(0.6f, -0.62f); p.lineTo(0.06f, 0f); p.lineTo(0.66f, 0f) }
        '⇔' -> shape(size, 0.98f) { p ->
            p.moveTo(0.2f, -0.41f); p.lineTo(0.78f, -0.41f)
            p.moveTo(0.2f, -0.25f); p.lineTo(0.78f, -0.25f)
            p.moveTo(0.26f, -0.54f); p.lineTo(0.05f, -0.33f); p.lineTo(0.26f, -0.12f)
            p.moveTo(0.72f, -0.54f); p.lineTo(0.93f, -0.33f); p.lineTo(0.72f, -0.12f)
        }
        '⌟' -> shape(size, 0.42f) { p -> p.moveTo(0.3f, -0.42f); p.lineTo(0.3f, 0f); p.lineTo(0.06f, 0f) }
        '▸' -> triangle(size, 0.46f) { p -> p.moveTo(0.08f, -0.58f); p.lineTo(0.4f, -0.33f); p.lineTo(0.08f, -0.08f) }
        '◂' -> triangle(size, 0.46f) { p -> p.moveTo(0.38f, -0.58f); p.lineTo(0.06f, -0.33f); p.lineTo(0.38f, -0.08f) }
        '▲' -> triangle(size, 0.62f) { p -> p.moveTo(0.05f, -0.1f); p.lineTo(0.31f, -0.58f); p.lineTo(0.57f, -0.1f) }
        '▼' -> triangle(size, 0.62f) { p -> p.moveTo(0.05f, -0.58f); p.lineTo(0.31f, -0.1f); p.lineTo(0.57f, -0.58f) }
        '●' -> dot(size, true)
        '○' -> dot(size, false)
        'ₙ' -> shifted(glyphs("n", size * 0.66f, faces.medium), size * 0.18f)
        else -> null
    }

    private fun scaled(size: Float, x: Float, y: Float, f: (Path) -> Unit) = Path().also {
        f(it)
        it.transform(android.graphics.Matrix().apply { setScale(size, size); postTranslate(x, y) })
    }

    private fun shape(size: Float, w: Float, f: (Path) -> Unit): MathBox {
        val p = line(size * 0.075f)
        return MathBox(w * size, rise(size), drop(size)) { x, y -> drawPath(scaled(size, x, y, f), p) }
    }

    private fun triangle(size: Float, w: Float, f: (Path) -> Unit): MathBox {
        val p = solid()
        return MathBox(w * size, rise(size), drop(size)) { x, y -> drawPath(scaled(size, x, y) { f(it); it.close() }, p) }
    }

    private fun dot(size: Float, filled: Boolean): MathBox {
        val p = if (filled) solid() else line(size * 0.07f)
        return MathBox(size * 0.6f, rise(size), drop(size)) { x, y -> drawCircle(x + size * 0.3f, y - size * 0.33f, size * 0.2f, p) }
    }

    fun gap(w: Float) = MathBox(w, 0f, 0f)

    /** The small square that stands for "something goes here". */
    fun square(size: Float, filled: Boolean, w: Float = 0.42f, h: Float = 0.5f): MathBox {
        val s = size * 0.055f + 0.6f
        val p = if (filled) solid() else line(s)
        return MathBox(size * (w + 0.14f), size * (h + 0.08f), size * 0.04f) { x, y ->
            val l = x + size * 0.07f
            if (filled) drawRect(l, y - size * h, l + size * w, y, p)
            else drawRect(l + s / 2, y - size * h + s / 2, l + size * w - s / 2, y - s / 2, p)
        }
    }

    // ---- Combining pieces ----

    /** Boxes in a line, all on the same baseline. */
    fun beside(vararg b: MathBox) = beside(b.toList())

    fun beside(parts: List<MathBox>): MathBox {
        var x = 0f
        val placed = parts.map { b -> MathBox.Placed(b, x, 0f).also { x += b.w } }
        return MathBox(x, parts.maxOfOrNull { it.up } ?: 0f, parts.maxOfOrNull { it.down } ?: 0f, placed)
    }

    /** Moves a box down by [dy] (or up, if negative). */
    fun shifted(b: MathBox, dy: Float) = MathBox(b.w, maxOf(0f, b.up - dy), maxOf(0f, b.down + dy), listOf(MathBox.Placed(b, 0f, dy)))

    /** One box over another with a line between. The line is at the height of a minus sign. */
    fun fraction(top: MathBox, bottom: MathBox, size: Float): MathBox {
        val pad = size * 0.12f
        val space = size * 0.1f
        val w = maxOf(top.w, bottom.w) + pad * 2
        val axis = size * 0.32f
        val p = line(stroke(size)).apply { strokeCap = Paint.Cap.BUTT }
        return MathBox(
            w + pad, axis + space + top.h, bottom.h + space - axis,
            listOf(
                MathBox.Placed(top, pad / 2 + (w - top.w) / 2, -axis - space - top.down),
                MathBox.Placed(bottom, pad / 2 + (w - bottom.w) / 2, -axis + space + bottom.up),
            ),
        ) { x, y -> drawLine(x + pad / 2, y - axis, x + pad / 2 + w, y - axis, p) }
    }

    /** √ over [body], with an optional small [index] in front, as in a cube root. */
    fun root(body: MathBox, size: Float, index: MathBox? = null): MathBox {
        val lead = size * 0.5f
        val over = size * 0.12f
        val s = stroke(size)
        val top = body.up + over
        val low = maxOf(body.down, size * 0.04f)
        val left = maxOf(0f, (index?.w ?: 0f) - lead * 0.45f)
        val p = line(s).apply { strokeCap = Paint.Cap.BUTT; strokeJoin = Paint.Join.MITER }
        val kids = mutableListOf(MathBox.Placed(body, left + lead, 0f))
        var up = top + s
        if (index != null) {
            val dy = -(top * 0.45f + index.down)
            kids += MathBox.Placed(index, 0f, dy)
            up = maxOf(up, index.up - dy)
        }
        return MathBox(left + lead + body.w + size * 0.1f, up, low + s / 2, kids) { x, y ->
            val h = top + low
            drawPath(Path().apply {
                moveTo(x + left + lead * 0.06f, y + low - h * 0.36f)
                lineTo(x + left + lead * 0.24f, y + low - h * 0.44f)
                lineTo(x + left + lead * 0.5f, y + low)
                lineTo(x + left + lead * 0.88f, y - top)
                lineTo(x + left + lead + body.w + size * 0.06f, y - top)
            }, p)
        }
    }

    /** |x| */
    fun bars(body: MathBox, size: Float): MathBox {
        val side = size * 0.2f
        val p = line(stroke(size))
        val extra = size * 0.04f
        return MathBox(body.w + side * 2, body.up + extra, body.down + extra, listOf(MathBox.Placed(body, side, 0f))) { x, y ->
            for (bx in floatArrayOf(x + side / 2, x + side * 1.5f + body.w)) drawLine(bx, y - body.up, bx, y + body.down, p)
        }
    }

    /** Brackets that grow with what is in them. */
    private fun brackets(body: MathBox, size: Float): MathBox {
        val side = size * 0.26f
        val p = line(stroke(size))
        val extra = size * 0.06f
        return MathBox(body.w + side * 2, body.up + extra, body.down + extra, listOf(MathBox.Placed(body, side, 0f))) { x, y ->
            val t = y - body.up
            val b = y + body.down
            val r = x + side * 2 + body.w
            drawPath(Path().apply {
                moveTo(x + side * 0.85f, t); quadTo(x + side * 0.1f, (t + b) / 2, x + side * 0.85f, b)
                moveTo(r - side * 0.85f, t); quadTo(r - side * 0.1f, (t + b) / 2, r - side * 0.85f, b)
            }, p)
        }
    }

    /** ∫ with its limits. The sign stretches to match what follows. */
    fun integral(lower: MathBox, upper: MathBox, body: MathBox, size: Float): MathBox {
        val half = maxOf(size * 0.72f, (body.h) / 2 + size * 0.12f)
        val mid = (body.down - body.up) / 2
        val sign = size * 0.5f
        val limits = maxOf(lower.w, upper.w)
        val p = line(stroke(size) * 1.15f)
        val upY = mid - half + upper.down * 0.2f
        val lowY = mid + half + lower.up * 0.45f
        return MathBox(
            w = sign + limits + size * 0.12f + body.w,
            up = maxOf(body.up, half - mid, upper.up - upY),
            down = maxOf(body.down, half + mid, lower.down + lowY),
            kids = listOf(
                MathBox.Placed(upper, sign * 0.95f, upY), MathBox.Placed(lower, sign * 0.72f, lowY),
                MathBox.Placed(body, sign + limits + size * 0.12f, 0f),
            ),
        ) { x, y ->
            val t = y + mid - half
            val b = y + mid + half
            val c = x + sign / 2
            val k = sign * 0.36f
            drawPath(Path().apply {
                moveTo(c + k, t + k * 0.5f)
                cubicTo(c + k * 0.8f, t - k * 0.35f, c, t - k * 0.2f, c, t + k * 1.3f)
                lineTo(c, b - k * 1.3f)
                cubicTo(c, b + k * 0.2f, c - k * 0.8f, b + k * 0.35f, c - k, b - k * 0.5f)
            }, p)
        }
    }

    /** Σ with limits above and below. */
    fun sigma(lower: MathBox, upper: MathBox, body: MathBox, size: Float): MathBox {
        val sw = size * 0.72f
        val sh = size * 0.86f
        val w = maxOf(sw, lower.w, upper.w)
        val axis = size * 0.32f
        val p = line(stroke(size) * 1.1f).apply { strokeJoin = Paint.Join.MITER }
        val gap = size * 0.1f
        val top = axis + sh / 2
        val low = sh / 2 - axis
        return MathBox(
            w + size * 0.1f + body.w, maxOf(body.up, top + gap + upper.h), maxOf(body.down, low + gap + lower.h),
            listOf(
                MathBox.Placed(upper, (w - upper.w) / 2, -top - gap - upper.down),
                MathBox.Placed(lower, (w - lower.w) / 2, low + gap + lower.up),
                MathBox.Placed(body, w + size * 0.1f, 0f),
            ),
        ) { x, y ->
            val l = x + (w - sw) / 2 + sw * 0.08f
            val r = l + sw * 0.84f
            drawPath(Path().apply {
                moveTo(r, y - top + sh * 0.14f); lineTo(r, y - top); lineTo(l, y - top)
                lineTo(l + sw * 0.42f, y - axis); lineTo(l, y + low); lineTo(r, y + low); lineTo(r, y + low - sh * 0.14f)
            }, p)
        }
    }

    // ---- Whole expressions ----

    /** Lays out a row, recording where the cursor can go. [level] counts how deeply nested it is. */
    fun row(r: Row, size: Float, level: Int = 0): MathBox {
        if (r.isEmpty && r.parent != null) {
            // An empty slot shows as a small box so it is clear something belongs there.
            val s = square(size, false, 0.46f, 0.62f)
            return MathBox(s.w, rise(size), drop(size), listOf(MathBox.Placed(s, 0f, 0f)), r, floatArrayOf(s.w / 2))
        }
        val kids = mutableListOf<MathBox.Placed>()
        val stops = FloatArray(r.items.size + 1)
        var x = 0f
        var up = rise(size)
        var down = drop(size)
        var raised = false
        r.items.forEachIndexed { i, item ->
            stops[i] = x
            raised = raised && isExponent(item, r.items.getOrNull(i - 1))
            val b = when {
                raised -> shifted(item(item, size * 0.72f, level), -size * 0.36f)
                item is Template && item.shape == Shape.POW -> {
                    val e = row(item.slots[0], small(size, level), level + 1)
                    val base = kids.lastOrNull()?.box?.up ?: rise(size)
                    shifted(e, -(maxOf(base, rise(size)) - size * 0.42f + e.down))
                }
                else -> item(item, size, level)
            }
            if (item is Symbol && item.token == Token.EXP) raised = true
            kids += MathBox.Placed(b, x, 0f)
            x += b.w
            up = maxOf(up, b.up)
            down = maxOf(down, b.down)
        }
        stops[r.items.size] = x
        return MathBox(x, up, down, kids, r, stops)
    }

    private fun small(size: Float, level: Int) = if (level == 0) size * 0.72f else size * 0.86f

    /** After ×10, digits and a leading sign are drawn raised. */
    private fun isExponent(i: Item, before: Item?): Boolean = when (i) {
        is PlainText -> before is Symbol && before.token == Token.EXP
        is Symbol -> i.token <= Token.D9 || (i.token == Token.NEG || i.token == Token.SUB) && before is Symbol && before.token == Token.EXP
        is Template -> false
    }

    private fun item(i: Item, size: Float, level: Int): MathBox = when (i) {
        is PlainText -> text(i.text, size)
        is Symbol -> symbol(i, size)
        is Template -> template(i, size, level)
    }

    private fun raise(b: MathBox, size: Float) = shifted(b, -size * 0.34f)
    private fun lower(b: MathBox, size: Float) = shifted(b, size * 0.16f)

    private fun symbol(s: Symbol, size: Float): MathBox {
        val sm = size * 0.68f
        fun name(base: String, power: String) = beside(text(base, size), raise(text(power, sm), size), text("(", size))
        return when (s.token) {
            Token.ADD, Token.SUB, Token.MUL, Token.DIV, Token.DOTP -> beside(gap(size * 0.05f), text(s.text, size), gap(size * 0.05f))
            Token.AND, Token.OR, Token.XOR, Token.XNOR -> beside(gap(size * 0.18f), text(s.text, size * 0.86f), gap(size * 0.18f))
            Token.EQ -> beside(gap(size * 0.08f), text("=", size), gap(size * 0.08f))
            Token.NEG -> text("−", size * 0.86f)
            Token.NPR, Token.NCR -> beside(gap(size * 0.04f), bold(s.text, size * 0.8f), gap(size * 0.04f))
            Token.BD, Token.BH, Token.BB, Token.BO -> text(s.text, size * 0.8f, faces.bold)
            Token.SQ -> raise(text("2", sm), size)
            Token.CUBE -> raise(text("3", sm), size)
            Token.INV -> raise(text("−1", sm), size)
            Token.RAD -> raise(text("r", sm), size)
            Token.GRA -> raise(text("g", sm), size)
            Token.ASIN -> name("sin", "−1")
            Token.ACOS -> name("cos", "−1")
            Token.ATAN -> name("tan", "−1")
            Token.ASINH -> name("sinh", "−1")
            Token.ACOSH -> name("cosh", "−1")
            Token.ATANH -> name("tanh", "−1")
            Token.ROOTF -> beside(raise(italic("x", sm), size), text("√(", size))
            Token.EXP -> beside(text("×", size * 0.84f), text("10", size * 0.92f))
            Token.E, Token.I -> italic(s.text, size)
            Token.CONST -> constant(s.text, size)
            Token.CONV -> text(s.text, size * 0.8f)
            Token.S_MX -> marked("x", size, "")
            Token.S_MY -> marked("y", size, "")
            Token.XHAT -> marked("x", size, "", hat = true)
            Token.XHAT1 -> marked("x", size, "1", hat = true)
            Token.XHAT2 -> marked("x", size, "2", hat = true)
            Token.YHAT -> marked("y", size, "", hat = true)
            Token.S_SX -> beside(text("xσ", size), lower(text("n", sm), size))
            Token.S_SY -> beside(text("yσ", size), lower(text("n", sm), size))
            Token.S_SX1 -> beside(text("xσ", size), lower(text("n−1", sm), size))
            Token.S_SY1 -> beside(text("yσ", size), lower(text("n−1", sm), size))
            // Names of STAT results get a little room, so that ΣxΣy can be told apart.
            in Token.S_N..Token.S_R -> beside(text(s.text, size), gap(size * 0.05f))
            else -> text(s.text, size)
        }
    }

    /** A constant's letter with the rest of its name as a subscript. */
    fun constant(symbol: String, size: Float): MathBox {
        if (symbol.length == 1 || symbol == "atm") return italic(symbol, size)
        return beside(italic(symbol.take(1), size), lower(text(symbol.drop(1), size * 0.62f), size), gap(size * 0.04f))
    }

    /** A letter with a bar or hat over it, which the typeface cannot do itself. */
    private fun marked(s: String, size: Float, sub: String, hat: Boolean = false): MathBox {
        val b = text(s, size)
        val p = line(stroke(size) * 0.95f)
        val top = MathBox(b.w, rise(size), drop(size), listOf(MathBox.Placed(b, 0f, 0f))) { x, y ->
            val h = y - size * 0.62f
            val l = x + b.w * 0.18f
            val r = x + b.w * 0.82f
            if (hat) drawLines(floatArrayOf(l, h, (l + r) / 2, h - size * 0.12f, (l + r) / 2, h - size * 0.12f, r, h), p)
            else drawLine(l, h - size * 0.02f, r, h - size * 0.02f, p)
        }
        return if (sub.isEmpty()) top else beside(top, lower(text(sub, size * 0.62f), size))
    }

    /** One template. slot(n, size) lays out what is in slot n, numbered as in [Shape]. */
    private fun template(t: Template, size: Float, level: Int): MathBox {
        val sm = small(size, level)
        // Fractions keep full size at the top level and shrink once nested.
        val fr = if (level == 0) size * 0.88f else size * 0.8f
        fun slot(i: Int, s: Float) = row(t.slots[i], s, level + 1)
        return when (t.shape) {
            Shape.FRAC -> fraction(slot(0, fr), slot(1, fr), size)
            Shape.MIXED -> beside(slot(0, size), fraction(slot(1, fr), slot(2, fr), size))
            Shape.SQRT -> root(row(t.slots[0], size, level), size)
            Shape.CBRT -> root(row(t.slots[0], size, level), size, text("3", size * 0.55f))
            Shape.ROOT -> root(row(t.slots[1], size, level), size, slot(0, size * 0.55f))
            Shape.POW -> slot(0, sm)
            Shape.LOGB -> slot(0, size * 0.62f).let { b ->
                beside(text("log", size), shifted(b, size * 0.18f), brackets(row(t.slots[1], size, level), size))
            }
            Shape.INT -> beside(
                integral(slot(1, size * 0.62f), slot(2, size * 0.62f), row(t.slots[0], size, level), size),
                gap(size * 0.14f), text("d", size), italic("x", size),
            )
            Shape.DER -> beside(
                fraction(text("d", size * 0.8f), beside(text("d", size * 0.8f), italic("x", size * 0.8f)), size),
                brackets(row(t.slots[0], size, level), size),
                shifted(
                    beside(text("|", size * 0.7f), italic("x", size * 0.62f), text("=", size * 0.62f), slot(1, size * 0.62f)),
                    size * 0.3f,
                ),
            )
            Shape.SUM -> sigma(
                beside(italic("x", size * 0.56f), text("=", size * 0.56f), slot(1, size * 0.56f)),
                slot(2, size * 0.56f),
                brackets(row(t.slots[0], size, level), size),
                size,
            )
            Shape.ABS -> bars(row(t.slots[0], size, level), size)
            Shape.TENPOW -> slot(0, sm).let { e -> beside(text("10", size), shifted(e, -(rise(size) - size * 0.42f + e.down))) }
            Shape.EPOW -> slot(0, sm).let { e -> beside(italic("e", size), shifted(e, -(rise(size) - size * 0.42f + e.down))) }
        }
    }
}
