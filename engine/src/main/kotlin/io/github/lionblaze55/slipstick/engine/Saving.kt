package io.github.lionblaze55.slipstick.engine

/*
 * Keeping everything when the app closes.
 *
 * saveState() turns the calculator into a few named strings and restoreState() reads them back. The app
 * stores them as they are, in CalculatorViewModel.
 *
 * Phones have saves from older versions, so what is here has to stay readable:
 *   - Don't rename entries of Token, Shape, Mode, Angle, NumberStyle, StatType or Formatter.Form.
 *     They are stored by name.
 *   - Only add to the end of the "setup" list, and read what you added with getOrNull(), because an older
 *     save doesn't have it.
 *   - New things can get a new name. One that is missing is skipped.
 * The test opensWhatAnOlderVersionSaved in CalculatorTest checks this with a save from version 1.0.0.
 */

/** See [Calculator.save]. */
internal fun Calculator.saveState(): Map<String, String> = buildMap {
    // The order here is the order restoreState() reads them in.
    put("setup", with(setup) {
        listOf(textbook, angle, style, digits, mixedFractions, polar, frequency, decimalComma, contrast).joinToString(",")
    })
    put("mode", mode.name)
    put("stat", statType.name)
    put("ans", ValueCodec.encode(ans))
    put("vars", vars.entries.joinToString("|") { "${it.key.name}=${ValueCodec.encode(it.value)}" })
    put("mats", matrices.entries.joinToString("|") { (k, m) ->
        "${k.name}=${m.rows}x${m.cols}=" + m.cells.joinToString(" ") { ValueCodec.encode(it) }
    })
    put("vcts", vectors.entries.joinToString("|") { (k, m) -> "${k.name}=" + m.items.joinToString(" ") { ValueCodec.encode(it) } })
    put("data", data.joinToString("|") { r -> r.joinToString(" ") { ValueCodec.encode(it) } })
    put("function", RowCodec.encode(function))
    // Only real and complex answers are kept; the rest are cheap to work out again.
    put("history", history.filter { it.outcome.value is Num || it.outcome.value is Complex }
        .joinToString("\n") { "${RowCodec.encode(it.row)}\t${ValueCodec.encode(it.outcome.value)}\t${it.outcome.form}" })
    (view as? CalcView)?.takeIf { it.outcome == null }?.let { put("line", RowCodec.encode(it.editor.root)) }
}

/** See [Calculator.restore]. */
internal fun Calculator.restoreState(m: Map<String, String>) {
    fun part(key: String, f: (String) -> Unit) { m[key]?.takeIf { it.isNotEmpty() }?.let { runCatching { f(it) } } }
    part("setup") {
        val p = it.split(',')
        setup = Setup(
            textbook = p[0].toBoolean(), angle = Angle.valueOf(p[1]), style = NumberStyle.valueOf(p[2]), digits = p[3].toInt(),
            mixedFractions = p[4].toBoolean(), polar = p[5].toBoolean(), frequency = p[6].toBoolean(),
            decimalComma = p[7].toBoolean(), contrast = p[8].toInt(),
        )
    }
    part("stat") { statType = StatType.valueOf(it) }
    part("ans") { ans = ValueCodec.decode(it) }
    part("vars") { s -> s.split('|').forEach { vars[Token.valueOf(it.substringBefore('='))] = ValueCodec.decode(it.substringAfter('=')) } }
    part("mats") { s ->
        s.split('|').forEach {
            val (k, size, cells) = it.split('=')
            val (r, c) = size.split('x').map(String::toInt)
            matrices[Token.valueOf(k)] = Matrix(r, c, cells.split(' ').map { x -> ValueCodec.decode(x) as Num })
        }
    }
    part("vcts") { s ->
        s.split('|').forEach {
            val (k, items) = it.split('=')
            vectors[Token.valueOf(k)] = Vector(items.split(' ').map { x -> ValueCodec.decode(x) as Num })
        }
    }
    part("data") { s -> s.split('|').forEach { r -> data += r.split(' ').map { ValueCodec.decode(it) as Num }.toMutableList() } }
    part("function") { function = RowCodec.decode(it) }
    part("history") { s ->
        s.lines().forEach { l ->
            val (row, value, form) = l.split('\t')
            val outcome = Outcome(ValueCodec.decode(value), Formatter.Form.valueOf(form), setup.mixedFractions, setup.polar)
            history += HistoryEntry(RowCodec.decode(row), outcome)
        }
    }
    part("mode") {
        mode = Mode.valueOf(it)
        view = openingView()
    }
    part("line") { if (view is CalcView) view = CalcView(Editor(RowCodec.decode(it))) }
}

/**
 * Turns rows into a compact string and back.
 *
 * Symbols are their names with a space after each, and a template is { NAME [ slot ] [ slot ] }. So 7 + the
 * fraction 1/2 is "D7 ADD { FRAC [ D1 ] [ D2 ] } ". Constants and conversions have #number behind the name.
 */
object RowCodec {
    fun encode(row: Row): String = buildString { write(row, this) }

    private fun write(row: Row, out: StringBuilder) {
        for (i in row.items) when (i) {
            is Symbol -> out.append(i.token.name).append(if (i.entry != 0) "#${i.entry}" else "").append(' ')
            is Template -> {
                out.append("{ ").append(i.shape.name).append(' ')
                for (s in i.slots) { out.append("[ "); write(s, out); out.append("] ") }
                out.append("} ")
            }
            is PlainText -> Unit
        }
    }

    fun decode(s: String): Row {
        val words = s.split(' ').filter { it.isNotEmpty() }
        var at = 0
        fun read(into: Row) {
            while (at < words.size && words[at] != "]") {
                val w = words[at++]
                if (w == "{") {
                    val t = Template(Shape.valueOf(words[at++]))
                    for (slot in t.slots) { at++; read(slot); at++ }
                    at++
                    into.add(t)
                } else {
                    into.add(Symbol(Token.valueOf(w.substringBefore('#')), w.substringAfter('#', "0").toInt()))
                }
            }
        }
        return Row().also { read(it) }
    }
}

/** Turns numbers into strings and back without losing their exact form. */
object ValueCodec {
    /** Real numbers are "decimal" or "decimal;pi;radicand:n/d,..."; complex numbers are "re&im". No spaces. */
    fun encode(v: Value): String = when (v) {
        is Num -> v.exact?.let { e ->
            "${v.decimal};${e.pi};" + e.terms.entries.joinToString(",") { (r, q) -> "$r:${q.numerator}/${q.denominator}" }
        } ?: "${v.decimal}"
        is Complex -> encode(v.re) + "&" + encode(v.im)
        is ValuePair -> encode(v.first)
        is Matrix, is Vector -> "0.0"
    }

    fun decode(s: String): Value {
        if ('&' in s) return Complex(decode(s.substringBefore('&')) as Num, decode(s.substringAfter('&')) as Num)
        val p = s.split(';')
        if (p.size < 3) return Num.raw(p[0].toDouble())
        var sum = Exact.ZERO
        for (t in p[2].split(',').filter { it.isNotEmpty() }) {
            val (r, q) = t.split(':')
            val (n, d) = q.split('/')
            val root = Exact.sqrt(Fraction.of(r.toLong()))!!
            sum = sum.add(Exact.of(Fraction.of(n.toBigInteger(), d.toBigInteger())).mul(root)!!)!!
        }
        repeat(maxOf(0, p[1].toInt())) { sum = sum.mul(Exact.PI)!! }
        repeat(maxOf(0, -p[1].toInt())) { sum = sum.mul(Exact.PI.inverse()!!)!! }
        return Num.of(sum)
    }
}
