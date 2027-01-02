package com.example.vocabapp.data

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * 单词库解析器：支持 CSV / TSV / TXT / Markdown 表格 / HTML 表格 / XML / JSON（含 JSONL）。
 *
 * 文本类每行一条，推荐使用 word,meaning,example(可选)，
 * 也支持 Tab、分号、竖线、中文逗号分隔，以及 "word: meaning"、"word - meaning" 形式。
 *
 * JSON 支持：[{"word":"apple","meaning":"苹果","example":"..."}]、[["apple","苹果"]]、{"apple":"苹果"}、{"words":[...]}
 * JSONL 支持：每行一个 {"word":"...","meaning":"..."} 对象
 * XLSX 解析见 XlsxParser。
 */
object DeckParser {

    private val wordKeys = listOf("word", "term", "vocab", "vocabulary", "english", "单词", "英文", "英语", "词")
    private val meaningKeys = listOf("meaning", "translation", "definition", "trans", "释义", "中文", "意思", "翻译", "解释")
    private val exampleKeys = listOf("example", "sentence", "例句", "例子", "示例")
    private val phoneticKeys = listOf("phonetic", "phonetics", "reading", "ipa", "pronunciation", "音标", "读音")
    private val importantKeys = listOf("important", "importantword", "重点", "星标", "star", "favorite")
    private val imageKeys = listOf("image", "imagepath", "图片", "配图", "pic")
    private val audioKeys = listOf("audio", "audiopath", "音频", "发音文件", "sound")
    private val headerWordKeys = setOf("word", "words", "term", "vocab", "vocabulary", "english", "单词", "英文", "英语")
    private val headerPhoneticKeys = setOf("phonetic", "phonetics", "reading", "ipa", "pronunciation", "音标", "读音")
    private val singleSeparators = listOf("：", ":", " - ", "—", "=", "＝", " -")
    private val delimiters = charArrayOf('\t', '|', ';', '，', ',')

