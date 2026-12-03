package com.codewall

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/** Копирует выбранный ролик в приватное хранилище; размер ограничен для защиты памяти и диска. */
object VideoStore {
    private const val MAX_BYTES = 120L * 1024L * 1024L

    private fun directory(context: Context): File =
        File(context.filesDir, "ascii-video").apply { mkdirs() }

    fun save(context: Context, uri: Uri): String {
        val mime = context.contentResolver.getType(uri).orEmpty()
        val extension = when {
            mime.contains("webm", true) -> "webm"
            mime.contains("quicktime", true) -> "mov"
            else -> "mp4"
        }
        val name = "clip_${System.currentTimeMillis()}.$extension"
        val target = File(directory(context), name)
        var copied = 0L
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw ModelException("Не удалось открыть видео.")
            input.use { stream ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = stream.read(buffer)
                        if (count < 0) break
                        copied += count
                        if (copied > MAX_BYTES) throw ModelException("Видео слишком большое. Максимальный размер — 120 МБ.")
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                }
            }
            if (copied == 0L) throw ModelException("Выбранный видеофайл пуст.")
            return name
        } catch (error: Throwable) {
            target.delete()
            throw error
        }
    }

    fun file(context: Context, name: String): File {
        val safeName = File(name).name
        return File(directory(context), safeName)
    }
}
