package io.github.lionblaze55.slipstick.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import io.github.lionblaze55.slipstick.engine.Key
import io.github.lionblaze55.slipstick.engine.Layer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/**
 * The whole keypad, stretched to fill the space it is given.
 *
 * [Keypad] has everything in its own units, on a sheet 734 wide and 1112 high. Here sx and sy turn those
 * into pixels across and down. They differ a little, because phones have different shapes.
 */
@Composable
fun KeypadView(palette: Palette, faces: Faces, layer: Layer, onKey: (Key) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier) {
        Legends(palette, faces, layer)
        Layout(content = {
            for (s in Keypad.spots) KeyCap(s, palette, faces, layer, onKey)
            DirectionPad(palette, onKey)
        }, modifier = Modifier.fillMaxSize()) { items, c ->
            val sx = c.maxWidth / Keypad.WIDTH
            val sy = c.maxHeight / Keypad.HEIGHT
            val placed = items.mapIndexed { i, m ->
                if (i < Keypad.spots.size) {
                    val t = touchArea(Keypad.spots[i])
                    m.measure(Constraints.fixed((t.w * sx).toInt(), (t.h * sy).toInt())) to Offset(t.x * sx, t.y * sy)
                } else {
                    // The pad stays round however the keypad is stretched.
                    val d = 2 * Keypad.PAD_R * min(sx, sy * 1.02f)
                    m.measure(Constraints.fixed(d.toInt(), d.toInt())) to Offset(Keypad.PAD_X * sx - d / 2, Keypad.PAD_Y * sy - d / 2)
                }
            }
            layout(c.maxWidth, c.maxHeight) { placed.forEach { (p, at) -> p.place(at.x.toInt(), at.y.toInt()) } }
        }
    }
}

private class Area(val x: Float, val y: Float, val w: Float, val h: Float)

/** Touching a key's label or the gap beside it counts as touching the key. */
private fun touchArea(s: Spot): Area {
    val side = if (s.key >= Key.N7) 11.5f else 10.5f
    return Area(s.x - s.w / 2 - side, s.y - s.h / 2 - 34f, s.w + side * 2, s.h + 34f + 8f)
}

/**
 * Everything printed on the body, drawn in one go. A label on its own is centred above its key. Of two, one
 * goes to the left edge and one to the right. If they don't fit they are squeezed.
 */
@Composable
private fun Legends(palette: Palette, faces: Faces, layer: Layer) {
    Canvas(Modifier.fillMaxSize()) {
        val sx = size.width / Keypad.WIDTH
        val sy = size.height / Keypad.HEIGHT
        val text = min(24.5f * sx, 23f * sy)
        for (s in Keypad.spots) {
            val marks = Keypad.marks(s.key)
            if (marks.isEmpty()) continue
            val capTop = (s.y - s.h / 2) * sy
            val half = s.w / 2 * sx
            val number = s.key >= Key.N7
            val boxes = marks.map { m ->
                var color = palette.of(m.tint)
                // With SHIFT or ALPHA held, only the labels it would use stay bright.
                val mine = when (m.tint) {
                    Tint.SHIFT -> layer == Layer.SHIFT
                    Tint.ALPHA, Tint.COMPLEX -> layer == Layer.ALPHA
                    else -> false
                }
                if (layer != Layer.PLAIN && !mine) color = color.copy(alpha = 0.35f)
                Triple(m, color, m.art(Typesetter(faces, color.toArgb()), if (number) text * 1.04f else text))
            }
            val total = boxes.sumOf { it.third.w.toDouble() }.toFloat()
            val room = half * 2 + 14 * sx
            val squeeze = min(1f, room / (total + if (boxes.size > 1) 7 * sx else 0f))
            val base = capTop - 8.5f * sy - text * 0.12f
            val x0 = s.x * sx
            boxes.forEachIndexed { i, (m, color, b) ->
                val w = b.w * squeeze
                val x = when {
                    boxes.size == 1 -> x0 - w / 2
                    s.key == Key.MODE -> if (i == 0) x0 - (total * squeeze + 9 * sx) / 2 else x0 + (total * squeeze + 9 * sx) / 2 - w
                    i == 0 -> x0 - half * 1.0f + (if (total < half * 1.5f) 3 * sx else -5 * sx)
                    else -> x0 + half - w - (if (total < half * 1.5f) 5 * sx else -5 * sx)
                }
                // Tall labels such as d/dx are centred on the text line instead of standing on it.
                val tall = b.h > text * 1.35f
                val y = if (tall) base - text * 0.33f - (b.down - b.up) / 2 else base
                drawIntoCanvas { c ->
                    val n = c.nativeCanvas
                    n.save()
                    n.translate(x, y)
                    n.scale(squeeze, squeeze)
                    b.draw(n, 0f, 0f)
                    n.restore()
                }
                m.bracket?.let { cornerMarks(x, w, base - text * 0.34f, capTop - 2.5f * sy, palette.of(it).copy(alpha = color.alpha), sx) }
            }
        }
    }
}