    fun parse(fileName: String, content: String): ParseResult {
        val clean = content.removePrefix("\uFEFF").trim()
        if (clean.isEmpty()) return ParseResult(errorMessage = "文件内容为空")
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            ext == "json" || ext == "jsonl" || ext == "ndjson" ||
                clean.startsWith("[") || clean.startsWith("{") -> parseJson(clean)
            ext == "html" || ext == "htm" || isHtmlTable(clean) -> parseHtml(clean)
            ext == "xml" || clean.startsWith("<?xml") || isXmlContent(clean) -> parseXml(clean)
            ext == "md" || ext == "markdown" || isMarkdownTable(clean) -> parseMarkdown(clean)
            else -> parseDelimited(clean)
        }
    }

    private fun isHtmlTable(text: String): Boolean =
        text.contains("<tr", ignoreCase = true) && text.contains("<t", ignoreCase = true)

    private fun isXmlContent(text: String): Boolean =
        text.startsWith("<") && text.contains("</") && !text.contains("<tr", ignoreCase = true)

    private fun isMarkdownTable(text: String): Boolean =
        text.lineSequence().any { line ->
            val t = line.trim()
            t.startsWith("|") && t.endsWith("|") && Regex("""^\|[\s:|-]*-{2,}[\s:|-]*\|$""").matches(t)
        }

    private fun parseJson(text: String): ParseResult {
        val skipped = mutableListOf<String>()
        val raw = mutableListOf<Word>()
        return try {
            when (val root = JSONTokener(text).nextValue()) {
                is JSONArray -> collectJsonArray(root, skipped, raw)
                is JSONObject -> {
                    val array = findWordsArray(root)
                    if (array != null) {
                        collectJsonArray(array, skipped, raw)
                    } else {
                        // 扁平键值对象：{"apple": "苹果"}
                        val keys = root.keys()
                        while (keys.hasNext()) {
                            val key = keys.next().trim()
                            when (val value = root.get(key)) {
                                is String -> addIfValid(raw, skipped, key, value.trim(), null, "词条")
                                is JSONObject -> {
                                    val (important, image, audio) = extrasOf(value)
                                    addIfValid(
                                        raw, skipped, key,
                                        firstString(value, meaningKeys) ?: "",
                                        firstString(value, exampleKeys), "词条",
                                        firstString(value, phoneticKeys),
                                        important, image, audio
                                    )
                                }
                                else -> skipped.add("词条 $key 的值格式不支持")
                            }
                        }
                        finalize(raw, skipped)
                    }
                }
                else -> ParseResult(errorMessage = "JSON 顶层必须是数组或对象")
            }
        } catch (e: Exception) {
            parseJsonLines(text) ?: ParseResult(errorMessage = "JSON 解析失败：${e.message ?: "格式错误"}")
        }
    }

    /** 兼容 JSONL / NDJSON：每行一个 {"word":...,"meaning":...} 对象 */
    private fun parseJsonLines(text: String): ParseResult? {
        val lines = text.lineSequence().map { it.trim() }
            .filter { it.startsWith("{") || it.startsWith("[") }.toList()
        if (lines.size < 2) return null
        val skipped = mutableListOf<String>()
        val raw = mutableListOf<Word>()
        lines.forEachIndexed { idx, line ->
            val label = "第 ${idx + 1} 行"
            try {
                when (val item = JSONTokener(line).nextValue()) {
                    is JSONObject -> {
                        val (important, image, audio) = extrasOf(item)
                        addIfValid(
                            raw, skipped,
                            firstString(item, wordKeys) ?: "",
                            firstString(item, meaningKeys) ?: "",
                            firstString(item, exampleKeys), label,
                            firstString(item, phoneticKeys),
                            important, image, audio
                        )
                    }
                    is JSONArray -> if (item.length() >= 2) {
                        addIfValid(raw, skipped, item.optString(0), item.optString(1),
                            item.optString(2).takeIf { it.isNotEmpty() }, label)
                    } else skipped.add("$label：数组至少需要两项")
                    else -> skipped.add("$label：格式不支持")
                }
            } catch (inner: Exception) {
                skipped.add("$label：JSON 格式错误")
            }
        }
        return if (raw.isEmpty()) null else finalize(raw, skipped)
    }

    private fun findWordsArray(obj: JSONObject): JSONArray? {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val lower = key.lowercase()
            if (listOf("word", "words", "items", "data", "list", "entries", "单词", "词库", "词汇").any { lower.contains(it) }) {
                val value = obj.opt(key)
                if (value is JSONArray) return value
            }
        }
        return null
    }

    private fun collectJsonArray(array: JSONArray, skipped: MutableList<String>, raw: MutableList<Word>): ParseResult {
        for (i in 0 until array.length()) {
            val label = "第 ${i + 1} 条"
            when (val item = array.get(i)) {
                is JSONObject -> {
                    val (important, image, audio) = extrasOf(item)
                    addIfValid(
                        raw, skipped,
                        firstString(item, wordKeys) ?: "",
                        firstString(item, meaningKeys) ?: "",
                        firstString(item, exampleKeys),
                        label,
                        firstString(item, phoneticKeys),
                        important, image, audio
                    )
                }
                is JSONArray -> {
                    if (item.length() >= 2) {
                        val example = if (item.length() >= 3 && !item.isNull(2)) {
                            item.optString(2).trim().takeIf { it.isNotEmpty() }
                        } else null
                        addIfValid(
                            raw, skipped,
                            item.optString(0).trim(),
                            item.optString(1).trim(),
                            example,
                            label
                        )
                    } else {
                        skipped.add("$label：数组至少需要 [单词, 释义] 两项")
                    }
                }
                else -> skipped.add("$label：格式不支持")
            }
        }
        return finalize(raw, skipped)
    }

    private fun firstString(obj: JSONObject, candidateKeys: List<String>): String? {
        val keys = obj.keys()
        // 第一轮：忽略大小写精确匹配
        while (keys.hasNext()) {
            val key = keys.next()
            if (candidateKeys.any { it.equals(key.trim(), ignoreCase = true) }) {
                val value = obj.opt(key)
                if (value is String && value.trim().isNotEmpty()) return value.trim()
            }
        }
        // 第二轮：包含匹配（兼容 word_cn、中文释义 等自定义列名）
        val allKeys = obj.keys()
        while (allKeys.hasNext()) {
            val key = allKeys.next()
            if (candidateKeys.any { key.trim().lowercase().contains(it.lowercase()) }) {
                val value = obj.opt(key)
                if (value is String && value.trim().isNotEmpty()) return value.trim()
            }
        }
        return null
    }

    private fun parseDelimited(text: String): ParseResult {
        val lines = text.lineSequence().map { it.trim() }.toList()
        val firstContentIndex = lines.indexOfFirst { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("//") }
        val skipped = mutableListOf<String>()
        val raw = mutableListOf<Word>()

        var headerCols: Map<String, Int>? = null
        lines.forEachIndexed { index, line ->
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return@forEachIndexed
            val label = "第 ${index + 1} 行"
            if (index == firstContentIndex && isHeader(line)) {
                headerCols = splitRow(line).mapIndexed { i, h -> h.trim().lowercase() to i }.toMap()
                return@forEachIndexed
            }

            val parts = splitRow(line)
            val cols = headerCols
            val word: String
            val meaning: String
            val example: String?
            val phonetic: String?
            val important: Boolean
            if (cols != null) {
                val wi = findColumn(cols, headerWordKeys) ?: 0
                val mi = findColumn(cols, meaningKeys) ?: 1
                val pi = findColumn(cols, phoneticKeys)
                val ei = findColumn(cols, exampleKeys)
                val ii = findColumn(cols, importantKeys)
                word = parts.getOrNull(wi).orEmpty().trim()
                meaning = parts.getOrNull(mi).orEmpty().trim()
                phonetic = pi?.let { parts.getOrNull(it)?.trim() }
                example = ei?.let { parts.getOrNull(it)?.trim() }
                important = ii?.let { parts.getOrNull(it)?.let(::isTruthy) } ?: false
            } else if (parts.size >= 2) {
                word = parts[0].trim()
                meaning = parts[1].trim()
                important = parts.getOrNull(4)?.let(::isTruthy) ?: false
                example = parts.drop(2).let { if (important) it.take(2) else it }
                    .joinToString(" ").trim().takeIf { it.isNotEmpty() }
                phonetic = null
            } else {
                val pair = splitSingleSeparator(line)
                if (pair == null) {
                    skipped.add("$label：无法识别，$line")
                    return@forEachIndexed
                }
                word = pair.first
                meaning = pair.second
                example = null
                phonetic = null
                important = false
            }
            addIfValid(raw, skipped, word, meaning, example, label, phonetic, important)
        }
        return finalize(raw, skipped)
    }

    private fun findColumn(cols: Map<String, Int>, keys: Collection<String>): Int? =
        cols.entries.firstOrNull { (name, _) ->
            keys.any { key -> name == key || name.contains(key) }
        }?.value

    internal fun looksLikeHeader(cells: List<String>): Boolean = isHeader(cells.joinToString(","))

    internal fun addRow(
        cells: List<String>,
        raw: MutableList<Word>,
        skipped: MutableList<String>,
        label: String
    ) {
        val word = cells.getOrNull(0).orEmpty().trim()
        val meaning = cells.getOrNull(1).orEmpty().trim()
        val example = cells.drop(2).joinToString(" ").trim().takeIf { it.isNotEmpty() }
        addIfValid(raw, skipped, word, meaning, example, label)
    }

    internal fun finalizeParse(raw: List<Word>, skipped: List<String>): ParseResult = finalize(raw, skipped)

    internal fun isHeader(line: String): Boolean {
        val parts = splitRow(line)
        if (parts.size < 2) return false
        val first = parts[0].trim().lowercase()
        val second = parts[1].trim().lowercase()
        return first in headerWordKeys ||
            (first.contains("单词") && (second.contains("释义") || second.contains("意思") || second.contains("中文")))
    }

    /** 按行内第一个出现的分隔符切分，支持英文双引号包裹的字段 */
    private fun splitRow(line: String): List<String> {
        val delimiter = delimiters.firstOrNull { line.contains(it) } ?: return listOf(line)
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    current.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (c == delimiter && !inQuotes) {
                result.add(current.toString().trim())
                current.clear()
            } else {
                current.append(c)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    private fun splitSingleSeparator(line: String): Pair<String, String>? {
        for (sep in singleSeparators) {
            val idx = line.indexOf(sep)
            if (idx > 0 && idx + sep.length < line.length) {
                return line.substring(0, idx).trim() to line.substring(idx + sep.length).trim()
            }
        }
        return null
    }

    internal fun addIfValid(
        raw: MutableList<Word>,
        skipped: MutableList<String>,
        word: String,
        meaning: String,
        example: String?,
        label: String,
        phonetic: String? = null,
        isImportant: Boolean = false,
        imagePath: String? = null,
        audioPath: String? = null
    ) {
        if (word.isEmpty() || meaning.isEmpty() || word.length > 120) {
            skipped.add("$label：缺少单词或释义")
            return
        }
        raw.add(
            Word(
                word = word,
                meaning = meaning,
                example = example?.takeIf { it.isNotEmpty() },
                phonetic = phonetic?.trim()?.takeIf { it.isNotEmpty() },
                isImportant = isImportant,
                imagePath = imagePath?.trim()?.takeIf { it.isNotEmpty() },
                audioPath = audioPath?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
    }

    /** 从 JSON 对象中读取扩展字段（重点、图片、音频） */
    private fun extrasOf(obj: JSONObject): Triple<Boolean, String?, String?> {
        val important = firstString(obj, importantKeys)?.let(::isTruthy) ?: false
        val image = firstString(obj, imageKeys)
        val audio = firstString(obj, audioKeys)
        return Triple(important, image, audio)
    }

    private fun isTruthy(value: String): Boolean =
        value.lowercase() in setOf("true", "1", "yes", "y", "是", "★", "重点", "important")

    /** 按单词（忽略大小写）去重，保持原有顺序 */
    private fun finalize(raw: List<Word>, skipped: List<String>): ParseResult {
        val deduped = LinkedHashMap<String, Word>()
        raw.forEach { deduped.putIfAbsent(it.word.lowercase(), it) }
        val words = deduped.values.toList()
        return ParseResult(
            words = words,
            skippedLines = skipped,
            errorMessage = if (words.isEmpty()) "没有解析到有效单词，请检查文件内容与格式" else null
        )
    }

    /** Markdown 表格：| word | meaning | example | */
    private fun parseMarkdown(text: String): ParseResult {
        val skipped = mutableListOf<String>()
        val raw = mutableListOf<Word>()
        var headerSkipped = false
        text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { index, line ->
            if (!line.startsWith("|")) {
                skipped.add("第 ${index + 1} 行：不是表格行")
                return@forEachIndexed
            }
            val cells = line.trim('|').split('|').map { it.trim() }
            if (cells.all { it.isEmpty() || Regex("""^:?-{2,}:?$""").matches(it) }) return@forEachIndexed
            if (!headerSkipped) {
                headerSkipped = true
                if (isHeader(cells.joinToString(","))) return@forEachIndexed
            }
            addIfValid(
                raw, skipped,
                cells.getOrNull(0).orEmpty(),
                cells.getOrNull(1).orEmpty(),
                cells.getOrNull(2)?.takeIf { it.isNotEmpty() },
                "第 ${index + 1} 行"
            )
        }
        return finalize(raw, skipped)
    }

    /** HTML 表格：<tr><td>word</td><td>meaning</td></tr> */
    private fun parseHtml(text: String): ParseResult {
        val skipped = mutableListOf<String>()
        val raw = mutableListOf<Word>()
        val rowRegex = Regex("""(?is)<tr[^>]*>(.*?)</tr>""")
        val cellRegex = Regex("""(?is)<t[dh][^>]*>(.*?)</t[dh]>""")
        val rows = rowRegex.findAll(text).toList()
        rows.forEachIndexed { index, match ->
            val cells = cellRegex.findAll(match.groupValues[1])
                .map { unescapeHtml(it.groupValues[1].replace(Regex("""(?s)<[^>]+>"""), "").trim()) }
                .toList()
            if (cells.size < 2) {
                skipped.add("第 ${index + 1} 行：单元格不足")
                return@forEachIndexed
            }
            if (index == 0 && (match.groupValues[1].contains("<th", ignoreCase = true) ||
                    isHeader(cells.joinToString(",")))) return@forEachIndexed
            addIfValid(raw, skipped, cells[0], cells[1], cells.getOrNull(2)?.takeIf { it.isNotEmpty() }, "第 ${index + 1} 行")
        }
        return finalize(raw, skipped)
    }

    private fun unescapeHtml(value: String): String = value
        .replace("&nbsp;", " ").replace("&amp;", "&")
        .replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'")

    /** 通用 XML：支持 <item word="..." meaning="..."/> 与 <item><word>..</word><meaning>..</meaning></item> */
    private fun parseXml(text: String): ParseResult {
        val skipped = mutableListOf<String>()
        val raw = mutableListOf<Word>()
        return try {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(text.reader())
            var pendingWord: String? = null
            var pendingMeaning: String? = null
            var pendingExample: String? = null
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.lowercase()
                        val attrWord = attributeValue(parser, wordKeys)
                        val attrMeaning = attributeValue(parser, meaningKeys)
                        if (attrWord != null && attrMeaning != null) {
                            addIfValid(
                                raw, skipped, attrWord, attrMeaning,
                                attributeValue(parser, exampleKeys), "第 ${raw.size + 1} 条"
                            )
                        }
                        // 扁平结构下，遇到新词条字段时先结算上一对
                        val prevWord = pendingWord
                        val prevMeaning = pendingMeaning
                        if (prevWord != null && prevMeaning != null &&
                            (tag in wordKeys || tag in meaningKeys)
                        ) {
                            addIfValid(raw, skipped, prevWord, prevMeaning, pendingExample, "第 ${raw.size + 1} 条")
                            pendingWord = null
                            pendingMeaning = null
                            pendingExample = null
                        }
                        val fieldText = safeNextText(parser)
                        when {
                            isFieldTag(tag, wordKeys) -> pendingWord = fieldText?.trim()
                            isFieldTag(tag, meaningKeys) -> pendingMeaning = fieldText?.trim()
                            isFieldTag(tag, exampleKeys) -> pendingExample = fieldText?.trim()
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val w = pendingWord
                        val m = pendingMeaning
                        if (w != null && m != null) {
                            addIfValid(raw, skipped, w, m, pendingExample, "第 ${raw.size + 1} 条")
                            pendingWord = null
                            pendingMeaning = null
                            pendingExample = null
                        }
                    }
                }
                event = parser.next()
            }
            finalize(raw, skipped)
        } catch (e: Exception) {
            ParseResult(errorMessage = "XML 解析失败：${e.message ?: "格式错误"}")
        }
    }

    private val xmlWordTags = setOf("word", "term", "vocab", "vocabulary", "english", "en", "单词", "英文")
    private val xmlMeaningTags = setOf("meaning", "translation", "definition", "trans", "def", "zh", "cn", "chinese", "释义", "中文", "意思")
    private val xmlExampleTags = setOf("example", "sentence", "例句", "示例")

    private fun isFieldTag(tag: String, candidateKeys: List<String>): Boolean = when (candidateKeys) {
        wordKeys -> tag in xmlWordTags
        meaningKeys -> tag in xmlMeaningTags
        else -> tag in xmlExampleTags
    }

    private fun safeNextText(parser: XmlPullParser): String? = try {
        parser.nextText()
    } catch (e: Exception) {
        null
    }

    private fun attributeValue(parser: XmlPullParser, candidateKeys: List<String>): String? {
        for (i in 0 until parser.attributeCount) {
            val name = parser.getAttributeName(i).lowercase()
            if (candidateKeys.any { name == it || name.contains(it) }) {
                return parser.getAttributeValue(i)?.trim()?.takeIf { it.isNotEmpty() }
            }
        }
        return null
    }
}
