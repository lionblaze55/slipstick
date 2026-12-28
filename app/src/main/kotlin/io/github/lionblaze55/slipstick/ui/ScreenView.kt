package io.github.lionblaze55.slipstick.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.slipstick.engine.Content
import io.github.lionblaze55.slipstick.engine.Display
import io.github.lionblaze55.slipstick.engine.Line
import io.github.lionblaze55.slipstick.engine.Mode
import io.github.lionblaze55.slipstick.engine.NumberStyle
import io.github.lionblaze55.slipstick.engine.Status
import kotlinx.coroutines.delay
import kotlin.math.min
import io.github.lionblaze55.slipstick.engine.Row as MathRow

/** What the display can ask for when it is touched. */
class ScreenActions(
    val choose: (Int) -> Unit = {},
    val selectCell: (Int, Int) -> Unit = { _, _ -> },
    val placeCursor: (MathRow, Int) -> Unit = { _, _ -> },
    val longPress: () -> Unit = {},
)

/**
 * The display. The engine says what is on it ([Display.content]) and each kind has its own view below:
 *
 *     Entry, Answer  EntryView   an expression with its answer
 *     Ask            AskView     a question such as A?
 *     Grid           GridView    STAT, EQN, MATRIX, VECTOR and TABLE
 *     Menu           MenuView    a numbered menu
 *     Picker         PickerView  the CONST and CONV lists
 *     Notice         NoticeView  errors and messages
 *
 * Everything is drawn with [Typesetter], also ordinary words, so that symbols look the same everywhere.
 */
@Composable
fun ScreenView(display: Display, busy: Boolean, palette: Palette, faces: Faces, actions: ScreenActions, modifier: Modifier = Modifier) {
    // The contrast setting works by thinning the ink, as it does on a real display.
    val ink = palette.ink.copy(alpha = 0.45f + display.status.contrast * 0.055f)
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(palette.screen).padding(horizontal = 12.dp, vertical = 8.dp)) {
        if (display.off) return@Column
        StatusLine(display.status, busy, ink, palette, faces)
        Box(Modifier.fillMaxSize().padding(top = 4.dp)) {
            when (val c = display.content) {
                is Content.Entry -> EntryView(c.line, c.answer, c.label, ink, faces, actions)
                is Content.Menu -> MenuView(c, ink, faces, actions)
                is Content.Ask -> AskView(c, ink, faces, actions)
                is Content.Grid -> GridView(c, ink, palette, faces, actions)
                is Content.Answer -> EntryView(Line(MathRow().text(c.label)), c.lines, "", ink, faces, actions)
                is Content.Notice -> NoticeView(c, ink, faces)
                is Content.Picker -> PickerView(c, ink, palette, faces, actions)
            }
        }
    }
}

/** One line of text drawn with the maths typesetter, so symbols match the rest of the display. */
@Composable
private fun Label(s: String, size: Dp, color: Color, faces: Faces, modifier: Modifier = Modifier, bold: Boolean = false) {
    val d = LocalDensity.current
    val box = remember(s, size, color, d) {
        Typesetter(faces, color.toArgb()).text(s, with(d) { size.toPx() }, if (bold) faces.bold else faces.medium)
    }
    Art(box, modifier.semantics { contentDescription = s })
}

/** Puts a [MathBox] on the screen, as large as it is. */
@Composable
private fun Art(box: MathBox, modifier: Modifier = Modifier) {
    val d = LocalDensity.current
    Canvas(modifier.size(with(d) { box.w.toDp() }, with(d) { box.h.toDp() })) {
        // Shrinks if the layout gave it less room than it wanted.
        val fit = min(1f, size.width / box.w)
        drawIntoCanvas {
            val n = it.nativeCanvas
            n.save(); n.scale(fit, fit); box.draw(n, 0f, box.up); n.restore()
        }
    }
}

