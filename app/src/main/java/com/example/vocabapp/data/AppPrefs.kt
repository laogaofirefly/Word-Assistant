package com.example.vocabapp.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** 全局外观与音频设置 */
data class AppSettings(
    val fontScale: Float = 1.0f,
    val backgroundImagePath: String? = null,
    val musicPath: String? = null,
    val musicEnabled: Boolean = false,
    /** 主题模式：system 跟随系统 / light 浅色 / dark 深色 */
    val themeMode: String = "system"
)

class AppPrefsRepository(private val context: Context) {
    private val storeFile: File get() = File(context.filesDir, "app_prefs.json")
    private val imageFile: File get() = File(context.filesDir, "background_image")
    private val musicFile: File get() = File(context.filesDir, "background_music")

    suspend fun load(): AppSettings = withContext(Dispatchers.IO) {
        if (!storeFile.exists()) return@withContext AppSettings()
        try {
            val obj = JSONObject(storeFile.readText(Charsets.UTF_8))
            AppSettings(
                fontScale = obj.optDouble("fontScale", 1.0).toFloat().coerceIn(0.8f, 1.4f),
                backgroundImagePath = obj.optString("backgroundImagePath").takeIf { it.isNotEmpty() }
                    ?.takeIf { File(it).exists() },
                musicPath = obj.optString("musicPath").takeIf { it.isNotEmpty() }
                    ?.takeIf { File(it).exists() },
                musicEnabled = obj.optBoolean("musicEnabled", false),
                themeMode = obj.optString("themeMode", "system")
                    .takeIf { it in setOf("system", "light", "dark") } ?: "system"
            )
        } catch (e: Exception) {
            AppSettings()
        }
    }

    suspend fun save(settings: AppSettings) = withContext(Dispatchers.IO) {
        val obj = JSONObject()
            .put("fontScale", settings.fontScale)
            .put("backgroundImagePath", settings.backgroundImagePath ?: "")
            .put("musicPath", settings.musicPath ?: "")
            .put("musicEnabled", settings.musicEnabled)
            .put("themeMode", settings.themeMode)
        val tmp = File(storeFile.parentFile, "app_prefs.json.tmp")
        tmp.writeText(obj.toString(), Charsets.UTF_8)
        if (storeFile.exists()) storeFile.delete()
        tmp.renameTo(storeFile)
    }

    /** 将用户选择的图片复制到私有目录，返回本地路径 */
    suspend fun saveImage(uri: Uri): String? = withContext(Dispatchers.IO) {
        deleteImage()
        copyToPrivate(uri, imageFile)?.absolutePath
    }

    /** 将用户选择的音频复制到私有目录，返回本地路径 */
    suspend fun saveMusic(uri: Uri): String? = withContext(Dispatchers.IO) {
        val name = queryDisplayName(uri) ?: "music.mp3"
        val ext = name.substringAfterLast('.', "").lowercase()
            .takeIf { it.length in 2..5 && it.all { c -> c in 'a'..'z' || c in '0'..'9' } }
            ?: "mp3"
        val target = File(context.filesDir, "background_music.$ext")
        backgroundDirFiles().forEach { if (it.name.startsWith("background_music.") && it != target) it.delete() }
        copyToPrivate(uri, target)?.absolutePath
    }

    fun deleteImage() {
        backgroundDirFiles().forEach { if (it.name.startsWith("background_image")) it.delete() }
    }

    fun deleteMusic() {
        backgroundDirFiles().forEach { if (it.name.startsWith("background_music.")) it.delete() }
    }

    private fun backgroundDirFiles(): List<File> =
        context.filesDir.listFiles()?.toList().orEmpty()

    private fun copyToPrivate(uri: Uri, target: File): File? {
        return try {
            val tmp = File(target.parentFile, "${target.name}.tmp")
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { src ->
                tmp.outputStream().use { dst -> src.copyTo(dst) }
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.delete()
                return null
            }
            target
        } catch (e: Exception) {
            null
        }
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        context.contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    } catch (e: Exception) {
        null
    }
}