/** ┌ ┐ either side of a label, tying it to a mode. */
private fun DrawScope.cornerMarks(x: Float, w: Float, top: Float, bottom: Float, color: Color, u: Float) {
    val gap = 4f * u
    val arm = 4.5f * u
    val stroke = Stroke(1.7f * u)
    for (side in intArrayOf(-1, 1)) {
        val inner = if (side < 0) x - gap else x + w + gap
        drawPath(Path().apply {
            moveTo(inner, top)
            lineTo(inner + side * arm, top)
            lineTo(inner + side * arm, bottom)
        }, color, style = stroke)
    }
}

/**
 * One key. It acts when the finger touches it, not when it lifts, so fast typing feels right.
 * DEL repeats while it is held.
 */
@Composable
private fun KeyCap(s: Spot, palette: Palette, faces: Faces, layer: Layer, onKey: (Key) -> Unit) {
    val press by rememberUpdatedState(onKey)
    var down by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val style = Keypad.style(s.key)
    val lit = s.key == Key.SHIFT && layer == Layer.SHIFT || s.key == Key.ALPHA && layer == Layer.ALPHA
    val cap = when {
        lit -> if (s.key == Key.SHIFT) Color(0xFFDDAE66) else Color(0xFFE0707E)
        style == KeyStyle.ROUND -> palette.round
        style == KeyStyle.FUNCTION -> palette.function
        style == KeyStyle.CLEAR -> palette.clear
        else -> palette.number
    }
    val ink = when (style) {
        KeyStyle.NUMBER -> palette.onNumber
        KeyStyle.CLEAR -> palette.onClear
        else -> palette.onFunction
    }
    val area = touchArea(s)
    Box(
        Modifier
            .semantics {
                role = Role.Button
                contentDescription = Keypad.spoken(s.key)
                onClick { press(s.key); true }
            }
            .pointerInput(s.key) {
                awaitEachGesture {
                    awaitFirstDown()
                    down = true
                    press(s.key)
                    val repeat = if (s.key == Key.DEL) scope.repeatPress { press(s.key) } else null
                    waitForUpOrCancellation()
                    repeat?.cancel()
                    down = false
                }
            }
            .drawWithCache {
                val sx = size.width / area.w
                val sy = size.height / area.h
                val w = s.w * sx
                val h = s.h * sy
                val at = Offset((s.x - s.w / 2 - area.x) * sx, (s.y - s.h / 2 - area.y) * sy)
                val face = Keypad.face(s.key)?.invoke(
                    Typesetter(faces, ink.toArgb()),
                    if (style == KeyStyle.FUNCTION) min(31f * sx, 36f * sy) else min(46f * sx, 50f * sy),
                )
                val radius = when (style) {
                    KeyStyle.ROUND -> CornerRadius(h / 2, h / 2)
                    KeyStyle.FUNCTION -> CornerRadius(11 * sx, 11 * sx)
                    else -> CornerRadius(17 * sx, 17 * sx)
                }
                val lift = 3.6f * sy
                onDrawBehind {
                    translate(at.x, at.y) {
                        capShape(cap, Size(w, h), radius, lift, down, palette.dark)
                        face?.let { b ->
                            val fit = min(1f, w * 0.9f / b.w)
                            drawIntoCanvas { c ->
                                val n = c.nativeCanvas
                                n.save()
                                n.translate((w - b.w * fit) / 2, h / 2 + (if (down) lift * 0.6f else 0f) + (b.up - b.down) * fit / 2)
                                n.scale(fit, fit)
                                b.draw(n, 0f, 0f)
                                n.restore()
                            }
                        }
                    }
                }
            },
    )
}

