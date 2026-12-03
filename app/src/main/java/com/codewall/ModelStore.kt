package com.codewall
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/** Свои 3D-модели: компактный файл .pm3 (уже оптимизированная сетка). Встроенные модели: id «m:0..3». */
object ModelStore {
    private const val MAGIC = 0x504D3301
    // Stored imports are already simplified to 6,000 triangles. Keep generous bounds
    // for older files, but reject malformed files before allocating large arrays.
    private const val MAX_STORED_VERTICES = 100_000
    private const val MAX_STORED_TRIANGLES = 100_000
    private const val MAX_STORED_BYTES = 3L * 1024L * 1024L
    private fun dir(ctx: Context): File { val d = File(ctx.filesDir, "models"); d.mkdirs(); return d }

    fun save(ctx: Context, name: String, m: Mesh): String {
        val fn = "m" + System.currentTimeMillis() + ".pm3"
        DataOutputStream(BufferedOutputStream(FileOutputStream(File(dir(ctx), fn)))).use { o ->
            o.writeInt(MAGIC); o.writeUTF(name.take(24))
            o.writeInt(m.vertCount)
            for (f in m.v) o.writeFloat(f)
            o.writeInt(m.triCount)
            for (i in m.t) o.writeInt(i)
        }
        return "f:$fn"
    }

    private fun read(f: File, withMesh: Boolean): Pair<String, Mesh?>? {
        if (!f.isFile || f.length() !in 10L..MAX_STORED_BYTES) return null
        return try {
        DataInputStream(BufferedInputStream(FileInputStream(f))).use { i ->
            if (i.readInt() != MAGIC) return@use null
            val name = i.readUTF().take(24)
            if (!withMesh) return@use Pair(name, null)
            val vc = i.readInt()
            if (vc !in 3..MAX_STORED_VERTICES) return@use null
            if (i.available().toLong() < vc.toLong() * 12L + 4L) return@use null
            val v = FloatArray(vc * 3) { i.readFloat() }
            if (v.any { !it.isFinite() }) return@use null
            val tc = i.readInt()
            if (tc !in 1..MAX_STORED_TRIANGLES) return@use null
            if (i.available().toLong() != tc.toLong() * 12L) return@use null
            val t = IntArray(tc * 3) { i.readInt() }
            for (x in t) if (x < 0 || x >= vc) return@use null
            Pair(name, Mesh(v, t))
        }
        } catch (e: Exception) { null }
    }

    fun list(ctx: Context): List<Pair<String, String>> =
        (dir(ctx).listFiles() ?: emptyArray<File>()).filter { it.name.endsWith(".pm3") }
            .sortedByDescending { it.lastModified() }
            .mapNotNull { f -> read(f, false)?.let { Pair("f:" + f.name, it.first) } }

    fun importModel(ctx: Context, uri: Uri): Pair<String, String>? {
        return try {
            val displayName = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "model"
            val extension = displayName.substringAfterLast('.', "").lowercase()
            if (extension == "pm3") {
                val target = File.createTempFile("poipaper-import-", ".pm3", dir(ctx))
                try {
                    val input = ctx.contentResolver.openInputStream(uri) ?: run { target.delete(); return null }
                    input.use { source ->
                        FileOutputStream(target).use { output ->
                            val buffer = ByteArray(8192)
                            var total = 0L
                            while (true) {
                                val count = source.read(buffer)
                                if (count < 0) break
                                total += count
                                require(total <= 12L * 1024L * 1024L) { "PM3 file is too large" }
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                    val model = read(target, true) ?: throw IllegalArgumentException("Invalid or oversized PM3 model")
                    var mesh = model.second ?: throw IllegalArgumentException("Empty PM3 model")
                    // Normalize and clean imported PM3 data just like OBJ/STL/GLB.
                    // PM3 files from older versions may contain excessive geometry.
                    mesh = mesh.cleaned()
                    if (mesh.triCount > ModelLoader.STORE_TRIS) mesh = mesh.decimated(ModelLoader.STORE_TRIS)
                    val id = save(ctx, model.first, mesh)
                    target.delete()
                    Pair(id, model.first)
                } catch (e: Exception) {
                    target.delete()
                    throw e
                }
            } else {
                val input = ctx.contentResolver.openInputStream(uri) ?: return null
                val bytes = ByteArrayOutputStream()
                input.use { source ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= ModelLoader.MAX_BYTES) { "Model file is too large" }
                        bytes.write(buffer, 0, count)
                    }
                }
                val imported = ModelLoader.importBytes(displayName, bytes.toByteArray()) { }
                val mesh = imported.mesh ?: throw IllegalArgumentException("The selected file is not a 3D mesh")
                val id = save(ctx, imported.title, mesh)
                Pair(id, imported.title)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun resolve(ctx: Context, id: String): Mesh? = when {
        id.startsWith("m:") -> Mesh.builtin((id.substring(2).toIntOrNull() ?: 0).coerceIn(0, Mesh.BUILTIN_NAMES.size - 1))
        id.startsWith("x:") -> {
            val body = id.substring(2)
            val bar = body.lastIndexOf('|')
            val shapeId = if (bar > 0) body.substring(0, bar) else body
            val depth = if (bar > 0) (body.substring(bar + 1).toIntOrNull() ?: 40) else 40
            Shapes.resolve(ctx, shapeId)?.let { MeshKit.fromMask(it, depth) }
        }
        id.startsWith("f:") -> read(File(dir(ctx), File(id.substring(2)).name), true)?.second
        else -> null
    }

    fun nameOf(ctx: Context, id: String): String = when {
        id.startsWith("m:") -> Mesh.BUILTIN_NAMES.getOrElse(id.substring(2).toIntOrNull() ?: 0) { "Модель" }
        id.startsWith("x:") -> "Фигура: " + Shapes.nameOf(id.substring(2).substringBeforeLast('|'))
        else -> read(File(dir(ctx), File(id.substring(2)).name), false)?.first ?: "Модель"
    }

    fun delete(ctx: Context, id: String) { if (id.startsWith("f:")) File(dir(ctx), File(id.substring(2)).name).delete() }
}
