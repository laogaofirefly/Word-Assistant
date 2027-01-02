package com.example.vocabapp.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** 一首已导入到应用私有目录的背景音乐 */
data class MusicTrack(
    val id: String,
    val name: String,
    val path: String
)

/** 全局外观与音频设置 */
data class AppSettings(
    val fontScale: Float = 1.0f,
    val backgroundImagePath: String? = null,
    /** 已复制到应用私有目录的音乐列表，删除手机本地原文件不影响播放 */
    val musicTracks: List<MusicTrack> = emptyList(),
    /** 当前播放曲目在列表中的下标 */
    val musicIndex: Int = 0,
    /** sequential 顺序播放（播完停止） / loop 列表循环 / single 单曲循环 */
    val musicPlayMode: String = "loop",
    val musicEnabled: Boolean = false,
    /** 主题模式：system 跟随系统 / light 浅色 / dark 深色 */
    val themeMode: String = "system",
    /** 进入新题 / 背诵下一个单词时是否自动播放发音 */
    val autoPlayWordAudio: Boolean = false,
    /** 背诵默认词数：0 表示「不限制 / 按词库剩余全部」，>0 为默认数量 */
    val defaultReciteCount: Int = 10,
    /** 背诵后默认进入的自测板块：RECOGNIZE / SPELL */
    val defaultQuizMode: String = "RECOGNIZE",
    /** 云端高精度识别的 API Key（留空表示未配置，仅离线识别） */
    val cloudOcrApiKey: String = "",
    /** 云端识别服务端点（OpenAI 兼容，默认阿里云通义千问） */
    val cloudOcrBaseUrl: String = "https://dashscope.aliyuncs.com/compatible-mode/v1",
    /** 云端识别模型名 */
    val cloudOcrModel: String = "qwen-vl-max"
)

class AppPrefsRepository(private val context: Context) {
    private val storeFile: File get() = File(context.filesDir, "app_prefs.json")
    private val imageFile: File get() = File(context.filesDir, "background_image")
    private val musicDir: File get() = File(context.filesDir, "music")

    suspend fun load(): AppSettings = withContext(Dispatchers.IO) {
        if (!storeFile.exists()) return@withContext AppSettings()
        try {
            val obj = JSONObject(storeFile.readText(Charsets.UTF_8))
            val tracks = readTracks(obj)
            val validTracks = tracks.filter { File(it.path).exists() }
            val mode = obj.optString("musicPlayMode", "loop")
                .takeIf { it in setOf("sequential", "loop", "single") } ?: "loop"
            AppSettings(
                fontScale = obj.optDouble("fontScale", 1.0).toFloat().coerceIn(0.8f, 1.4f),
                backgroundImagePath = obj.optString("backgroundImagePath").takeIf { it.isNotEmpty() }
                    ?.takeIf { File(it).exists() },
                musicTracks = validTracks,
                musicIndex = obj.optInt("musicIndex", 0).coerceIn(0, (validTracks.size - 1).coerceAtLeast(0)),
                musicPlayMode = mode,
                musicEnabled = obj.optBoolean("musicEnabled", false) && validTracks.isNotEmpty(),
                themeMode = obj.optString("themeMode", "system")
                    .takeIf { it in setOf("system", "light", "dark") } ?: "system",
                autoPlayWordAudio = obj.optBoolean("autoPlayWordAudio", false),
                defaultReciteCount = obj.optInt("defaultReciteCount", 10).coerceIn(0, 999_999),
                defaultQuizMode = obj.optString("defaultQuizMode", "RECOGNIZE")
                    .takeIf { it in setOf("RECOGNIZE", "SPELL") } ?: "RECOGNIZE",
                cloudOcrApiKey = obj.optString("cloudOcrApiKey"),
                cloudOcrBaseUrl = obj.optString("cloudOcrBaseUrl", "https://dashscope.aliyuncs.com/compatible-mode/v1")
                    .ifBlank { "https://dashscope.aliyuncs.com/compatible-mode/v1" },
                cloudOcrModel = obj.optString("cloudOcrModel", "qwen-vl-max").ifBlank { "qwen-vl-max" }
            )
        } catch (e: Exception) {
            AppSettings()
        }
    }

