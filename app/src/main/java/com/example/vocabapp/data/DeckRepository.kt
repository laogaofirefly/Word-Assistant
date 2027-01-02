package com.example.vocabapp.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

enum class DeckExportFormat(val key: String, val extension: String, val mime: String) {
    CSV("csv", "csv", "text/csv"),
    JSON("json", "json", "application/json"),
    TXT("txt", "txt", "text/plain");

    companion object {
        fun fromKey(key: String): DeckExportFormat =
            entries.firstOrNull { it.key == key } ?: JSON
    }
}

/** 本地词库持久化：以 JSON 文件保存在应用私有目录，后续可平滑替换为 Room/云端同步 */
class DeckRepository(private val context: Context) {
    private val storeFile: File get() = File(context.filesDir, "decks.json")
    private val writeLock = Mutex()
    val media = DeckMediaRepository(context)

    /** 用户词库 + 软件内置词库；内置词库只读，不写入 decks.json */
    suspend fun loadDecks(): List<Deck> = withContext(Dispatchers.IO) {
        loadDecksInternal() + BuiltInDictionary.loadDecks(context)
    }

    suspend fun importFile(uri: Uri, fallbackName: String = "我的词库"): ImportOutcome =
        withContext(Dispatchers.IO) {
            val displayName = queryDisplayName(uri) ?: fallbackName
            val deckName = displayName.substringBeforeLast('.').trim().ifBlank { fallbackName }
            val extension = displayName.substringAfterLast('.', "").lowercase()
            if (extension == "xls") {
                return@withContext ImportOutcome(errorMessage = "暂不支持旧版 .xls，请另存为 .xlsx 或 .csv 后导入")
            }
            if (extension == "apkg") {
                return@withContext ImportOutcome(errorMessage = "暂不支持 Anki .apkg 打包文件，请先在 Anki 中导出为 TSV / CSV / XML 后导入")
            }
            val bytes = try {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } catch (e: Exception) {
                null
            }
            if (bytes == null) {
                return@withContext ImportOutcome(errorMessage = "无法读取所选文件，请重新选择")
            }
            val parsed = if (extension == "xlsx") {
                XlsxParser.parse(bytes)
            } else {
                DeckParser.parse(displayName, decodeText(bytes))
            }
            saveParsed(deckName, parsed)
        }

    suspend fun importText(name: String, text: String): ImportOutcome =
        withContext(Dispatchers.IO) {
            saveParsed(name.trim().ifBlank { "未命名词库" }, DeckParser.parse("import.csv", text))
        }

    private suspend fun <T> writeLocked(action: suspend () -> T): T = withContext(Dispatchers.IO) {
        writeLock.withLock { action() }
    }

    /** 新建或整体替换一份用户词库（内置词库不可写），返回最新词库列表 */
    suspend fun saveDeck(deck: Deck): List<Deck> = writeLocked {
        if (deck.isBuiltIn || deck.id.startsWith(BuiltInDictionary.BUILTIN_ID_PREFIX)) {
            return@writeLocked loadDecks()
        }
        val cleaned = deck.copy(
            name = deck.name.trim().ifBlank { "未命名词库" },
            words = deck.words.filter { it.word.isNotBlank() }
        )
        val all = loadDecksInternal().toMutableList()
        val index = all.indexOfFirst { it.id == cleaned.id }
        if (index >= 0) all[index] = cleaned else all.add(0, cleaned)
        saveDecksInternal(all)
        all + BuiltInDictionary.loadDecks(context)
    }

    suspend fun renameDeck(id: String, name: String): List<Deck> = writeLocked {
        val trimmed = name.trim().take(60)
        if (trimmed.isBlank()) return@writeLocked loadDecks()
        val all = loadDecksInternal().map { if (it.id == id) it.copy(name = trimmed) else it }
        saveDecksInternal(all)
        all + BuiltInDictionary.loadDecks(context)
    }

