package com.example.vocabapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * 软件内置英文词库（来自 LDream-wordbook 1.2.3，并合入 Recall 补充的四级/六级词汇）。
 *
 * 词条仍采用紧凑文本存储：
 * - assets/dict/meta.json：词书元数据；
 * - assets/dict/words.jsonl：每行一个词条数组
 *   [word, phonetic, meaning, fullMeaning, example, audioOffset, audioLength]，
 *   字段按位置存放、省略键名，并与词书索引分离避免跨词书重复存储；
 * - assets/dict/<book>.json：该书按顺序的词条索引。
 *
 * 单词发音保留随包内置的真人录音 assets/default_audio.bin（顺序存放的 MP3，按偏移读取）；
 * 仅补齐词表中新增、没有真人录音的词条，以及自建词库词条，才用系统 TextToSpeech 兜底朗读。
 */
object BuiltInDictionary {
    private const val ASSET_DIR = "dict"
    private const val AUDIO_ASSET = "default_audio.bin"
    const val BUILTIN_ID_PREFIX = "builtin_"

    private data class Parsed(
        val decks: List<Deck>,
        val info: Map<String, Pair<String?, Boolean>>,
        /** 单词小写 -> (offset shl 32) or length，仅包含随包内置的真人录音 */
        val audioIndex: Map<String, Long>
    )

    private val lock = Any()
    private val parsedCache = AtomicReference<Parsed?>(null)
    private val audioBytesCache = ConcurrentHashMap<String, ByteArray>()

    private fun ensureLoaded(context: Context): Parsed? {
        parsedCache.get()?.let { return it }
        synchronized(lock) {
            parsedCache.get()?.let { return it }
            val parsed = runCatching { parseDictionary(context) }.getOrNull() ?: return null
            parsedCache.set(parsed)
            return parsed
        }
    }

    /** 清理旧版本（v0.36 及以前）复制到私有目录的 SQLite 索引文件，释放约 4MB 空间 */
    private fun cleanupLegacyFiles(context: Context) {
        runCatching {
            context.filesDir.listFiles { f ->
                f.name.startsWith("default_dict_v") && f.name.endsWith(".db")
            }?.forEach { it.delete() }
        }
    }

    private fun JSONArray.textAt(index: Int): String {
        if (index >= length() || isNull(index)) return ""
        return optString(index, "")
    }

