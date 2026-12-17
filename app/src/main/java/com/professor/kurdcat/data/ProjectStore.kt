package com.professor.kurdcat.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

object ProjectStore {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun dir(ctx: Context) = File(ctx.filesDir, "projects").apply { mkdirs() }

    suspend fun list(ctx: Context): List<Project> = withContext(Dispatchers.IO) {
        dir(ctx).listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f ->
            runCatching { json.decodeFromString(Project.serializer(), f.readText()).migrate() }.getOrNull()
        }.sortedByDescending { it.updatedAt }
    }

    suspend fun load(ctx: Context, id: String): Project? = withContext(Dispatchers.IO) {
        val f = File(dir(ctx), "$id.json")
        if (!f.exists()) null else runCatching { json.decodeFromString(Project.serializer(), f.readText()).migrate() }.getOrNull()
    }

    suspend fun save(ctx: Context, p: Project) = withContext(Dispatchers.IO) {
        val f = File(dir(ctx), "${p.id}.json")
        val tmp = File(dir(ctx), "${p.id}.tmp")
        tmp.writeText(json.encodeToString(Project.serializer(), p))
        tmp.renameTo(f)
    }

    suspend fun delete(ctx: Context, id: String) = withContext(Dispatchers.IO) {
        File(dir(ctx), "$id.json").delete()
    }

    /** Packs the project and all its media into a single .kurdcat (zip) file for moving between devices. */
    suspend fun exportPackage(ctx: Context, p: Project): File = withContext(Dispatchers.IO) {
        val out = File(ctx.cacheDir, "share").apply { mkdirs() }
        val file = File(out, p.name.replace(Regex("[^\\p{L}\\p{N}_ -]"), "_").ifBlank { "project" } + ".kurdcat")
        val uris = LinkedHashMap<String, String>()
        fun media(u: String?): String? {
            if (u == null || u.startsWith("asset:///")) return u
            return uris.getOrPut(u) { "media/" + uris.size + "_" + (Uri.parse(u).lastPathSegment ?: "f").takeLast(40).replace(Regex("[^A-Za-z0-9._-]"), "_") }
        }
        val mapped = p.copy(
            clips = p.clips.map { it.copy(uri = media(it.uri)!!) },
            audios = p.audios.map { it.copy(uri = media(it.uri)!!) },
            texts = p.texts.map { it.copy(imageUri = media(it.imageUri)) },
        )
        java.util.zip.ZipOutputStream(file.outputStream().buffered()).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry("project.json"))
            zip.write(json.encodeToString(Project.serializer(), mapped).toByteArray())
            zip.closeEntry()
            p.lut?.let { lut ->
                val lf = File(File(ctx.filesDir, "luts"), lut)
                if (lf.exists()) {
                    zip.putNextEntry(java.util.zip.ZipEntry("luts/$lut"))
                    lf.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            for ((u, name) in uris) {
                runCatching {
                    val input = if (u.startsWith("file:")) File(Uri.parse(u).path!!).inputStream() else ctx.contentResolver.openInputStream(Uri.parse(u))
                    input?.use { i ->
                        zip.putNextEntry(java.util.zip.ZipEntry(name))
                        i.copyTo(zip)
                        zip.closeEntry()
                    }
                }
            }
        }
        file
    }

    /** Imports a .kurdcat package. */
    suspend fun importPackage(ctx: Context, uri: Uri): Project? = withContext(Dispatchers.IO) {
        val id = newId()
        val base = File(ctx.filesDir, "imported/$id").apply { mkdirs() }
        var proj: Project? = null
        ctx.contentResolver.openInputStream(uri)?.use { ins ->
            java.util.zip.ZipInputStream(ins.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    val name = e.name
                    if (name.contains("..")) continue
                    when {
                        name == "project.json" -> proj = runCatching {
                            json.decodeFromString(Project.serializer(), zip.readBytes().decodeToString()).migrate()
                        }.getOrNull()
                        name.startsWith("luts/") -> File(File(ctx.filesDir, "luts").apply { mkdirs() }, name.removePrefix("luts/")).outputStream().use { zip.copyTo(it) }
                        name.startsWith("media/") -> File(base, name.removePrefix("media/")).outputStream().use { zip.copyTo(it) }
                    }
                }
            }
        }
        val p = proj ?: return@withContext null
        fun fix(u: String?): String? = when {
            u == null -> null
            u.startsWith("media/") -> Uri.fromFile(File(base, u.removePrefix("media/"))).toString()
            else -> u
        }
        val fixed = p.copy(
            id = id,
            updatedAt = System.currentTimeMillis(),
            clips = p.clips.map { it.copy(uri = fix(it.uri)!!) },
            audios = p.audios.map { it.copy(uri = fix(it.uri)!!) },
            texts = p.texts.map { it.copy(imageUri = fix(it.imageUri)) },
        )
        save(ctx, fixed)
        fixed
    }
}