    /** 导出词库文本；JSON 格式默认内嵌图片与音频，保证导出后可再导入完整还原 */
    suspend fun exportDeck(
        deck: Deck,
        format: DeckExportFormat,
        embedMedia: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        when (format) {
            DeckExportFormat.CSV -> buildString {
                append("word,meaning,example,phonetic,important\n")
                deck.words.forEach { w ->
                    listOf(
                        w.word, w.meaning, w.example.orEmpty(), w.phonetic.orEmpty(),
                        if (w.isImportant) "true" else "false"
                    ).joinToString(",") { csvField(it) }.let(::appendLine)
                }
            }

            DeckExportFormat.TXT -> buildString {
                append("# ${deck.name}\n")
                deck.words.forEach { w ->
                    appendLine(listOf(w.word, w.meaning, w.example).filterNotNull().joinToString(" - "))
                }
            }

            DeckExportFormat.JSON -> {
                val root = JSONObject()
                    .put("format", "vocabapp-deck-v1")
                    .put("name", deck.name)
                    .put("exportedAt", System.currentTimeMillis())
                val arr = JSONArray()
                deck.words.forEach { w ->
                    val jo = JSONObject()
                        .put("word", w.word)
                        .put("meaning", w.meaning)
                    w.example?.let { jo.put("example", it) }
                    w.phonetic?.let { jo.put("phonetic", it) }
                    w.fullMeaning?.let { jo.put("fullMeaning", it) }
                    if (w.isImportant) jo.put("important", true)
                    if (w.hasAudio) jo.put("hasAudio", true)
                    if (embedMedia) {
                        media.toDataUri(w.imagePath, true)?.let { jo.put("image", it) }
                        media.toDataUri(w.audioPath, false)?.let { jo.put("audio", it) }
                    } else {
                        w.imagePath?.let { jo.put("imagePath", it) }
                        w.audioPath?.let { jo.put("audioPath", it) }
                    }
                    arr.put(jo)
                }
                root.put("words", arr)
                root.toString(2)
            }
        }
    }

    private fun csvField(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return if (escaped.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"$escaped\""
        } else escaped
    }

    /** 优先按 UTF-8 解码，失败时回退 GBK；兼容 UTF-16 BOM */
    private fun decodeText(bytes: ByteArray): String {
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, Charsets.UTF_16LE).removePrefix("\uFEFF")
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, Charsets.UTF_16BE).removePrefix("\uFEFF")
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: Exception) {
            try {
                String(bytes, Charset.forName("GBK"))
            } catch (e2: Exception) {
                String(bytes, Charsets.UTF_8)
            }
        }
    }

    suspend fun deleteDeck(id: String): List<Deck> = writeLocked {
        if (id.startsWith(BuiltInDictionary.BUILTIN_ID_PREFIX)) {
            return@writeLocked loadDecks()
        }
        val next = loadDecksInternal().filterNot { it.id == id }
        saveDecksInternal(next)
        val result = next + BuiltInDictionary.loadDecks(context)
        media.cleanupOrphans(next, GroupRepository(context).load())
        result
    }

    private suspend fun saveParsed(name: String, parsed: ParseResult): ImportOutcome {
        parsed.errorMessage?.let { return ImportOutcome(errorMessage = it) }
        val restored = parsed.words.map { w ->
            w.copy(
                imagePath = media.materialize(w.imagePath, true),
                audioPath = media.materialize(w.audioPath, false)
            )
        }
        return writeLocked {
            val deck = Deck(name = name, words = restored)
            val all = loadDecksInternal().toMutableList()
            all.add(0, deck)
            saveDecksInternal(all)
            ImportOutcome(deck = deck, skippedCount = parsed.skippedLines.size)
        }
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
        decks.filter { !it.isBuiltIn }.forEach { deck ->
            val d = JSONObject()
                .put("id", deck.id)
                .put("name", deck.name)
                .put("createdAt", deck.createdAt)
            val words = JSONArray()
            deck.words.forEach { w ->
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
            val phonetic = w.optString("phonetic").takeIf { it.isNotEmpty() }
            val fullMeaning = w.optString("fullMeaning").takeIf { it.isNotEmpty() }
            val imagePath = w.optString("imagePath").takeIf { it.isNotEmpty() && File(it).exists() }
            val audioPath = w.optString("audioPath").takeIf { it.isNotEmpty() && File(it).exists() }
            Word(
                word = word,
                meaning = meaning,
                example = example,
                phonetic = phonetic,
                fullMeaning = fullMeaning,
                hasAudio = w.optBoolean("hasAudio", false),
                isImportant = w.optBoolean("isImportant", false),
                imagePath = imagePath,
                audioPath = audioPath
            )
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