    private fun parseDictionary(context: Context): Parsed {
        cleanupLegacyFiles(context)
        val assets = context.assets
        val meta = assets.open("$ASSET_DIR/meta.json").bufferedReader(Charsets.UTF_8).use {
            JSONObject(it.readText())
        }
        val bookArray = meta.optJSONArray("books") ?: JSONArray()

        val words = ArrayList<Word>(16000)
        val info = HashMap<String, Pair<String?, Boolean>>(20000)
        val audioIndex = HashMap<String, Long>(16000)
        assets.open("$ASSET_DIR/words.jsonl").bufferedReader(Charsets.UTF_8).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) continue
                val arr = JSONArray(line)
                val word = arr.textAt(0).trim()
                if (word.isEmpty()) continue
                val phonetic = arr.textAt(1).takeIf { it.isNotEmpty() }
                val meaning = arr.textAt(2)
                val full = arr.textAt(3).takeIf { it.isNotEmpty() && it != meaning }
                val example = arr.textAt(4).takeIf { it.isNotEmpty() }
                val offset = arr.optLong(5, -1L)
                val length = arr.optLong(6, 0L)
                val key = word.lowercase(Locale.US)
                if (offset >= 0 && length > 0) {
                    audioIndex[key] = (offset shl 32) or (length and 0xFFFFFFFFL)
                }
                words.add(
                    Word(
                        word = word,
                        meaning = meaning,
                        example = example,
                        phonetic = phonetic,
                        fullMeaning = full,
                        hasAudio = true
                    )
                )
                info[key] = phonetic to true
            }
        }

        val decks = ArrayList<Deck>(bookArray.length())
        for (i in 0 until bookArray.length()) {
            val book = bookArray.optJSONObject(i) ?: continue
            val id = book.optString("id")
            val title = book.optString("title")
            val subtitle = book.optString("subtitle")
            if (id.isEmpty() || title.isEmpty()) continue
            val order = assets.open("$ASSET_DIR/$id.json").bufferedReader(Charsets.UTF_8).use {
                JSONArray(it.readText())
            }
            val list = ArrayList<Word>(order.length())
            for (j in 0 until order.length()) {
                val index = order.optInt(j, -1)
                if (index in words.indices) list.add(words[index])
            }
            if (list.isNotEmpty()) {
                decks.add(
                    Deck(
                        id = BUILTIN_ID_PREFIX + id,
                        name = title,
                        createdAt = 0L,
                        words = list,
                        isBuiltIn = true,
                        subtitle = subtitle
                    )
                )
            }
        }
        return Parsed(decks, info, audioIndex)
    }

    /** 加载全部内置词书，与用户词库统一为 Deck 列表 */
    fun loadDecks(context: Context): List<Deck> = ensureLoaded(context)?.decks ?: emptyList()

    private fun dictionaryInfo(context: Context): Map<String, Pair<String?, Boolean>>? =
        ensureLoaded(context)?.info

    /** 单词是否配有随包内置的真人录音（false 表示只能走系统 TTS 合成） */
    fun hasRecordedAudio(context: Context, word: String): Boolean {
        val key = word.trim().lowercase(Locale.US)
        if (key.isEmpty()) return false
        return ensureLoaded(context)?.audioIndex?.containsKey(key) == true
    }

    /** 查询某个单词的内置真人录音 MP3 字节（忽略大小写），无录音返回 null */
    fun audioBytes(context: Context, word: String): ByteArray? {
        val key = word.trim()
        if (key.isEmpty()) return null
        val lower = key.lowercase(Locale.US)
        audioBytesCache[lower]?.let { return it }
        val packed = ensureLoaded(context)?.audioIndex?.get(lower) ?: return null
        val offset = packed ushr 32
        val length = (packed and 0xFFFFFFFFL).toInt()
        if (length <= 0) return null
        val bytes = try {
            context.assets.openFd(AUDIO_ASSET).use { afd ->
                FileInputStream(afd.fileDescriptor).use { fis ->
                    val channel = fis.channel
                    channel.position(afd.startOffset + offset)
                    val buffer = ByteBuffer.allocate(length)
                    while (buffer.hasRemaining()) {
                        if (channel.read(buffer) < 0) break
                    }
                    if (buffer.hasRemaining()) null else buffer.array()
                }
            }
        } catch (e: Exception) {
            null
        } ?: return null
        if (audioBytesCache.size > 300) audioBytesCache.clear()
        audioBytesCache[lower] = bytes
        return bytes
    }

    /** 为任意词条列表补充内置词典中的音标与发音标记（不覆盖用户自带内容） */
    fun enrichWords(context: Context, words: List<Word>): List<Word> {
        if (words.isEmpty()) return words
        val info = dictionaryInfo(context) ?: return words
        return words.map { w ->
            val extra = info[w.word.trim().lowercase(Locale.US)]
            if (extra == null) w else w.copy(
                phonetic = w.phonetic ?: extra.first,
                hasAudio = w.hasAudio || extra.second
            )
        }
    }

    /** 为自行上传的词库补充内置词典中的音标与发音标记（不覆盖用户自带内容） */
    fun enrich(context: Context, decks: List<Deck>): List<Deck> {
        if (decks.none { !it.isBuiltIn }) return decks
        val info = dictionaryInfo(context) ?: return decks
        return decks.map { deck ->
            if (deck.isBuiltIn) deck else deck.copy(
                words = deck.words.map { w ->
                    val extra = info[w.word.trim().lowercase(Locale.US)]
                    if (extra == null) w else w.copy(
                        phonetic = w.phonetic ?: extra.first,
                        hasAudio = w.hasAudio || extra.second
                    )
                }
            )
        }
    }
}
