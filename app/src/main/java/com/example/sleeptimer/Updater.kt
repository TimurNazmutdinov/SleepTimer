package com.example.sleeptimer

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val version: String, val url: String, val size: Long)

/** true, если версия a (например "v0.2.0") новее версии b ("0.1.0"). */
fun isNewer(a: String, b: String): Boolean {
    fun parts(s: String) = s.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
    val x = parts(a)
    val y = parts(b)
    for (i in 0 until maxOf(x.size, y.size)) {
        val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
        if (d != 0) return d > 0
    }
    return false
}

object Updater {
    private const val REPO = BuildConfig.REPO
    private const val DAY = 24L * 60 * 60 * 1000

    sealed class Result {
        data class Found(val info: UpdateInfo) : Result()
        object UpToDate : Result()
        object NoNetwork : Result()
        object Skipped : Result()
    }

    /** Блокирующий вызов: запускать не в главном потоке. Автопроверка — не чаще раза в сутки. */
    fun check(ctx: Context, force: Boolean): Result {
        val prefs = Prefs(ctx)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.lastCheck < DAY) return Result.Skipped
        return try {
            val c = URL("https://api.github.com/repos/$REPO/releases/latest")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "SleepTimer")
            if (c.responseCode != 200) return Result.NoNetwork
            val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            prefs.lastCheck = now
            val tag = json.getString("tag_name")
            if (!isNewer(tag, BuildConfig.VERSION_NAME)) return Result.UpToDate
            val assets = json.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val url = a.getString("browser_download_url")
                if (url.endsWith(".apk") && url.startsWith("https://github.com/$REPO/")) {
                    return Result.Found(UpdateInfo(tag.removePrefix("v"), url, a.getLong("size")))
                }
            }
            Result.UpToDate
        } catch (e: Exception) {
            Result.NoNetwork
        }
    }

    /** Блокирующий вызов. Возвращает файл или null, если не вышло (размер сверяется). */
    fun download(ctx: Context, info: UpdateInfo, onProgress: (Int) -> Unit): File? {
        if (!info.url.startsWith("https://github.com/$REPO/") || !info.url.endsWith(".apk")) return null
        return try {
            val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
            val out = File(dir, "update.apk")
            val c = URL(info.url).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "SleepTimer")
            if (c.responseCode != 200) return null
            var done = 0L
            c.inputStream.use { ins ->
                out.outputStream().use { os ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        os.write(buf, 0, n)
                        done += n
                        onProgress((done * 100 / info.size).toInt().coerceAtMost(100))
                    }
                }
            }
            if (done != info.size) { out.delete(); null } else out
        } catch (e: Exception) {
            null
        }
    }

    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", apk)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }
}