object MediaTools {

    fun takePermission(ctx: Context, uri: Uri) {
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun isImage(ctx: Context, uri: Uri): Boolean {
        val type = runCatching { ctx.contentResolver.getType(uri) }.getOrNull() ?: return uri.toString().let {
            it.endsWith(".jpg", true) || it.endsWith(".png", true) || it.endsWith(".jpeg", true) || it.endsWith(".webp", true)
        }
        return type.startsWith("image/")
    }

    fun displayName(ctx: Context, uri: Uri): String {
        return runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "مۆسیقا"
    }

    suspend fun durationMs(ctx: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            runCatching { r.release() }
        }
    }

    /** Grabs the exact frame at [sourceMs] of a video and saves it as a PNG (for freeze frames). */
    suspend fun grabFrame(ctx: Context, uri: String, sourceMs: Long): Uri? = withContext(Dispatchers.IO) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, Uri.parse(uri))
            val bmp = r.getFrameAtTime(sourceMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST) ?: return@withContext null
            val dir = File(ctx.filesDir, "frames").apply { mkdirs() }
            val f = File(dir, "frame_${System.currentTimeMillis()}.png")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            Uri.fromFile(f)
        } catch (e: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

    suspend fun clipFromUri(ctx: Context, uri: Uri): Clip? {
        takePermission(ctx, uri)
        return if (isImage(ctx, uri)) {
            Clip(uri = uri.toString(), isImage = true, sourceDurationMs = 60_000, startMs = 0, endMs = 3_000)
        } else {
            val d = durationMs(ctx, uri)
            if (d <= 0) null else Clip(uri = uri.toString(), sourceDurationMs = d)
        }
    }
}

/** Small thumbnail cache used by the timeline, filter cards and project list. */
object Thumbs {
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val retrievers = HashMap<String, MediaMetadataRetriever>()
    private val lock = Mutex()
    private const val THUMB_H = 160

    suspend fun get(ctx: Context, uri: String, isImage: Boolean, timeMs: Long): Bitmap? {
        val q = if (isImage) 0L else (timeMs / 500) * 500
        val key = "$uri@$q"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            lock.withLock {
                cache.get(key)?.let { return@withLock it }
                val bmp = runCatching {
                    if (isImage) decodeImage(ctx, Uri.parse(uri), THUMB_H * 2) else videoFrame(ctx, uri, q)
                }.getOrNull()
                if (bmp != null) cache.put(key, bmp)
                bmp
            }
        }
    }

    private fun videoFrame(ctx: Context, uri: String, timeMs: Long): Bitmap? {
        val r = retrievers.getOrPut(uri) {
            if (retrievers.size > 6) {
                retrievers.values.forEach { runCatching { it.release() } }
                retrievers.clear()
            }
            MediaMetadataRetriever().apply { setDataSource(ctx, Uri.parse(uri)) }
        }
        val frame = r.getFrameAtTime(timeMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
        val scale = THUMB_H.toFloat() / frame.height
        val out = Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt().coerceAtLeast(1), THUMB_H, true)
        if (out != frame) frame.recycle()
        return out
    }

    fun decodeImage(ctx: Context, uri: Uri, maxSide: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / (sample * 2) >= maxSide && opts.outHeight / (sample * 2) >= maxSide) sample *= 2
        val opts2 = BitmapFactory.Options().apply { inSampleSize = sample }
        return ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts2) }
    }
}