/** A key top: a darker base peeking out below a softly shaded face, which sinks when pressed. */
private fun DrawScope.capShape(color: Color, size: Size, radius: CornerRadius, lift: Float, down: Boolean, dark: Boolean) {
    drawRoundRect(Color.Black.copy(alpha = if (dark) 0.35f else 0.22f), Offset(0f, lift * 1.5f), size, radius)
    drawRoundRect(lerp(color, Color.Black, 0.45f), Offset(0f, lift * 0.75f), size, radius)
    val shown = if (down) lerp(color, Color.White, 0.16f) else color
    val dy = if (down) lift * 0.6f else 0f
    drawRoundRect(
        Brush.verticalGradient(listOf(lerp(shown, Color.White, 0.09f), shown), dy, dy + size.height),
        Offset(0f, dy), size, radius,
    )
}

/** Up, down, left and right on one round pad. */
@Composable
private fun DirectionPad(palette: Palette, onKey: (Key) -> Unit) {
    val press by rememberUpdatedState(onKey)
    var held by remember { mutableStateOf<Key?>(null) }
    val scope = rememberCoroutineScope()
    Canvas(
        Modifier
            .semantics {
                contentDescription = "Direction pad"
                customActions = listOf(Key.UP, Key.DOWN, Key.LEFT, Key.RIGHT).map { k ->
                    CustomAccessibilityAction(Keypad.spoken(k)) { press(k); true }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val p = awaitFirstDown().position - Offset(size.width / 2f, size.height / 2f)
                    val k = if (abs(p.x) > abs(p.y)) { if (p.x > 0) Key.RIGHT else Key.LEFT } else if (p.y > 0) Key.DOWN else Key.UP
                    held = k
                    press(k)
                    val repeat = scope.repeatPress { press(k) }
                    waitForUpOrCancellation()
                    repeat.cancel()
                    held = null
                }
            },
    ) {
        val r = size.minDimension / 2
        val lift = r * 0.035f
        val face = r * 0.95f
        drawCircle(Color.Black.copy(alpha = if (palette.dark) 0.35f else 0.16f), face, center + Offset(0f, lift * 1.6f))
        drawCircle(lerp(palette.round, Color.Black, 0.35f), face, center + Offset(0f, lift * 0.8f))
        drawCircle(Brush.verticalGradient(listOf(lerp(palette.round, Color.White, 0.1f), palette.round)), face, center)
        // Fine grooves split it into four.
        for (a in intArrayOf(45, 135, 225, 315)) {
            val d = Offset(kotlin.math.cos(Math.toRadians(a.toDouble())).toFloat(), kotlin.math.sin(Math.toRadians(a.toDouble())).toFloat())
            drawLine(lerp(palette.round, Color.Black, 0.3f), center + d * (r * 0.4f), center + d * (r * 0.88f), r * 0.018f)
        }
        drawCircle(lerp(palette.round, Color.Black, 0.22f), r * 0.36f, center)
        // The four arrows. The held one lights up.
        val arrows = listOf(
            Key.UP to Offset(0f, -1f), Key.DOWN to Offset(0f, 1f), Key.LEFT to Offset(-1f, 0f), Key.RIGHT to Offset(1f, 0f),
        )
        for ((k, d) in arrows) {
            val c = center + d * (r * 0.66f)
            val side = Offset(-d.y, d.x) * (r * 0.13f)
            val tip = d * (r * 0.095f)
            drawPath(Path().apply {
                moveTo((c + tip).x, (c + tip).y)
                lineTo((c - tip + side).x, (c - tip + side).y)
                lineTo((c - tip - side).x, (c - tip - side).y)
                close()
            }, if (held == k) Color(0xFFDDAE66) else palette.onFunction)
        }
    }
}

/** Repeats while a key is held, after a pause. */
private fun kotlinx.coroutines.CoroutineScope.repeatPress(action: () -> Unit): Job = launch {
    delay(420)
    while (true) { action(); delay(70) }
}
