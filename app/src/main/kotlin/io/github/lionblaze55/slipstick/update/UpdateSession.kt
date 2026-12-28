package io.github.lionblaze55.slipstick.update

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * What the update popup is doing. It lives outside the screen, so leaving the app doesn't lose
 * the popup or a download that's under way. The popup itself is ui/UpdateDialog.kt.
 */
object UpdateSession {
    /**
     * [release] is null when there's no popup. [file] is the finished download, and [opened] is
     * true once the installer has been opened for it.
     */
    data class State(
        val release: AppUpdater.Release? = null,
        val downloading: Boolean = false,
        val progress: Float = 0f,
        val file: File? = null,
        val opened: Boolean = false,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var download: Job? = null

    /**
     * The automatic check. A failed one (offline, GitHub busy) is silent and is tried again the
     * next time the app opens.
     */
    suspend fun checkIfDue(ctx: Context) {
        if (_state.value.release != null || !AppUpdater.checkIsDue(ctx)) return
        attempt { AppUpdater.newer() }.onSuccess { r -> if (r == null) AppUpdater.markChecked(ctx) else _state.value = State(release = r) }
    }

    /** The check behind the button in settings. Returns what to tell the user, or null when the popup says it. */
    suspend fun checkNow(ctx: Context): String? = attempt { AppUpdater.newer() }.fold(
        { r ->
            AppUpdater.markChecked(ctx)
            if (r == null) "You have the latest version" else { _state.value = State(release = r); null }
        },
        { "Couldn't reach GitHub. Check your connection and try again." },
    )

    /** Like runCatching, but lets a cancelled coroutine stay cancelled. */
    private inline fun <T> attempt(f: () -> T): Result<T> = runCatching(f).onFailure { if (it is CancellationException) throw it }

    fun startDownload(ctx: Context) {
        val r = _state.value.release ?: return
        if (_state.value.downloading) return
        _state.value = State(release = r, downloading = true)
        val app = ctx.applicationContext
        download = scope.launch {
            _state.value = attempt { AppUpdater.download(app, r) { p -> _state.update { it.copy(progress = p) } } }.fold(
                { State(release = r, file = it) },
                { State(release = r, error = "Couldn't download the update. Check your connection and try again.") },
            )
        }
    }

    /** Opens the installer for the finished download, or explains why it can't. */
    fun install(ctx: Context) {
        val s = _state.value
        val f = s.file ?: return
        _state.value = when {
            !f.exists() -> State(release = s.release, error = "The download is gone. Try again.")
            AppUpdater.install(ctx, f) -> s.copy(opened = true)
            else -> State(
                release = s.release,
                error = "Couldn't open Android's installer. You can get the update from ${s.release?.pageUrl}",
            )
        }
    }

    /** Closes the popup and waits a while before checking again. */
    fun dismiss(ctx: Context) {
        download?.cancel()
        _state.value = State()
        AppUpdater.markChecked(ctx)
    }
}
