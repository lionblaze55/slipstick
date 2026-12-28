package io.github.lionblaze55.slipstick.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.slipstick.BuildConfig
import io.github.lionblaze55.slipstick.R
import io.github.lionblaze55.slipstick.Settings
import io.github.lionblaze55.slipstick.Theme
import io.github.lionblaze55.slipstick.update.AppUpdater
import io.github.lionblaze55.slipstick.update.UpdateSession
import kotlinx.coroutines.launch

/** The typeface for ordinary text. The display and the keys use [Faces] instead, which has the same fonts. */
internal val Plex = FontFamily(
    Font(R.font.plex_sans),
    Font(R.font.plex_sans_medium, FontWeight.Medium),
    Font(R.font.plex_sans_semibold, FontWeight.SemiBold),
)

/** Ordinary text in the app's typeface. [faint] below 1 mixes the colour with the background. */
@Composable
private fun Words(
    s: String, size: Int, modifier: Modifier = Modifier,
    weight: FontWeight? = null, color: Color = Color.Unspecified, faint: Float = 1f, lineHeight: TextUnit = TextUnit.Unspecified,
) {
    val shown = if (faint < 1f) MaterialTheme.colorScheme.onSurface.copy(alpha = faint) else color
    Text(s, modifier, shown, size.sp, fontFamily = Plex, fontWeight = weight, letterSpacing = 0.sp, lineHeight = lineHeight)
}

/** The app's own settings, which slide up from the bottom. The calculator's settings are in SHIFT MODE instead. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(settings: Settings, onClose: () -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) { SettingsContent(settings) }
}

/** What is in the sheet. A new setting is one more line here and one in Settings.kt. */
@Composable
private fun SettingsContent(settings: Settings) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 24.dp),
    ) {
        Heading("Theme")
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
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
        for (tip in TIPS) Words(tip, 14, Modifier.padding(bottom = 8.dp), faint = 0.8f, lineHeight = 20.sp)
        Heading("About")
        Link("Website and wiki", "https://lionblaze55.github.io/slipstick/")
        Link("Source code", "https://github.com/${AppUpdater.REPO}")
        Link("Support on Ko-fi", "https://ko-fi.com/lionblaze55")
        Words(
            "Slipstick ${BuildConfig.VERSION_NAME}, free software under the GPL-3.0. Not made by or connected with Casio.",
            12, Modifier.padding(top = 12.dp), faint = 0.55f,
        )
    }
}

private val TIPS = listOf(
    "Tap the expression to move the cursor. Hold the display to copy an answer or paste a number.",
    "Hold DEL or a direction to repeat it.",
    "Angle units, decimal places and line format are under SHIFT MODE, as on the calculator.",
    "6÷2(1+2) is 9 here: a hidden × ranks the same as ÷, as on the fx-115ES. Newer models answer 1.",
)

/** Checks for a new version when tapped, and says what came of it below. */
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
        Words("Check for updates now", 16)
        Words(note, 13, faint = 0.65f)
    }
}

@Composable
private fun Link(label: String, url: String) {
    val open = LocalUriHandler.current
    // A phone without a browser would otherwise crash here.
    Box(Modifier.fillMaxWidth().clickable(role = Role.Button) { runCatching { open.openUri(url) } }.padding(vertical = 10.dp)) {
        Words(label, 16)
    }
}

@Composable
private fun Heading(s: String) =
    Words(s, 15, Modifier.padding(top = 16.dp, bottom = 6.dp), FontWeight.SemiBold, MaterialTheme.colorScheme.primary)

/** A setting that is on or off. The whole line can be tapped. */
@Composable
private fun Toggle(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { change(!on) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Words(label, 16, Modifier.weight(1f))
        Switch(on, change)
    }
}
