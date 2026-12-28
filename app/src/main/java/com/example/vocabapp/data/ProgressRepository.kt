package com.example.vocabapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 熟练度进度持久化：独立于词库文件，按「词库 ID::单词」记录 */
class ProgressRepository(private val context: Context) {
    private val storeFile: File get() = File(context.filesDir, "progress.json")

    suspend fun load(): Map<String, ProgressRecord> = withContext(Dispatchers.IO) {
        if (!storeFile.exists()) return@withContext emptyMap()
        try {
            val root = JSONObject(storeFile.readText(Charsets.UTF_8))
            val arr = root.optJSONArray("records") ?: return@withContext emptyMap()
            val result = mutableMapOf<String, ProgressRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("key")
                if (key.isBlank()) continue
                result[key] = ProgressRecord(
                    recognizeLevel = obj.optInt("recognizeLevel", 0).takeIf { it in 1..10 },
                    spellLevel = obj.optInt("spellLevel", 0).takeIf { it in 1..10 },
                    combinedLevel = obj.optInt("combinedLevel", 0).takeIf { it in 1..10 },
                    recognizeCount = obj.optInt("recognizeCount", 0),
                    spellCount = obj.optInt("spellCount", 0),
                    recognizeStreak = obj.optInt("recognizeStreak", 0),
                    spellStreak = obj.optInt("spellStreak", 0),
                    reviewCount = obj.optInt("reviewCount", 0),
                    nextReviewAt = obj.optLong("nextReviewAt", 0L),
                    lastTestedAt = obj.optLong("lastTestedAt", 0L)
                )
            }
            result
        } catch (e: Exception) {
            emptyMap()
        }
    }

    suspend fun save(records: Map<String, ProgressRecord>) = withContext(Dispatchers.IO) {
        val root = JSONObject()
        val arr = JSONArray()
        records.forEach { (key, record) ->
            val obj = JSONObject()
                .put("key", key)
                .put("recognizeCount", record.recognizeCount)
                .put("spellCount", record.spellCount)
                .put("recognizeStreak", record.recognizeStreak)
                .put("spellStreak", record.spellStreak)
                .put("reviewCount", record.reviewCount)
                .put("nextReviewAt", record.nextReviewAt)
                .put("lastTestedAt", record.lastTestedAt)
            record.recognizeLevel?.let { obj.put("recognizeLevel", it) }
            record.spellLevel?.let { obj.put("spellLevel", it) }
            record.combinedLevel?.let { obj.put("combinedLevel", it) }
            arr.put(obj)
        }
        root.put("records", arr)
        val tmp = File(storeFile.parentFile, "progress.json.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (storeFile.exists()) storeFile.delete()
        tmp.renameTo(storeFile)
    }
}
