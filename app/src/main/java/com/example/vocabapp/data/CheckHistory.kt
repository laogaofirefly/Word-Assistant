package com.example.vocabapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** 单词检查中涉及的词条（含释义，供检查端判定与历史记录展示） */
data class CheckWord(
    val word: String,
    val meaning: String,
    val phonetic: String? = null,
    val example: String? = null,
    val hasAudio: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject()
        .put("word", word)
        .put("meaning", meaning)
        .put("phonetic", phonetic ?: "")
        .put("example", example ?: "")
        .put("hasAudio", hasAudio)

    companion object {
        fun fromWord(w: Word): CheckWord = CheckWord(
            word = w.word,
            meaning = w.fullMeaning ?: w.meaning,
            phonetic = w.phonetic,
            example = w.example,
            hasAudio = w.hasAudio
        )

        fun fromJson(obj: JSONObject): CheckWord? {
            val word = obj.optString("word").ifBlank { return null }
            return CheckWord(
                word = word,
                meaning = obj.optString("meaning"),
                phonetic = obj.optString("phonetic").takeIf { it.isNotEmpty() },
                example = obj.optString("example").takeIf { it.isNotEmpty() },
                hasAudio = obj.optBoolean("hasAudio", false)
            )
        }
    }
}

/** 一次单词检查的历史：只保存背错的单词，按时间倒序展示 */
data class CheckHistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val finishedAt: Long = System.currentTimeMillis(),
    val scope: String,
    val checkerName: String,
    val total: Int,
    val wrong: List<CheckWord>
)

/** 检查历史持久化：应用私有目录 JSON，保留最近 60 次记录 */
class CheckHistoryRepository(private val context: Context) {
    private val storeFile: File get() = File(context.filesDir, "check_history.json")
    private val lock = Any()
    private val maxRecords = 60

    suspend fun load(): List<CheckHistoryItem> = withContext(Dispatchers.IO) {
        synchronized(lock) { readLocked() }
    }

    suspend fun add(item: CheckHistoryItem): List<CheckHistoryItem> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val all = (listOf(item) + readLocked()).take(maxRecords)
            saveLocked(all)
            all
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        synchronized(lock) { saveLocked(emptyList()) }
    }

    private fun readLocked(): List<CheckHistoryItem> {
        if (!storeFile.exists()) return emptyList()
        return try {
            val root = JSONObject(storeFile.readText(Charsets.UTF_8))
            val arr = root.optJSONArray("records") ?: return emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val wrongArr = obj.optJSONArray("wrong") ?: JSONArray()
                val wrong = (0 until wrongArr.length()).mapNotNull { j ->
                    wrongArr.optJSONObject(j)?.let(CheckWord::fromJson)
                }
                CheckHistoryItem(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    finishedAt = obj.optLong("finishedAt", System.currentTimeMillis()),
                    scope = obj.optString("scope").ifBlank { "自选单词" },
                    checkerName = obj.optString("checkerName").ifBlank { "检查者" },
                    total = obj.optInt("total", 0).coerceAtLeast(0),
                    wrong = wrong
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveLocked(items: List<CheckHistoryItem>) {
        val root = JSONObject()
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
                .put("id", item.id)
                .put("finishedAt", item.finishedAt)
                .put("scope", item.scope)
                .put("checkerName", item.checkerName)
                .put("total", item.total)
            val wrongArr = JSONArray()
            item.wrong.take(500).forEach { wrongArr.put(it.toJson()) }
            obj.put("wrong", wrongArr)
            arr.put(obj)
        }
        root.put("records", arr)
        val tmp = File(storeFile.parentFile, "check_history.json.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (storeFile.exists()) storeFile.delete()
        tmp.renameTo(storeFile)
    }
}
