package com.example.vocabapp.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * 软件内置英文词库（来自 LDream-wordbook 1.2.3）。
 *
 * assets/default_dict.db 保存 8 本词书、14942 个词条（音标、精简释义、完整释义、例句）与音频偏移索引；
 * assets/default_audio.bin 顺序存放对应的 14942 段 MP3 发音，按需按偏移读取，不占用 Opt 内存。
 */
object BuiltInDictionary {
    private const val DB_ASSET = "default_dict.db"
    private const val AUDIO_ASSET = "default_audio.bin"
    private const val DB_VERSION = 1
    const val BUILTIN_ID_PREFIX = "builtin_"

    private val lock = Any()
    private var dbPath: String? = null
    private val audioBytesCache = ConcurrentHashMap<String, ByteArray>()

    /** 内置词书与词典索引的内存缓存：内容随 APP 版本固定，进程内只构建一次，避免重复全量扫描 SQLite */
    private val decksCache = AtomicReference<List<Deck>?>(null)
    private val infoCache = AtomicReference<Map<String, Pair<String?, Boolean>>?>(null)

    /** 将内置词库索引复制到私有目录（仅首次或 APP 版本升级时执行） */
    fun ensureReady(context: Context): String? = synchronized(lock) {
        // 词典内容只随 DB_VERSION 变化，避免每次 APP 升级都重复复制 4.2MB 数据库导致启动变慢
        val name = "default_dict_v${DB_VERSION}.db"
        val target = File(context.filesDir, name)
        if (target.exists() && target.length() > 0) {
            dbPath = target.absolutePath
            return@synchronized target.absolutePath
        }
        val tmp = File(context.filesDir, "$name.tmp")
        try {
            context.assets.open(DB_ASSET).use { input ->
                tmp.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
            }
            if (!tmp.renameTo(target)) {
                tmp.delete()
                return@synchronized null
            }
        } catch (e: Exception) {
            tmp.delete()
            return@synchronized null
        }
        context.filesDir.listFiles { f ->
            f.name.startsWith("default_dict_v") && f.name != name
        }?.forEach { runCatching { it.delete() } }
        dbPath = target.absolutePath
        target.absolutePath
    }

    private fun open(context: Context): SQLiteDatabase? {
        val path = dbPath ?: ensureReady(context) ?: return null
        return runCatching {
            SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY)
        }.getOrNull()
    }

    /** 加载全部内置词书，与用户词库统一为 Deck 列表 */
    fun loadDecks(context: Context): List<Deck> {
        decksCache.get()?.let { return it }
        val db = open(context) ?: return emptyList()
        val loaded = try {
            val books = mutableListOf<Triple<String, String, String>>()
            db.rawQuery("SELECT id, title, subtitle FROM books ORDER BY sort", null).use { c ->
                while (c.moveToNext()) {
                    books.add(Triple(c.getString(0), c.getString(1), c.getString(2)))
                }
            }
            val words = HashMap<String, Word>()
            db.rawQuery(
                "SELECT word, phonetic, meaning, full_meaning, example FROM words", null
            ).use { c ->
                while (c.moveToNext()) {
                    val key = c.getString(0)
                    val phonetic = c.getString(1)?.takeIf { it.isNotEmpty() }
                    val meaning = c.getString(2).orEmpty()
                    val full = c.getString(3)?.takeIf { it.isNotEmpty() && it != meaning }
                    val example = c.getString(4)?.takeIf { it.isNotEmpty() }
                    words[key] = Word(
                        word = key,
                        meaning = meaning,
                        example = example,
                        phonetic = phonetic,
                        fullMeaning = full,
                        hasAudio = true
                    )
                }
            }
            val audioWords = HashSet<String>()
            db.rawQuery("SELECT word FROM audio_index", null).use { c ->
                while (c.moveToNext()) audioWords.add(c.getString(0))
            }
            // 已确认 audio_index 覆盖全部词条；若个别词无音频则修正标记
            words.values.forEach { if (it.word !in audioWords) words[it.word] = it.copy(hasAudio = false) }

            val byBook = HashMap<String, MutableList<Word>>()
            db.rawQuery("SELECT book, word FROM book_words ORDER BY book, rank", null).use { c ->
                while (c.moveToNext()) {
                    val book = c.getString(0)
                    val w = words[c.getString(1)] ?: continue
                    byBook.getOrPut(book) { mutableListOf() }.add(w)
                }
            }
            books.mapNotNull { (id, title, subtitle) ->
                val list = byBook[id] ?: return@mapNotNull null
                Deck(
                    id = BUILTIN_ID_PREFIX + id,
                    name = title,
                    createdAt = 0L,
                    words = list,
                    isBuiltIn = true,
                    subtitle = subtitle
                )
            }
        } finally {
            db.close()
        }
        decksCache.compareAndSet(null, loaded)
        return decksCache.get() ?: loaded
    }

    private fun dictionaryInfo(context: Context): Map<String, Pair<String?, Boolean>>? {
        infoCache.get()?.let { return it }
        val db = open(context) ?: return null
        val info = try {
            val map = HashMap<String, Pair<String?, Boolean>>()
            db.rawQuery("SELECT word, phonetic FROM words", null).use { c ->
                while (c.moveToNext()) {
                    map[c.getString(0).lowercase()] = c.getString(1)?.takeIf { it.isNotEmpty() } to false
                }
            }
            db.rawQuery("SELECT word FROM audio_index", null).use { c ->
                while (c.moveToNext()) {
                    val key = c.getString(0).lowercase()
                    val old = map[key]
                    map[key] = (old?.first) to true
                }
            }
            map
        } finally {
            db.close()
        }
        infoCache.compareAndSet(null, info)
        return infoCache.get() ?: info
    }

    private fun enrichWords(
        words: List<Word>,
        info: Map<String, Pair<String?, Boolean>>
    ): List<Word> = words.map { w ->
        val extra = info[w.word.lowercase()]
        if (extra == null) w else w.copy(
            phonetic = w.phonetic ?: extra.first,
            hasAudio = w.hasAudio || extra.second
        )
    }

    /** 为任意词条列表补充内置词典中的音标与发音标记（不覆盖用户自带内容） */
    fun enrichWords(context: Context, words: List<Word>): List<Word> {
        if (words.isEmpty()) return words
        val info = dictionaryInfo(context) ?: return words
        return enrichWords(words, info)
    }

    /** 为自行上传的词库补充内置词典中的音标与发音标记（不覆盖用户自带内容） */
    fun enrich(context: Context, decks: List<Deck>): List<Deck> {
        if (decks.none { !it.isBuiltIn }) return decks
        val info = dictionaryInfo(context) ?: return decks
        return decks.map { deck ->
            if (deck.isBuiltIn) deck else deck.copy(words = enrichWords(deck.words, info))
        }
    }

    /** 查询某个单词的 MP3 发音字节（忽略大小写） */
    fun audioBytes(context: Context, word: String): ByteArray? {
        val key = word.trim()
        if (key.isEmpty()) return null
        audioBytesCache[key.lowercase()]?.let { return it }
        val db = open(context) ?: return null
        val range = try {
            db.rawQuery(
                "SELECT offset, length FROM audio_index WHERE word = ? COLLATE NOCASE LIMIT 1",
                arrayOf(key)
            ).use { c ->
                if (c.moveToNext()) c.getLong(0) to c.getInt(1) else null
            }
        } finally {
            db.close()
        } ?: return null
        val (offset, length) = range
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
        audioBytesCache[key.lowercase()] = bytes
        return bytes
    }
}