/** The signs along the top: SHIFT, the mode, the angle unit and so on. */
@Composable
private fun StatusLine(s: Status, busy: Boolean, ink: Color, palette: Palette, faces: Faces) {
    Row(
        Modifier.fillMaxWidth().height(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        @Composable fun flag(on: Boolean, text: String, back: Color = ink.copy(alpha = 0.8f)) {
            if (!on) return
            Box(Modifier.background(back, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp)) {
                Label(text, 11.dp, palette.screen, faces, bold = true)
            }
        }
        flag(s.shift, "S", palette.shift)
        flag(s.alpha, "A", palette.alpha)
        val dim = ink.copy(alpha = ink.alpha * 0.8f)
        if (s.memory) Label("M", 11.dp, dim, faces, bold = true)
        if (s.sto) Label("STO", 11.dp, dim, faces, bold = true)
        if (s.rcl) Label("RCL", 11.dp, dim, faces, bold = true)
        when (s.mode) {
            Mode.STAT -> "STAT"
            Mode.CMPLX -> "CMPLX"
            Mode.MATRIX -> "MAT"
            Mode.VECTOR -> "VCT"
            else -> null
        }?.let { Label(it, 11.dp, dim, faces) }
        if (s.base != null) flag(true, s.base!!.label) else flag(true, s.angle.symbol)
        if (s.style != NumberStyle.NORM) Label(s.style.name, 11.dp, dim, faces)
        if (s.textbook) Label("Math", 11.dp, dim, faces)
        Spacer(Modifier.weight(1f))
        if (busy) Label("• • •", 11.dp, dim, faces)
        if (s.more) Label("Disp", 11.dp, dim, faces)
        if (s.up) Label("▲", 11.dp, dim, faces)
        if (s.down) Label("▼", 11.dp, dim, faces)
    }
}

/**
 * An expression at the top left and its answer at the bottom right.
 * [compact] is for the small strips in prompts and tables, which hold only one of the two.
 */
@Composable
private fun EntryView(
    line: Line, answer: List<MathRow>, label: String, ink: Color, faces: Faces, actions: ScreenActions, compact: Boolean = false,
) {
    val d = LocalDensity.current
    val set = remember(faces, ink) { Typesetter(faces, ink.toArgb()) }
    // How far the expression has been scrolled to keep the cursor in view.
    var scroll by remember { mutableFloatStateOf(0f) }
    val seen = remember { Placement() }
    val current by rememberUpdatedState(line)
    val blink = rememberBlink(line)
    val spoken = remember(line, answer) { (label + line.row.plain() + answer.joinToString { "\n= " + it.plain() }).trim() }

    Canvas(
        Modifier.fillMaxSize().clipToBounds()
            .semantics { contentDescription = spoken.ifEmpty { "Empty" }; liveRegion = LiveRegionMode.Polite }
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = { actions.longPress() }) { p ->
                    seen.nearest(p)?.let { actions.placeCursor(it.row, it.index) }
                }
            },
    ) {
        val unit = with(d) { 1.dp.toPx() }
        // Answers first, from the bottom up, shrinking to fit.
        val big = if (compact) min(32 * unit, size.height * 0.7f) else min(46 * unit, size.height * 0.27f)
        var bottom = size.height - 2 * unit
        val floor = if (compact) 0f else size.height * if (answer.size > 1) 0.3f else 0.38f
        val boxes = answer.map { set.row(it, if (answer.size > 1) big * 0.86f else big) }
        val room = (size.height - floor) / maxOf(1f, boxes.sumOf { it.h.toDouble() }.toFloat() + unit * 4)
        for (b in boxes.reversed()) {
            val fit = minOf(1f, size.width / b.w, room)
            put(b, size.width - b.w * fit, bottom - b.down * fit, fit)
            bottom -= b.h * fit + 3 * unit
        }

        // The expression gets what is left. It shrinks a little before it starts to scroll.
        val height = (if (compact) size.height else maxOf(bottom, floor)) - 2 * unit
        val normal = if (compact) min(30 * unit, size.height * 0.7f) else min(33 * unit, size.height * 0.2f)
        val lead = if (label.isEmpty()) null else set.text(label, normal)
        val left = lead?.w ?: 0f
        val b = set.row(line.row, normal)
        val width = size.width - left - 3 * unit
        val fit = minOf(1f, maxOf(0.7f, width / maxOf(1f, b.w)), maxOf(0.42f, height / b.h))
        val stops = b.stops(0f, b.up)
        val stop = line.at?.let { r -> stops.firstOrNull { it.row === r && it.index == line.index } }
        // Scroll just far enough to keep the cursor on the display.
        if (b.w * fit <= width) scroll = 0f
        else if (stop != null) {
            val x = stop.x * fit
            if (x - scroll > width - 8 * unit) scroll = x - width + 8 * unit
            if (x - scroll < 8 * unit) scroll = maxOf(0f, x - 8 * unit)
        } else scroll = 0f
        val over = b.h * fit - height
        val down = if (over > 0 && stop != null) ((stop.top + stop.bottom) / 2 * fit - height / 2).coerceIn(0f, over) else 0f
        lead?.let { put(it, 0f, maxOf(it.up, b.up * fit), 1f) }
        drawContext.canvas.save()
        drawContext.canvas.clipRect(left, 0f, size.width, if (answer.isEmpty()) size.height else height + 2 * unit)
        put(b, left - scroll + unit, b.up * fit - down, fit)
        if (stop != null && blink()) {
            val x = left - scroll + unit + stop.x * fit
            if (line.overwrite) drawRect(ink, Offset(x, (stop.bottom * fit) - down), Size(12 * unit, 2 * unit))
            else drawRect(ink, Offset(x - unit * 0.9f, stop.top * fit - down), Size(1.8f * unit, (stop.bottom - stop.top) * fit))
        }
        drawContext.canvas.restore()
        seen.set(current, stops, left - scroll + unit, -down, fit)
    }
}

