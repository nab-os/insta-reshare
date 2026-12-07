package dev.nabos.reshare

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** Downloads a post's files into cache/shared/ (served to other apps by the FileProvider). */
class Downloader(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val dir: File get() = File(context.cacheDir, "shared").apply { mkdirs() }

    /** [progress] gets (file index, bytes so far, total bytes or -1). */
    suspend fun download(post: Post, progress: (Int, Long, Long) -> Unit): List<File> =
        withContext(Dispatchers.IO) {
            cleanOld()
            post.items.mapIndexed { i, item ->
                val ext = if (item.isVideo) "mp4" else "jpg"
                val name = buildString {
                    if (post.author.isNotEmpty()) append(post.author).append('_')
                    append(post.code)
                    if (post.items.size > 1) append('_').append(i + 1)
                    append('.').append(ext)
                }
                val file = File(dir, name)
                if (file.length() > 0) return@mapIndexed file // shared again: reuse

                val request = Request.Builder()
                    .url(item.url)
                    .header("User-Agent", Instagram.userAgent(context))
                    .header("Referer", "${Instagram.ORIGIN}/")
                    .build()
                val part = File(dir, "$name.part")
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw FetchError("Download failed (HTTP ${response.code}).")
                    val body = response.body
                    val total = body.contentLength()
                    body.byteStream().use { input ->
                        part.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var done = 0L
                            while (true) {
                                ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                output.write(buffer, 0, n)
                                done += n
                                progress(i, done, total)
                            }
                        }
                    }
                }
                part.renameTo(file)
                file
            }
        }

    /**
     * The receiving app reads the file after we hand it over, so files can't be deleted right
     * away; drop anything older than a day instead.
     */
    private fun cleanOld() {
        val cutoff = System.currentTimeMillis() - 24 * 3600 * 1000L
        dir.listFiles()?.filter { it.lastModified() < cutoff || it.name.endsWith(".part") }
            ?.forEach { it.delete() }
    }
}
