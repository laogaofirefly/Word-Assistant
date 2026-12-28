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
            val migrated = migrateLegacyKeys(result)
            if (migrated.keys != result.keys) save(migrated)
            migrated
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /**
     * 兼容旧版本按词库 ID 分散保存的进度：
     * 小组记录保持 group::<id>::word 隔离，其余词库记录统一合并至 free::word 共享池。
     */
    private fun migrateLegacyKeys(
        raw: Map<String, ProgressRecord>
    ): Map<String, ProgressRecord> {
        val result = LinkedHashMap<String, ProgressRecord>()
        raw.forEach { (key, record) ->
            val word = key.substringAfterLast("::", "")
            val normalized = when {
                key.startsWith(GROUP_DECK_PREFIX) || key.startsWith(FREE_DECK_ID) -> key
                word.isNotBlank() && word != key -> progressKey(FREE_DECK_ID, word)
                else -> key
            }
            val existing = result[normalized]
            result[normalized] = if (existing == null) record else mergeRecords(existing, record)
        }
        return result
    }

    private fun mergeRecords(a: ProgressRecord, b: ProgressRecord): ProgressRecord {
        val recent = if (b.lastTestedAt >= a.lastTestedAt) b else a
        val reviewTimes = listOfNotNull(
            a.nextReviewAt.takeIf { it > 0L },
            b.nextReviewAt.takeIf { it > 0L }
        )
        return recent.copy(
            recognizeLevel = maxOf(a.recognizeLevel ?: 0, b.recognizeLevel ?: 0).takeIf { it > 0 },
            spellLevel = maxOf(a.spellLevel ?: 0, b.spellLevel ?: 0).takeIf { it > 0 },
            combinedLevel = maxOf(a.combinedLevel ?: 0, b.combinedLevel ?: 0).takeIf { it > 0 },
            recognizeCount = a.recognizeCount + b.recognizeCount,
            spellCount = a.spellCount + b.spellCount,
            recognizeStreak = maxOf(a.recognizeStreak, b.recognizeStreak),
            spellStreak = maxOf(a.spellStreak, b.spellStreak),
            reviewCount = a.reviewCount + b.reviewCount,
            nextReviewAt = reviewTimes.minOrNull() ?: 0L,
            lastTestedAt = maxOf(a.lastTestedAt, b.lastTestedAt)
        )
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