/** Remembers where things were drawn, to work out what a tap landed on. */
private class Placement {
    private var stops: List<MathBox.Stop> = emptyList()
    private var x = 0f
    private var y = 0f
    private var scale = 1f

    fun set(line: Line, stops: List<MathBox.Stop>, x: Float, y: Float, scale: Float) {
        this.stops = if (line.row.isEmpty) emptyList() else stops
        this.x = x; this.y = y; this.scale = scale
    }

    fun nearest(p: Offset): MathBox.Stop? = stops.minByOrNull { s ->
        val dx = p.x - (x + s.x * scale)
        val top = y + s.top * scale
        val bottom = y + s.bottom * scale
        val dy = if (p.y < top) top - p.y else if (p.y > bottom) p.y - bottom else 0f
        // Among overlapping rows, prefer the innermost one.
        dx * dx + dy * dy * 4 + (bottom - top) * 0.05f
    }
}

/** Draws [b] with the start of its baseline at ([x], [y]). */
private fun DrawScope.put(b: MathBox, x: Float, y: Float, scale: Float) = drawIntoCanvas {
    val n = it.nativeCanvas
    n.save()
    n.translate(x, y)
    n.scale(scale, scale)
    b.draw(n, 0f, 0f)
    n.restore()
}

/** A slow blink that restarts, visible, whenever [key] changes. */
@Composable
private fun rememberBlink(key: Any): () -> Boolean {
    var on by remember { mutableStateOf(true) }
    LaunchedEffect(key) {
        on = true
        while (true) { delay(550); on = !on }
    }
    return { on }
}

/** Up to four entries get a line each, more go in two columns. */
@Composable
private fun MenuView(c: Content.Menu, ink: Color, faces: Faces, actions: ScreenActions) {
    Column(Modifier.fillMaxSize()) {
        val pages = if (c.pages > 1) "   ${c.page + 1}/${c.pages}" else ""
        Label(c.title + pages, 13.dp, ink.copy(alpha = ink.alpha * 0.7f), faces, bold = true)
        val wide = c.options.size <= 4
        val perRow = if (wide) 1 else 2
        for (r in 0 until maxOf(4, (c.options.size + perRow - 1) / perRow)) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                for (k in 0 until perRow) {
                    val i = r * perRow + k
                    val o = c.options.getOrNull(i)
                    val tap = if (o == null) Modifier else Modifier.clip(RoundedCornerShape(8.dp)).clickable { actions.choose(i) }
                    Row(Modifier.weight(1f).fillMaxHeight().then(tap), verticalAlignment = Alignment.CenterVertically) {
                        if (o != null) {
                            Label("${i + 1}:", 20.dp, ink.copy(alpha = ink.alpha * 0.6f), faces)
                            Spacer(Modifier.width(4.dp))
                            Label(o, 20.dp, ink, faces)
                        }
                    }
                }
            }
        }
    }
}

