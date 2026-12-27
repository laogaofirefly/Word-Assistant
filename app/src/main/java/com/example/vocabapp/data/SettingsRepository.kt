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
            PushSettings(
                enabled = obj.optBoolean("enabled", true),
                hour = obj.optInt("hour", 8).coerceIn(0, 23),
                minute = obj.optInt("minute", 0).coerceIn(0, 59)
            )
        } catch (e: Exception) {
            PushSettings()
        }
    }

    suspend fun save(settings: PushSettings) = withContext(Dispatchers.IO) {
        val obj = JSONObject()
            .put("enabled", settings.enabled)
            .put("hour", settings.hour)
            .put("minute", settings.minute)
        val tmp = File(storeFile.parentFile, "settings.json.tmp")
        tmp.writeText(obj.toString(), Charsets.UTF_8)
        if (storeFile.exists()) storeFile.delete()
        tmp.renameTo(storeFile)
    }
}