    suspend fun save(settings: AppSettings) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        settings.musicTracks.forEach { track ->
            arr.put(
                JSONObject()
                    .put("id", track.id)
                    .put("name", track.name)
                    .put("path", track.path)
            )
        }
        val obj = JSONObject()
            .put("fontScale", settings.fontScale)
            .put("backgroundImagePath", settings.backgroundImagePath ?: "")
            .put("musicTracks", arr)
            .put("musicIndex", settings.musicIndex)
            .put("musicPlayMode", settings.musicPlayMode)
            .put("musicEnabled", settings.musicEnabled)
            .put("themeMode", settings.themeMode)
            .put("autoPlayWordAudio", settings.autoPlayWordAudio)
            .put("defaultReciteCount", settings.defaultReciteCount)
            .put("defaultQuizMode", settings.defaultQuizMode)
            .put("cloudOcrApiKey", settings.cloudOcrApiKey)
            .put("cloudOcrBaseUrl", settings.cloudOcrBaseUrl)
            .put("cloudOcrModel", settings.cloudOcrModel)
        val tmp = File(storeFile.parentFile, "app_prefs.json.tmp")
        tmp.writeText(obj.toString(), Charsets.UTF_8)
        if (storeFile.exists()) storeFile.delete()
        tmp.renameTo(storeFile)
    }

    /** 兼容旧版本单曲设置：把 data/musicTracks 与旧 musicPath 一起读出来 */
    private fun readTracks(obj: JSONObject): List<MusicTrack> {
        val result = mutableListOf<MusicTrack>()
        val arr = obj.optJSONArray("musicTracks")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val path = item.optString("path")
                if (path.isEmpty()) continue
                result.add(
                    MusicTrack(
                        id = item.optString("id").ifEmpty { UUID.randomUUID().toString() },
                        name = item.optString("name").ifEmpty { File(path).nameWithoutExtension },
                        path = path
                    )
                )
            }
        }
        if (result.isEmpty()) {
            val legacy = obj.optString("musicPath")
            if (legacy.isNotEmpty()) {
                val file = File(legacy)
                if (file.exists()) {
                    result.add(
                        MusicTrack(
                            id = "legacy",
                            name = "背景音乐",
                            path = file.absolutePath
                        )
                    )
                }
            }
        }
        return result
    }

    /** 将用户选择的图片复制到私有目录，返回本地路径（删除相册原图不影响） */
    suspend fun saveImage(uri: Uri): String? = withContext(Dispatchers.IO) {
        deleteImage()
        copyToPrivate(uri, imageFile)?.absolutePath
    }

    /**
     * 将用户选择的一首音频复制到应用私有目录下的 music 文件夹，返回曲目信息。
     * 每次导入使用唯一文件名，因此可添加多首且互不覆盖。
     */
    suspend fun addMusic(uri: Uri, existingNames: Set<String>? = null): MusicTrack? = withContext(Dispatchers.IO) {
        val original = queryDisplayName(uri) ?: fileNameFromUri(uri)
        val cleanName = original?.substringBeforeLast('.', original)
            ?.replace('\\', '/')
            ?.substringAfterLast('/')
            ?.trim()
            ?.filter { it != '\n' && it != '\r' && it != '\t' }
            .orEmpty()
        val ext = original?.substringAfterLast('.', "")
            ?.substringAfterLast('/')
            ?.lowercase()
            ?.takeIf { it.length in 2..6 && it.all { c -> c in 'a'..'z' || c in '0'..'9' } }
            ?: "mp3"
        val baseName = cleanName.ifBlank { "未命名音乐" }.take(60)
        val existing = existingNames ?: load().musicTracks.map { it.name }.toSet()
        var displayName = baseName
        var suffix = 2
        while (displayName in existing) {
            displayName = "$baseName ($suffix)"
            suffix++
        }
        val id = UUID.randomUUID().toString()
        if (!musicDir.exists()) musicDir.mkdirs()
        val target = File(musicDir, "$id.$ext")
        val copied = copyToPrivate(uri, target) ?: return@withContext null
        MusicTrack(
            id = id,
            name = displayName,
            path = copied.absolutePath
        )
    }

    /** 删除指定曲目的私有文件（仅允许删除应用私有目录中的音乐文件） */
    fun deleteMusicFile(path: String) {
        val file = File(path)
        val parent = file.parentFile?.canonicalPath
        val inMusicDir = parent == musicDir.canonicalPath
        val legacyFile = parent == context.filesDir.canonicalPath && file.name.startsWith("background_music.")
        if (inMusicDir || legacyFile) {
            runCatching { file.delete() }
        }
    }

    fun deleteImage() {
        backgroundDirFiles().forEach { if (it.name.startsWith("background_image")) it.delete() }
    }

    /** 删除全部已导入音乐（含旧版本遗留文件） */
    fun deleteAllMusic() {
        backgroundDirFiles().forEach { if (it.name.startsWith("background_music.")) it.delete() }
        musicDir.listFiles()?.forEach { runCatching { it.delete() } }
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
                if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
            } else null
        }
    } catch (e: Exception) {
        null
    }

    /** 部分文件选择器不提供 DISPLAY_NAME，回退从 Uri 路径提取原始文件名 */
    private fun fileNameFromUri(uri: Uri): String? =
        uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: uri.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
}