/** An error or another message, with what the keys do. */
@Composable
private fun NoticeView(c: Content.Notice, ink: Color, faces: Faces) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Label(c.title, 26.dp, ink, faces)
        Spacer(Modifier.height(10.dp))
        for (l in c.lines) {
            Label(l, 17.dp, ink.copy(alpha = ink.alpha * 0.8f), faces)
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** The expression on top, what is asked for in the middle, and the value below. */
@Composable
private fun AskView(c: Content.Ask, ink: Color, faces: Faces, actions: ScreenActions) {
    Column(Modifier.fillMaxSize()) {
        c.expression?.let {
            Box(Modifier.weight(1f)) {
                EntryView(Line(it), emptyList(), "", ink.copy(alpha = ink.alpha * 0.75f), faces, ScreenActions(), compact = true)
            }
        }
        Label(c.label, 24.dp, ink, faces)
        Box(Modifier.weight(1f)) {
            // The stored value sits on the right; typing a new one starts on the left.
            if (c.value.at == null) EntryView(Line(MathRow()), listOf(c.value.row), "", ink, faces, ScreenActions(), compact = true)
            else EntryView(c.value, emptyList(), "", ink, faces, actions, compact = true)
        }
    }
}

/** The CONST and CONV lists. */
@Composable
private fun PickerView(c: Content.Picker, ink: Color, palette: Palette, faces: Faces, actions: ScreenActions) {
    val list = rememberLazyListState(maxOf(0, c.selected - 1))
    LaunchedEffect(c.selected) { list.scrollToItem(maxOf(0, c.selected - 1)) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(c.title, 13.dp, ink.copy(alpha = ink.alpha * 0.7f), faces, bold = true)
            Label("Number 01~40?  ${c.typed.padEnd(2, '_')}", 13.dp, ink, faces)
        }
        LazyColumn(Modifier.fillMaxSize().padding(top = 2.dp), state = list) {
            items(c.entries.size) { i ->
                val on = i == c.selected
                val color = if (on) palette.screen else ink
                Row(
                    Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(6.dp)).background(if (on) ink else Color.Transparent)
                        .clickable { actions.choose(i) }.padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val (symbol, name) = c.entries[i]
                    Label("%02d".format(i + 1), 14.dp, color.copy(alpha = color.alpha * 0.65f), faces)
                    Spacer(Modifier.width(12.dp))
                    if (name.isEmpty()) Label(symbol, 18.dp, color, faces) else {
                        val d = LocalDensity.current
                        val box = remember(symbol, color, d) {
                            Typesetter(faces, color.toArgb()).constant(symbol, with(d) { 20.dp.toPx() })
                        }
                        Box(Modifier.width(48.dp)) { Art(box) }
                        Label(name, 15.dp, color, faces)
                    }
                }
            }
        }
    }
}

/** A table of numbers. The selected one is repeated large at the bottom, where typing also shows up. */
@Composable
private fun GridView(c: Content.Grid, ink: Color, palette: Palette, faces: Faces, actions: ScreenActions) {
    val list = rememberLazyListState()
    LaunchedEffect(c.row, c.rows.size) {
        val shown = list.layoutInfo.visibleItemsInfo
        // Only scroll when the selected row is out of sight.
        val end = list.layoutInfo.viewportEndOffset
        val inSight = shown.any { it.index == c.row && it.offset >= 0 && it.offset + it.size <= end }
        if (!inSight) list.scrollToItem(maxOf(0, c.row - 1))
    }
    val d = LocalDensity.current
    val dim = ink.copy(alpha = ink.alpha * 0.6f)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(18.dp)) {
            Box(Modifier.width(if (c.corner.isEmpty()) 28.dp else 54.dp)) { Label(c.corner, 12.dp, dim, faces) }
            for (h in c.columns) Box(Modifier.weight(1f), Alignment.CenterEnd) { Label(h, 13.dp, dim, faces, Modifier.padding(end = 6.dp)) }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list) {
            items(c.rows.size) { r ->
                Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(if (c.corner.isEmpty()) 28.dp else 54.dp)) { Label(c.rows[r], 12.dp, dim, faces) }
                    for (k in c.columns.indices) {
                        val on = r == c.row && k == c.column
                        Box(
                            Modifier.weight(1f).fillMaxHeight().padding(1.dp)
                                .background(if (on) ink else ink.copy(alpha = 0.07f), RoundedCornerShape(4.dp))
                                .clickable { actions.selectCell(r, k) }.padding(horizontal = 5.dp),
                            Alignment.CenterEnd,
                        ) {
                            val color = if (on) palette.screen else ink
                            c.cells[r][k]?.let { row ->
                                Art(remember(row, color, d) { Typesetter(faces, color.toArgb()).row(row, with(d) { 16.dp.toPx() }) })
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(42.dp).padding(top = 2.dp)) {
            // Without a cursor it's a stored value, shown on the right like an answer.
            if (c.footer.at == null) {
                val holdOnly = ScreenActions(longPress = actions.longPress)
                EntryView(Line(MathRow()), listOf(c.footer.row), "", ink, faces, holdOnly, compact = true)
            } else EntryView(c.footer, emptyList(), "", ink, faces, actions, compact = true)
        }
    }
}
