package io.github.lionblaze55.slipstick

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.lionblaze55.slipstick.engine.Calculator
import io.github.lionblaze55.slipstick.engine.Display
import io.github.lionblaze55.slipstick.engine.Key
import io.github.lionblaze55.slipstick.engine.Line
import io.github.lionblaze55.slipstick.engine.Row
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Connects the [Calculator] to the screen.
 *
 * All calculator work happens on one background thread, in order, so a slow integral never freezes the
 * app and keys pressed meanwhile are not lost. After each one there is a new [display] to draw, and a
 * moment later everything is saved.
 *
 * A view model outlives the activity when the phone is turned, so nothing is lost then either.
 */
class CalculatorViewModel(app: Application) : AndroidViewModel(app) {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val worker = Dispatchers.Default.limitedParallelism(1)
    /** Where [Calculator.save] is kept. The app's own settings are in another file, see Settings.kt. */
    private val store = app.getSharedPreferences("calculator", Context.MODE_PRIVATE)
    private val calc = Calculator().apply {
        @Suppress("UNCHECKED_CAST")
        restore(store.all.filterValues { it is String } as Map<String, String>)
    }
    private var saving: Job? = null

    private val _display = MutableStateFlow(calc.display())
    val display: StateFlow<Display> = _display

    /** True while a calculation is running long enough to notice. */
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    fun press(key: Key) {
        // AC has to reach a calculation that is still running, so it cannot wait its turn.
        if (key == Key.AC || key == Key.ON) calc.cancel()
        work { calc.press(key) }
    }

    // What a finger on the display can do. See "Touch extras" in Calculator.kt.
    fun choose(index: Int) = work { calc.choose(index) }
    fun selectCell(r: Int, c: Int) = work { calc.selectCell(r, c) }
    fun placeCursor(row: Row, index: Int) { val path = Line.pathTo(row); work { calc.placeCursor(path, index) } }
    suspend fun paste(text: String): Boolean = withContext(worker) { calc.paste(text).also { _display.value = calc.display() } }
    suspend fun answerText(decimal: Boolean): String? = withContext(worker) { calc.answerText(decimal) }

    /** Runs [action] after everything that is already waiting, then shows and saves the result. */
    private fun work(action: () -> Unit) {
        viewModelScope.launch(worker) {
            // Only say "busy" when it takes longer than 150 ms, or it would flicker with every key.
            val flag = viewModelScope.launch(Dispatchers.Default) { delay(150); _busy.value = true }
            action()
            flag.cancel()
            _busy.value = false
            _display.value = calc.display()
            saveSoon()
        }
    }

    /** Saves once the user stops typing for a moment. */
    private fun saveSoon() {
        saving?.cancel()
        saving = viewModelScope.launch(worker) { delay(400); save() }
    }

    private fun save() {
        val state = calc.save()
        store.edit().clear().apply { state.forEach { (k, v) -> putString(k, v) } }.apply()
    }

    /** Called when the app leaves the screen. */
    fun saveNow() { viewModelScope.launch(worker) { save() } }

    /** After SHIFT AC the app closes, so the next launch should start switched on. */
    fun wake() = press(Key.ON)
}
