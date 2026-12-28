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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.slipstick.BuildConfig
import io.github.lionblaze55.slipstick.R
import io.github.lionblaze55.slipstick.Settings
import io.github.lionblaze55.slipstick.Theme
import io.github.lionblaze55.slipstick.engine.Display
import io.github.lionblaze55.slipstick.engine.Key
import io.github.lionblaze55.slipstick.engine.Layer
import io.github.lionblaze55.slipstick.update.AppUpdater
import io.github.lionblaze55.slipstick.update.UpdateSession
import kotlinx.coroutines.launch

internal val Plex = FontFamily(Font(R.font.plex_sans), Font(R.font.plex_sans_medium, FontWeight.Medium), Font(R.font.plex_sans_semibold, FontWeight.SemiBold))

@Composable
fun CalculatorScreen(
    display: Display, busy: Boolean, palette: Palette, faces: Faces, settings: Settings,
    onKey: (Key) -> Unit, actions: ScreenActions, onCopy: (Boolean) -> Unit, onPaste: () -> Unit,
) {
    var showSettings by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val layer = if (display.status.shift) Layer.SHIFT else if (display.status.alpha) Layer.ALPHA else Layer.PLAIN
    val touch = ScreenActions(actions.choose, actions.selectCell, actions.placeCursor, longPress = { showMenu = true })

    val colors = if (palette.dark) {
        darkColorScheme(primary = palette.shift, onPrimary = palette.bodyEdge, surface = palette.function, onSurface = palette.onFunction, surfaceContainerLow = palette.round, surfaceContainer = palette.function,
            secondaryContainer = palette.clear, onSecondaryContainer = palette.onClear, surfaceContainerHighest = palette.function, outline = palette.plain)
    } else {
        lightColorScheme(primary = palette.clear, surface = Color(0xFFF3F2EF), surfaceContainerLow = Color(0xFFF3F2EF), surfaceContainer = Color(0xFFF3F2EF),
            secondaryContainer = palette.clear, onSecondaryContainer = palette.onClear, surfaceContainerHighest = palette.body, outline = Color(0xFF77756F))
    }
    MaterialTheme(colorScheme = colors) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(palette.body, palette.bodyEdge)))) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val roomW = maxWidth
                val roomH = maxHeight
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
                    Row(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                        screen(Modifier.weight(1f, fill = false).width(560.dp).height(minOf(roomH, 420.dp)))
                        KeypadView(palette, faces, layer, onKey, Modifier.width(keys).fillMaxHeight())
                    }
                } else {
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

@Composable
private fun Header(palette: Palette, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Slipstick", color = palette.plain.copy(alpha = 0.75f), fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 4.dp))
        Canvas(
            Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onSettings).semantics { contentDescription = "Settings" },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSheet(settings: Settings, onClose: () -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) { SettingsContent(settings) }
}

@Composable
fun SettingsContent(settings: Settings) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 24.dp)) {
        Heading("Theme")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in Theme.entries) FilterChip(settings.theme == t, { settings.chooseTheme(t) }, { Text(t.label, fontFamily = Plex) })
        }
        Heading("Keys")
        Toggle("Vibrate", settings.vibrate, settings::useVibration)
        Toggle("Click sound", settings.sound, settings::useSound)
        Toggle("Keep screen on", settings.keepAwake, settings::useKeepAwake)
        Heading("Updates")
        Toggle("Check when the app opens", settings.checkUpdates, settings::useCheckUpdates)
        UpdateRow()
        Heading("Tips")
        for (tip in TIPS) Text(tip, fontFamily = Plex, fontSize = 14.sp, letterSpacing = 0.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 8.dp))
        Heading("About")
        Link("Website and wiki", "https://lionblaze55.github.io/slipstick/")
        Link("Source code", "https://github.com/${AppUpdater.REPO}")
        Link("Support on Ko-fi", "https://ko-fi.com/lionblaze55")
        Text(
            "Slipstick ${BuildConfig.VERSION_NAME}, free software under the GPL-3.0. Not made by or connected with Casio.",
            fontFamily = Plex, fontSize = 12.sp, letterSpacing = 0.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), modifier = Modifier.padding(top = 12.dp),
        )
    }
}

private val TIPS = listOf(
    "Tap the expression to move the cursor. Hold the display to copy an answer or paste a number.",
    "Hold DEL or a direction to repeat it.",
    "Angle units, decimal places and line format are under SHIFT MODE, as on the calculator.",
    "6÷2(1+2) is 9 here: a hidden × ranks the same as ÷, as on the fx-115ES. Newer models answer 1.",
)

@Composable
private fun UpdateRow() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf("You have version ${BuildConfig.VERSION_NAME}") }
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button) {
            note = "Checking…"
            scope.launch { note = UpdateSession.checkNow(ctx) ?: "A new version is ready" }
        }.padding(vertical = 10.dp),
    ) {
        Text("Check for updates now", fontFamily = Plex, fontSize = 16.sp, letterSpacing = 0.sp)
        Text(note, fontFamily = Plex, fontSize = 13.sp, letterSpacing = 0.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
    }
}

@Composable
private fun Link(label: String, url: String) {
    val open = LocalUriHandler.current
    // A phone without a browser would otherwise crash here.
    Box(Modifier.fillMaxWidth().clickable(role = Role.Button) { runCatching { open.openUri(url) } }.padding(vertical = 10.dp)) {
        Text(label, fontFamily = Plex, fontSize = 16.sp, letterSpacing = 0.sp)
    }
}

@Composable
private fun Heading(s: String) = Text(s, fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 0.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))

@Composable
private fun Toggle(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Switch) { change(!on) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontFamily = Plex, fontSize = 16.sp, letterSpacing = 0.sp, modifier = Modifier.weight(1f))
        Switch(on, change)
    }
}
