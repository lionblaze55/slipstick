package io.github.lionblaze55.slipstick

import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lionblaze55.slipstick.engine.Key
import io.github.lionblaze55.slipstick.ui.CalculatorScreen
import io.github.lionblaze55.slipstick.ui.Faces
import io.github.lionblaze55.slipstick.ui.Palette
import io.github.lionblaze55.slipstick.ui.ScreenActions
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: CalculatorViewModel by viewModels()
    private val settings by lazy { Settings(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        chooseOrientation(resources.configuration)
        val faces = loadFaces(this)

        setContent {
            val dark = when (settings.theme) {
                Theme.SILVER -> false
                Theme.DARK -> true
                Theme.AUTO -> isSystemInDarkTheme()
            }
            val palette = if (dark) Palette.Dark else Palette.Silver
            val display by model.display.collectAsStateWithLifecycle()
            val busy by model.busy.collectAsStateWithLifecycle()
            val view = LocalView.current
            val audio = remember { getSystemService(AUDIO_SERVICE) as AudioManager }
            val scope = rememberCoroutineScope()

            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, palette.body.toArgb())
                enableEdgeToEdge(bars, bars)
            }
            LaunchedEffect(settings.keepAwake) {
                if (settings.keepAwake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            LaunchedEffect(display.off) {
                if (display.off) { model.wake(); finish() }
            }

            CalculatorScreen(
                display, busy, palette, faces, settings,
                onKey = { k ->
                    if (settings.vibrate) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    if (settings.sound) audio.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 0.4f)
                    model.press(k)
                },
                actions = ScreenActions(model::choose, model::selectCell, model::placeCursor),
                onCopy = { decimal -> scope.launch { model.answerText(decimal)?.let(::copy) ?: toast("No answer to copy") } },
                onPaste = { scope.launch { if (!model.paste(clipboardText())) toast("That isn't a number") } },
            )
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        chooseOrientation(newConfig)
    }

    /** The keypad needs height, so phones stay upright. Tablets and unfolded phones can turn. */
    private fun chooseOrientation(c: Configuration) {
        requestedOrientation =
            if (c.smallestScreenWidthDp < 600) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    override fun onStop() {
        super.onStop()
        model.saveNow()
    }

    private val clipboard get() = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager

    private fun copy(s: String) {
        clipboard.setPrimaryClip(ClipData.newPlainText("Answer", s))
        // Android 13 and later show their own confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) toast("Copied $s")
    }

    private fun clipboardText(): String = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    /** Lets an attached keyboard type the obvious things. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val key = when (keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> Key.EQUALS
            KeyEvent.KEYCODE_DEL -> Key.DEL
            KeyEvent.KEYCODE_ESCAPE -> Key.AC
            KeyEvent.KEYCODE_DPAD_UP -> Key.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> Key.DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> Key.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> Key.RIGHT
            else -> when (event.unicodeChar.toChar()) {
                in '0'..'9' -> Key.valueOf("N${event.unicodeChar.toChar()}")
                '.' -> Key.POINT
                '+' -> Key.PLUS
                '-' -> Key.MINUS
                '*' -> Key.TIMES
                '/' -> Key.DIVIDE
                '(' -> Key.OPEN
                ')' -> Key.CLOSE
                '^' -> Key.POWER
                '=' -> Key.EQUALS
                else -> return super.onKeyDown(keyCode, event)
            }
        }
        model.press(key)
        return true
    }
}

fun loadFaces(c: android.content.Context): Faces {
    fun face(id: Int): Typeface = ResourcesCompat.getFont(c, id) ?: Typeface.DEFAULT
    return Faces(face(R.font.plex_sans), face(R.font.plex_sans_medium), face(R.font.plex_sans_semibold), face(R.font.plex_serif_italic))
}
