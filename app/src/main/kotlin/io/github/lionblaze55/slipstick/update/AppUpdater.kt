/*
 * The built-in updater. Slipstick checks GitHub for a newer
 * release, downloads its APK and hands it to Android's installer. Releases are signed with the
 * same key, so they install over the top and keep memories, history and settings.
 *
 * When it checks:
 *   - each time the app comes to the front, if "Check when the app opens" is on
 *     (Settings.checkUpdates), at most once every AUTO_CHECK_GAP_MS;
 *   - whenever "Check for updates now" is tapped in settings.
 *
 * This is the only thing in the app that uses the internet.
 */
package io.github.lionblaze55.slipstick.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import io.github.lionblaze55.slipstick.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/** Checks GitHub for new releases, downloads them and opens the installer. */
object AppUpdater {
    /** The GitHub repository releases come from. */
    const val REPO = "lionblaze55/slipstick"

    /** Shortest time between automatic checks. */
    private const val AUTO_CHECK_GAP_MS = 6 * 3_600_000L

    /** A release on GitHub. [apkUrl] is its APK download, [pageUrl] its release page. */
    class Release(val version: String, val notes: String, val apkUrl: String, val pageUrl: String, val size: Long)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("updater", Context.MODE_PRIVATE)

    /** True if the last check is old enough for another automatic one. */
    fun checkIsDue(ctx: Context): Boolean = System.currentTimeMillis() - prefs(ctx).getLong("lastCheck", 0) > AUTO_CHECK_GAP_MS

    /** Starts the wait until the next automatic check. */
    fun markChecked(ctx: Context) = prefs(ctx).edit().putLong("lastCheck", System.currentTimeMillis()).apply()

    /**
     * True if version [remote] is newer than [local]. Compares number by number, so 1.10.0 is
     * newer than 1.9.2. A leading "v" is ignored.
     */
    fun isNewer(remote: String, local: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").split('.', '-').map { it.toIntOrNull() ?: 0 }
        val a = parts(remote)
        val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** The release on GitHub if it is newer than this app, or null. Throws if GitHub can't be reached. */
    suspend fun newer(): Release? = withContext(Dispatchers.IO) {
        val conn = open("https://api.github.com/repos/$REPO/releases/latest")
        val body = try {
            // GitHub answers 404 while there are no releases yet.
            if (conn.responseCode == 404) return@withContext null
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
        val json = JSONObject(body)
        val version = json.optString("tag_name").removePrefix("v")
        val assets = json.optJSONArray("assets")
        val apk = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") }
        if (apk == null || !isNewer(version, BuildConfig.VERSION_NAME)) return@withContext null
        Release(
            version, notes = cleanNotes(json.optString("body")),
            apkUrl = apk.getString("browser_download_url"), pageUrl = json.optString("html_url"), size = apk.optLong("size"),
        )
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "Slipstick/${BuildConfig.VERSION_NAME}")
    }

    /**
     * Release notes as plain text. Wrapped lines are joined back up, markdown headings, bold and
     * links are removed, and the install footer is dropped (it's for people reading the release page).
     */
    fun cleanNotes(md: String): String {
        val lines = mutableListOf<String>()
        for (raw in md.lines()) {
            if (raw.trimStart().startsWith("**Install")) break
            val wrapped = raw.startsWith("  ") && raw.isNotBlank() && lines.isNotEmpty() && lines.last().isNotBlank()
            val t = raw.trim().trimStart('#').trim()
                .replace("**", "").replace("`", "").replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
                .let { if (it.startsWith("- ") || it.startsWith("* ")) "• " + it.drop(2) else it }
            if (wrapped) lines[lines.lastIndex] = lines.last() + " " + t else lines += t
        }
        return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    /** Downloads [r] into the app's cache, calling [progress] with 0..1 as it goes. Old downloads are removed first. */
    suspend fun download(ctx: Context, r: Release, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val out = File(dir, "Slipstick-${r.version}.apk")
        val conn = open(r.apkUrl)
        try {
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: r.size
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0) progress(done.toFloat() / total)
                    }
                }
            }
            out
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Hands a downloaded APK to Android's installer, which asks the user to confirm. The first
     * time, Android also asks to allow Slipstick to install apps.
     * Returns false if the phone has no installer that can be opened.
     */
    fun install(ctx: Context, apk: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
}
