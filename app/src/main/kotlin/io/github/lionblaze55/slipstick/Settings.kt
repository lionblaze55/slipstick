package io.github.lionblaze55.slipstick

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Stored by position, so add new ones at the end. [AUTO] is silver by day and dark when the phone is in dark mode. */
enum class Theme(val label: String) { SILVER("Silver"), DARK("Dark"), AUTO("Match phone") }

/**
 * App preferences that are not part of the calculator itself.
 *
 * Each is a value the screen can watch, read from the phone at the start, and a function that changes and
 * stores it. To add one, copy the lines of another with a new name in quotes, and add a switch in
 * ui/SettingsSheet.kt.
 */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var theme by mutableStateOf(Theme.entries.getOrElse(prefs.getInt("theme", 0)) { Theme.SILVER }); private set
    var vibrate by mutableStateOf(prefs.getBoolean("vibrate", true)); private set
    var sound by mutableStateOf(prefs.getBoolean("sound", false)); private set
    var keepAwake by mutableStateOf(prefs.getBoolean("awake", false)); private set

    /** Look for a new version on GitHub when the app opens. */
    var checkUpdates by mutableStateOf(prefs.getBoolean("updates", true)); private set

    fun chooseTheme(t: Theme) { theme = t; prefs.edit().putInt("theme", t.ordinal).apply() }
    fun useVibration(on: Boolean) { vibrate = on; prefs.edit().putBoolean("vibrate", on).apply() }
    fun useSound(on: Boolean) { sound = on; prefs.edit().putBoolean("sound", on).apply() }
    fun useCheckUpdates(on: Boolean) { checkUpdates = on; prefs.edit().putBoolean("updates", on).apply() }
    fun useKeepAwake(on: Boolean) { keepAwake = on; prefs.edit().putBoolean("awake", on).apply() }
}
