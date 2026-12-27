package com.example.vocabapp.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 本地词库持久化：以 JSON 文件保存在应用私有目录，后续可平滑替换为 Room/云端同步 */
class DeckRepository(private val context: Context) {
    private val storeFile: File get() = File(context.filesDir, "decks.json")

    suspend fun loadDecks(): List<Deck> = withContext(Dispatchers.IO) { loadDecksInternal() }

    suspend fun importFile(uri: Uri, fallbackName: String = "我的词库"): ImportOutcome =
        withContext(Dispatchers.IO) {
            val text = try {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            } catch (e: Exception) {
                null
            }
            if (text == null) {
                return@withContext ImportOutcome(errorMessage = "无法读取所选文件，请重新选择")
            }
            val displayName = queryDisplayName(uri) ?: fallbackName
            val deckName = displayName.substringBeforeLast('.').trim().ifBlank { fallbackName }
            val extension = displayName.substringAfterLast('.', "")
            doImport(deckName, text, extension)
        }

    suspend fun importText(name: String, text: String): ImportOutcome =
        withContext(Dispatchers.IO) {
            doImport(name.trim().ifBlank { "未命名词库" }, text, "csv")
        }

    suspend fun deleteDeck(id: String): List<Deck> = withContext(Dispatchers.IO) {
        val next = loadDecksInternal().filterNot { it.id == id }
        saveDecksInternal(next)
        next
    }

    private fun doImport(name: String, text: String, extension: String): ImportOutcome {
        val parsed = DeckParser.parse(extension, text)
        parsed.errorMessage?.let { return ImportOutcome(errorMessage = it) }
        val deck = Deck(name = name, words = parsed.words)
        val all = loadDecksInternal().toMutableList()
        all.add(0, deck)
        saveDecksInternal(all)
        return ImportOutcome(deck = deck, skippedCount = parsed.skippedLines.size)
    }

    private fun loadDecksInternal(): List<Deck> {
        if (!storeFile.exists()) return emptyList()
        return try {
            val root = JSONObject(storeFile.readText(Charsets.UTF_8))
            val arr = root.optJSONArray("decks") ?: return emptyList()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseDeck) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveDecksInternal(decks: List<Deck>) {
        val root = JSONObject()
        val arr = JSONArray()
        decks.forEach { deck ->
            val d = JSONObject()
                .put("id", deck.id)
                .put("name", deck.name)
                .put("createdAt", deck.createdAt)
            val words = JSONArray()
            deck.words.forEach { w ->
                val jo = JSONObject().put("word", w.word).put("meaning", w.meaning)
                if (w.example != null) jo.put("example", w.example)
                words.put(jo)
            }
            d.put("words", words)
            arr.put(d)
        }
        root.put("decks", arr)
        val tmp = File(storeFile.parentFile, "decks.json.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (storeFile.exists()) storeFile.delete()
        tmp.renameTo(storeFile)
    }

    private fun parseDeck(obj: JSONObject): Deck? {
        val name = obj.optString("name").ifBlank { return null }
        val wordsArr = obj.optJSONArray("words") ?: JSONArray()
        val words = (0 until wordsArr.length()).mapNotNull { i ->
            val w = wordsArr.optJSONObject(i) ?: return@mapNotNull null
            val word = w.optString("word").ifBlank { return@mapNotNull null }
            val meaning = w.optString("meaning")
            val example = w.optString("example").takeIf { it.isNotEmpty() }
            Word(word, meaning, example)
        }
        return Deck(
            id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
            name = name,
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            words = words
        )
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
