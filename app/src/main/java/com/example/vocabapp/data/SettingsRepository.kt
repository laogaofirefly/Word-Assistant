package com.example.vocabapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

class SettingsRepository(private val context: Context) {
    private val storeFile: File get() = File(context.filesDir, "settings.json")

    suspend fun load(): PushSettings = withContext(Dispatchers.IO) {
        if (!storeFile.exists()) return@withContext PushSettings()
        try {
            val obj = JSONObject(storeFile.readText(Charsets.UTF_8))
            // 未手动设置过推送时间的旧版本配置自动迁移到默认零点
            val customTime = obj.optBoolean("customTime", false)
            val result = PushSettings(
                enabled = obj.optBoolean("enabled", true),
                hour = if (customTime) obj.optInt("hour", PushSettings.DEFAULT_HOUR).coerceIn(0, 23)
                else PushSettings.DEFAULT_HOUR,
                minute = if (customTime) obj.optInt("minute", PushSettings.DEFAULT_MINUTE).coerceIn(0, 59)
                else PushSettings.DEFAULT_MINUTE,
                customTime = customTime
            )
            if (!customTime && (result.hour != PushSettings.DEFAULT_HOUR ||
                    result.minute != PushSettings.DEFAULT_MINUTE)
            ) {
                save(result)
            }
            result
        } catch (e: Exception) {
            PushSettings()
        }
    }

    suspend fun save(settings: PushSettings) = withContext(Dispatchers.IO) {
        val obj = JSONObject()
            .put("enabled", settings.enabled)
            .put("hour", settings.hour)
            .put("minute", settings.minute)
            .put("customTime", settings.customTime)
        val tmp = File(storeFile.parentFile, "settings.json.tmp")
        tmp.writeText(obj.toString(), Charsets.UTF_8)
        if (storeFile.exists()) storeFile.delete()
        tmp.renameTo(storeFile)
    }
}
