package com.example.vocabapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Base64
import java.util.UUID
import kotlin.math.max

/**
 * 词条配图与自定义音频的私有目录存储。
 *
 * 所有媒体均复制到应用私有目录 deck_media/，相册或手机原文件被删除后仍可正常使用；
 * 图片统一压缩到最长边 720px 的 JPEG，避免大量配图撑爆存储空间。
 */
class DeckMediaRepository(private val context: Context) {
    private val mediaDir: File get() = File(context.filesDir, "deck_media").apply { if (!exists()) mkdirs() }

    /** 选择图片并压缩保存，返回私有路径 */
    suspend fun saveImage(uri: Uri): String? = withContext(Dispatchers.IO) {
        val bytes = readBytes(uri, MAX_IMAGE_INPUT) ?: return@withContext null
        writeCompressedImage(bytes)
    }

    /** 选择音频并复制保存，返回私有路径 */
    suspend fun saveAudio(uri: Uri): String? = withContext(Dispatchers.IO) {
        val name = queryDisplayName(uri) ?: uri.lastPathSegment
        val ext = name?.substringAfterLast('.', "")
            ?.lowercase()
            ?.takeIf { it.length in 2..5 && it.all { c -> c in 'a'..'z' || c in '0'..'9' } }
            ?: "mp3"
        val bytes = readBytes(uri, MAX_AUDIO_INPUT) ?: return@withContext null
        val target = File(mediaDir, "aud_${UUID.randomUUID()}.$ext")
        try {
            target.writeBytes(bytes)
            target.absolutePath
        } catch (e: Exception) {
            null
        }
    }

    /** 将导出 JSON 内嵌的 data URI 媒体还原到私有目录；若为普通私有路径则校验文件存在 */
    suspend fun materialize(value: String?, isImage: Boolean): String? = withContext(Dispatchers.IO) {
        val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return@withContext null
        if (!raw.startsWith("data:")) {
            return@withContext raw.takeIf { File(it).exists() }
        }
        val comma = raw.indexOf(',')
        if (comma < 0) return@withContext null
        try {
            val bytes = Base64.getDecoder().decode(raw.substring(comma + 1))
            if (isImage) {
                writeCompressedImage(bytes)
            } else {
                val mime = raw.substringBefore(';').removePrefix("data:")
                val ext = audioExtensionForMime(mime)
                val target = File(mediaDir, "aud_${UUID.randomUUID()}.$ext")
                target.writeBytes(bytes)
                target.absolutePath
            }
        } catch (e: Exception) {
            null
        }
    }

    /** 将私有媒体文件编码为可写入 JSON 的 data URI，便于导出后完整还原图片与音频 */
    suspend fun toDataUri(path: String?, isImage: Boolean): String? = withContext(Dispatchers.IO) {
        val file = path?.let { File(it) }?.takeIf { it.exists() && it.isFile } ?: return@withContext null
        if (file.length() > MAX_EMBED_MEDIA) return@withContext null
        try {
            val mime = if (isImage) "image/jpeg" else mimeForAudio(file.extension)
            "data:$mime;base64,${Base64.getEncoder().encodeToString(file.readBytes())}"
        } catch (e: Exception) {
            null
        }
    }

    /** 安全删除私有媒体文件，仅允许删除 deck_media 目录内的文件 */
    fun delete(path: String?) {
        val file = path?.let { File(it) } ?: return
        runCatching {
            if (file.parentFile?.canonicalPath == mediaDir.canonicalPath) file.delete()
        }
    }

    /** 清理不再被任何词库与小组引用的媒体文件（删除词库后调用） */
    fun cleanupOrphans(decks: List<Deck>, groups: List<WordGroup>) {
        val referenced = HashSet<String>()
        (decks.flatMap { it.words } + groups.flatMap { it.words }).forEach { w ->
            w.imagePath?.let(referenced::add)
            w.audioPath?.let(referenced::add)
        }
        mediaDir.listFiles()?.forEach { file ->
            if (file.isFile && file.absolutePath !in referenced) runCatching { file.delete() }
        }
    }

    private fun writeCompressedImage(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val longest = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (longest / (sample * 2) >= MAX_IMAGE_EDGE) sample *= 2
            val decode = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decode) ?: return null
            val scaled = scaleIfNeeded(decoded, MAX_IMAGE_EDGE)
            val target = File(mediaDir, "img_${UUID.randomUUID()}.jpg")
            target.outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 84, out)
            }
            if (scaled != decoded) scaled.recycle()
            if (decoded != scaled) decoded.recycle()
            target.absolutePath
        } catch (e: Exception) {
            null
        }
    }

    private fun scaleIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            max(1, (bitmap.width * ratio).toInt()),
            max(1, (bitmap.height * ratio).toInt()),
            true
        )
    }

    private fun readBytes(uri: Uri, limitBytes: Int): ByteArray? = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > limitBytes) return null
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    } catch (e: Exception) {
        null
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        context.contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) c.getString(idx) else null
            } else null
        }
    } catch (e: Exception) {
        null
    }

    private fun mimeForAudio(ext: String): String = when (ext.lowercase()) {
        "wav" -> "audio/wav"
        "m4a", "mp4", "aac" -> "audio/mp4"
        "ogg", "oga" -> "audio/ogg"
        "webm" -> "audio/webm"
        "flac" -> "audio/flac"
        else -> "audio/mpeg"
    }

    private fun audioExtensionForMime(mime: String): String = when {
        mime.contains("wav") -> "wav"
        mime.contains("mp4") || mime.contains("aac") || mime.contains("m4a") -> "m4a"
        mime.contains("ogg") -> "ogg"
        mime.contains("webm") -> "webm"
        mime.contains("flac") -> "flac"
        else -> "mp3"
    }

    companion object {
        private const val MAX_IMAGE_INPUT = 20 * 1024 * 1024
        private const val MAX_AUDIO_INPUT = 20 * 1024 * 1024
        private const val MAX_EMBED_MEDIA = 8 * 1024 * 1024
        private const val MAX_IMAGE_EDGE = 720
    }
}
