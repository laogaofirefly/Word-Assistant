package com.example.vocabapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** 小组虚拟词库前缀：小组的熟练度与复习排期按此前缀隔离，互不干扰 */
const val GROUP_DECK_PREFIX = "group::"

fun groupDeckId(groupId: String): String = GROUP_DECK_PREFIX + groupId

/** 一个可独立记忆与自测的单词小组 */
data class WordGroup(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val words: List<Word> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
) {
    /** 以独立虚拟词库参与背诵、自测与艾宾浩斯排期，干扰项与进度均限定在本组内 */
    fun asDeck(): Deck = Deck(
        id = groupDeckId(id),
        name = "小组 · $name",
        createdAt = createdAt,
        words = words
    )
}

/** 小组持久化：以 JSON 保存在应用私有目录 */
class GroupRepository(private val context: Context) {
    private val storeFile: File get() = File(context.filesDir, "groups.json")

    suspend fun load(): List<WordGroup> = withContext(Dispatchers.IO) {
        if (!storeFile.exists()) return@withContext emptyList()
        try {
            val root = JSONObject(storeFile.readText(Charsets.UTF_8))
            val arr = root.optJSONArray("groups") ?: return@withContext emptyList()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseGroup) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun save(groups: List<WordGroup>) = withContext(Dispatchers.IO) {
        val root = JSONObject()
        val arr = JSONArray()
        groups.forEach { group ->
            val g = JSONObject()
                .put("id", group.id)
                .put("name", group.name)
                .put("createdAt", group.createdAt)
            val words = JSONArray()
            group.words.forEach { w ->
                val jo = JSONObject().put("word", w.word).put("meaning", w.meaning)
                if (w.example != null) jo.put("example", w.example)
                if (w.phonetic != null) jo.put("phonetic", w.phonetic)
                if (w.fullMeaning != null) jo.put("fullMeaning", w.fullMeaning)
                if (w.hasAudio) jo.put("hasAudio", true)
                if (w.isImportant) jo.put("isImportant", true)
                if (w.imagePath != null) jo.put("imagePath", w.imagePath)
                if (w.audioPath != null) jo.put("audioPath", w.audioPath)
                words.put(jo)
            }
            g.put("words", words)
            arr.put(g)
        }
        root.put("groups", arr)
        val tmp = File(storeFile.parentFile, "groups.json.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (storeFile.exists()) storeFile.delete()
        tmp.renameTo(storeFile)
    }

    private fun parseGroup(obj: JSONObject): WordGroup? {
        val id = obj.optString("id").ifBlank { return null }
        val name = obj.optString("name").ifBlank { return null }
        val arr = obj.optJSONArray("words") ?: JSONArray()
        val words = (0 until arr.length()).mapNotNull { i ->
            val w = arr.optJSONObject(i) ?: return@mapNotNull null
            val word = w.optString("word").ifBlank { return@mapNotNull null }
            Word(
                word = word,
                meaning = w.optString("meaning"),
                example = w.optString("example").takeIf { it.isNotEmpty() },
                phonetic = w.optString("phonetic").takeIf { it.isNotEmpty() },
                fullMeaning = w.optString("fullMeaning").takeIf { it.isNotEmpty() },
                hasAudio = w.optBoolean("hasAudio", false),
                isImportant = w.optBoolean("isImportant", false),
                imagePath = w.optString("imagePath").takeIf { it.isNotEmpty() && File(it).exists() },
                audioPath = w.optString("audioPath").takeIf { it.isNotEmpty() && File(it).exists() }
            )
        }
        return WordGroup(
            id = id,
            name = name,
            words = words,
            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
        )
    }
}
