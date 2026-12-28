package io.github.lionblaze55.slipstick.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withResumed
import io.github.lionblaze55.slipstick.BuildConfig
import io.github.lionblaze55.slipstick.Settings
import io.github.lionblaze55.slipstick.update.UpdateSession

/** Checks for updates when the app comes to the front, and shows the popup when there is one. */
@Composable
fun UpdatePopup(settings: Settings) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by UpdateSession.state.collectAsStateWithLifecycle()
    LaunchedEffect(lifecycle, settings.checkUpdates) {
        if (settings.checkUpdates) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { UpdateSession.checkIfDue(ctx) }
    }
    // Android won't open the installer from the background, so wait until the app is on screen.
    LaunchedEffect(lifecycle, state.file) {
        if (state.file != null && !state.opened) lifecycle.withResumed { UpdateSession.install(ctx) }
    }
    val r = state.release ?: return
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    Dialog({ if (!state.downloading) UpdateSession.dismiss(ctx) }, DialogProperties(dismissOnClickOutside = !state.downloading)) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(12.dp)) {
                Text("Update available", fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
                val versions = "Slipstick ${r.version} is ready. You have ${BuildConfig.VERSION_NAME}."
                Text(versions, color = dim, fontFamily = Plex, fontSize = 15.sp)
                if (r.notes.isNotBlank()) {
                    Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        Text(r.notes, fontFamily = Plex, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp)
                    }
                }
                when {
                    state.downloading -> {
                        LinearProgressIndicator({ state.progress }, Modifier.fillMaxWidth())
                        Text("Downloading… ${(state.progress * 100).toInt()}%", color = dim, fontFamily = Plex, fontSize = 13.sp)
                    }
                    state.file != null -> Text("Downloaded and ready to install.", color = dim, fontFamily = Plex, fontSize = 13.sp)
                    state.error != null -> Text(state.error!!, color = MaterialTheme.colorScheme.error, fontFamily = Plex, fontSize = 14.sp)
                }
                if (!state.downloading) {
                    val label = when {
                        state.file != null -> "Install"
                        state.error != null -> "Try again"
                        else -> "Update"
                    }
                    val act = { if (state.file != null) UpdateSession.install(ctx) else UpdateSession.startDownload(ctx) }
                    Button(act, Modifier.fillMaxWidth()) { Text(label, fontFamily = Plex, fontSize = 16.sp) }
                    Row(Modifier.fillMaxWidth()) {
                        TextButton({
                            settings.useCheckUpdates(false)
                            UpdateSession.dismiss(ctx)
                            Toast.makeText(ctx, "You can check for updates in settings", Toast.LENGTH_LONG).show()
                        }) { Text("Don't show again", fontFamily = Plex, color = dim) }
                        Spacer(Modifier.weight(1f))
                        TextButton({ UpdateSession.dismiss(ctx) }) { Text("Later", fontFamily = Plex) }
                    }
                }
            }
        }
    }
}
