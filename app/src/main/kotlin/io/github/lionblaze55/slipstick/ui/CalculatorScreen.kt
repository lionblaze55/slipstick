package io.github.lionblaze55.slipstick.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.slipstick.Settings
import io.github.lionblaze55.slipstick.engine.Display
import io.github.lionblaze55.slipstick.engine.Key
import io.github.lionblaze55.slipstick.engine.Layer

/**
 * The whole app: display, keypad, settings and update popup, and where they go on the screen.
 *
 * It holds nothing but whether the settings or the copy menu are open. What is on the display comes in as
 * [display], and everything the user does goes out through [onKey], [actions], [onCopy] and [onPaste].
 */
@Composable
fun CalculatorScreen(
    display: Display, busy: Boolean, palette: Palette, faces: Faces, settings: Settings,
    onKey: (Key) -> Unit, actions: ScreenActions, onCopy: (Boolean) -> Unit, onPaste: () -> Unit,
) {
    var showSettings by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val layer = if (display.status.shift) Layer.SHIFT else if (display.status.alpha) Layer.ALPHA else Layer.PLAIN
    val touch = ScreenActions(actions.choose, actions.selectCell, actions.placeCursor, longPress = { showMenu = true })

    MaterialTheme(colorScheme = materialColors(palette)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(palette.body, palette.bodyEdge)))) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val roomW = maxWidth
                val roomH = maxHeight
                // The header with the display, used by both arrangements below.
                val screen: @Composable (Modifier) -> Unit = { m ->
                    Column(m) {
                        Header(palette) { showSettings = true }
                        Box(Modifier.fillMaxSize()) {
                            ScreenView(display, busy, palette, faces, touch, Modifier.fillMaxSize())
                            DropdownMenu(showMenu, { showMenu = false }) {
                                DropdownMenuItem({ Text("Copy answer") }, { showMenu = false; onCopy(false) })
                                DropdownMenuItem({ Text("Copy as decimal") }, { showMenu = false; onCopy(true) })
                                DropdownMenuItem({ Text("Paste number") }, { showMenu = false; onPaste() })
                            }
                        }
                    }
                }
                if (roomW > roomH * 1.1f) {
                    // Wide windows: display on the left, keys on the right.
                    val keys = minOf(roomW * 0.5f, roomH * 0.86f)
                    Row(
                        Modifier.fillMaxSize().padding(16.dp),
                        Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                        Alignment.CenterVertically,
                    ) {
                        screen(Modifier.weight(1f, fill = false).width(560.dp).height(minOf(roomH, 420.dp)))
                        KeypadView(palette, faces, layer, onKey, Modifier.width(keys).fillMaxHeight())
                    }
                } else {
                    // Phones: display above, keys below. The keypad takes 69% of the height, unless that would
                    // stretch the keys too far from the shape they have on the calculator.
                    val width = minOf(roomW - 24.dp, roomH * 0.62f)
                    val keys: Dp = (roomH * 0.69f).coerceIn(minOf(width * 1.15f, roomH * 0.69f), width * 1.56f)
                    Column(Modifier.width(width).fillMaxHeight().align(Alignment.TopCenter)) {
                        screen(Modifier.fillMaxWidth().weight(1f))
                        KeypadView(palette, faces, layer, onKey, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp).height(keys))
                    }
                }
            }
        }
        if (showSettings) SettingsSheet(settings) { showSettings = false }
        UpdatePopup(settings)
    }
}

/** Colours for the settings, the copy menu and the update popup, which are ordinary Android parts. */
private fun materialColors(p: Palette): ColorScheme {
    if (p.dark) return darkColorScheme(
        primary = p.shift, onPrimary = p.bodyEdge,
        surface = p.function, onSurface = p.onFunction,
        surfaceContainerLow = p.round, surfaceContainer = p.function, surfaceContainerHighest = p.function,
        secondaryContainer = p.clear, onSecondaryContainer = p.onClear,
        outline = p.plain,
    )
    val paper = Color(0xFFF3F2EF)
    return lightColorScheme(
        primary = p.clear,
        surface = paper, surfaceContainerLow = paper, surfaceContainer = paper, surfaceContainerHighest = p.body,
        secondaryContainer = p.clear, onSecondaryContainer = p.onClear,
        outline = Color(0xFF77756F),
    )
}

/** The name and the settings button above the display. */
@Composable
private fun Header(palette: Palette, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Slipstick", Modifier.weight(1f).padding(start = 4.dp), palette.plain.copy(alpha = 0.75f), 14.sp,
            fontFamily = Plex, fontWeight = FontWeight.Medium,
        )
        Canvas(
            Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onSettings)
                .semantics { contentDescription = "Settings" },
        ) {
            // Two sliders.
            val u = size.width / 36
            val c = palette.plain.copy(alpha = 0.85f)
            for ((y, knob) in listOf(14f to 22f, 22f to 14f)) {
                drawLine(c, Offset(10 * u, y * u), Offset(26 * u, y * u), 1.8f * u, StrokeCap.Round)
                drawCircle(c, 3f * u, Offset(knob * u, y * u))
            }
        }
    }
}
