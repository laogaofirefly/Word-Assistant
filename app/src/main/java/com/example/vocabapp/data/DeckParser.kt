package com.example.vocabapp.data

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * 单词库解析器：支持 CSV / TXT / JSON。
 *
 * CSV / TXT 每行一条，推荐使用：
 *   word,meaning,example(可选)
 * 也支持 Tab、分号、竖线、中文逗号分隔，以及 "word: meaning"、"word - meaning" 形式。
 *
 * JSON 支持三种常见结构：
 *   1. [{"word":"apple","meaning":"苹果","example":"..."}]
 *   2. [["apple","苹果","例句"]]
 *   3. {"apple":"苹果"} 或 {"words":[...]}
 */
object DeckParser {

    private val wordKeys = listOf("word", "term", "vocab", "vocabulary", "english", "单词", "英文", "英语", "词")
    private val meaningKeys = listOf("meaning", "translation", "definition", "trans", "释义", "中文", "意思", "翻译", "解释")
    private val exampleKeys = listOf("example", "sentence", "例句", "例子", "示例")
    private val headerWordKeys = setOf("word", "words", "term", "vocab", "vocabulary", "english", "单词", "英文", "英语")
    private val singleSeparators = listOf("：", ":", " - ", "—", "=", "＝", " -")
    private val delimiters = charArrayOf('\t', '|', ';', '，', ',')

    fun parse(fileName: String, content: String): ParseResult {
        val clean = content.removePrefix("\uFEFF").trim()
        if (clean.isEmpty()) return ParseResult(errorMessage = "文件内容为空")
        return if (fileName.endsWith(".json", ignoreCase = true) || clean.startsWith("[") || clean.startsWith("{")) {
            parseJson(clean)
        } else {
            parseDelimited(clean)
        }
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
                                is JSONObject -> addIfValid(
                                    raw, skipped, key,
                                    firstString(value, meaningKeys) ?: "",
                                    firstString(value, exampleKeys), "词条"
                                )
                                else -> skipped.add("词条 $key 的值格式不支持")
                            }
                        }
                        finalize(raw, skipped)
                    }
                }
                else -> ParseResult(errorMessage = "JSON 顶层必须是数组或对象")
            }
        } catch (e: Exception) {
            ParseResult(errorMessage = "JSON 解析失败：${e.message ?: "格式错误"}")
        }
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
                is JSONObject -> addIfValid(
                    raw, skipped,
                    firstString(item, wordKeys) ?: "",
                    firstString(item, meaningKeys) ?: "",
                    firstString(item, exampleKeys),
                    label
                )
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

        lines.forEachIndexed { index, line ->
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return@forEachIndexed
            val label = "第 ${index + 1} 行"
            if (index == firstContentIndex && isHeader(line)) return@forEachIndexed

            val parts = splitRow(line)
            val word: String
            val meaning: String
            val example: String?
            if (parts.size >= 2) {
                word = parts[0].trim()
                meaning = parts[1].trim()
                example = parts.drop(2).joinToString(" ").trim().takeIf { it.isNotEmpty() }
            } else {
                val pair = splitSingleSeparator(line)
                if (pair == null) {
                    skipped.add("$label：无法识别，$line")
                    return@forEachIndexed
                }
                word = pair.first
                meaning = pair.second
                example = null
            }
            addIfValid(raw, skipped, word, meaning, example, label)
        }
        return finalize(raw, skipped)
    }

    private fun isHeader(line: String): Boolean {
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

    private fun addIfValid(
        raw: MutableList<Word>,
        skipped: MutableList<String>,
        word: String,
        meaning: String,
        example: String?,
        label: String
    ) {
        if (word.isEmpty() || meaning.isEmpty() || word.length > 120) {
            skipped.add("$label：缺少单词或释义")
            return
        }
        raw.add(Word(word, meaning, example?.takeIf { it.isNotEmpty() }))
    }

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
}
