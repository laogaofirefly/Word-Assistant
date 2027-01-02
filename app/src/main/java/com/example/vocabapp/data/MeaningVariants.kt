package com.example.vocabapp.data

import kotlin.random.Random

/**
 * 多义项释义的拆分与随机展示。
 *
 * 内置词库中不少单词的释义由多个义项组成，例如：
 * `vt. 放弃, 抛弃, 遗弃, 使屈从 等`、`n. 高手；能手 v. 轻松取得好成绩（非正式）`。
 * 自测时如果总是整段展示，既难读也容易产生记忆锚点；这里把释义拆成独立义项，
 * 每次抽题随机取其中一个，让同一个多义词在不同轮次考到不同意思。
 *
 * 拆分规则：
 * 1. 按 `；` `;`、`，` `,`、`、` 切分，括号内的分隔符不切；
 * 2. 段中出现词性标记（如 `n.` `v.` `adj.`）时单独成段；
 * 3. 无词性的义项继承前一个词性，保持格式统一；
 * 4. 去掉尾部口语化的「 等」，去重后返回；只有 1 个义项时保留原释义。
 */
object MeaningVariants {
    private val POS_TAGS = listOf(
        "adj.", "adv.", "abbr.", "prep.", "pron.", "conj.", "aux.", "num.", "art.", "int.",
        "vt.", "vi.", "pl.", "n.", "v.", "a."
    ).sortedByDescending { it.length }

    private val POS_PREFIX = Regex(
        "^((?:(?:n|v|vt|vi|adj|a|adv|prep|pron|conj|num|pl|art|int|aux|abbr)\\.(?:\\s*[&/]\\s*(?:n|v|vt|vi|adj|a|adv|prep|pron|conj|num|pl|art|int|aux|abbr)\\.)?\\s*)+)"
    )
    private val OPEN_BRACKETS = setOf('(', '（', '[', '【')
    private val CLOSE_BRACKETS = setOf(')', '）', ']', '】')

    private data class Part(val pos: String?, val body: String)

    /** 把释义拆成独立义项；只有一个义项时返回原释义的单元素列表 */
    fun split(meaning: String): List<String> {
        val raw = meaning
            .replace("\\r", " ").replace("\\n", " ")
            .replace('\r', ' ').replace('\n', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        if (raw.isEmpty()) return emptyList()

        val parts = splitChunks(raw).mapNotNull { chunk ->
            // 个别词条词性标签残缺（如 ". 令人憎恨的"），去掉孤立的前导点
            val trimmed = trimEdges(chunk).let { if (it.startsWith(". ")) it.removePrefix(". ").trim() else it }
            if (trimmed.isEmpty()) return@mapNotNull null
            val match = POS_PREFIX.find(trimmed)
            val pos: String?
            var body = trimmed
            if (match != null) {
                pos = match.groupValues[1].trim()
                body = trimmed.removeRange(match.range).trim()
            } else {
                pos = null
            }
            val cleaned = trimEdges(body)
            if (cleaned.isEmpty()) null else Part(pos, cleaned)
        }
        if (parts.isEmpty()) return listOf(raw)

        var lastPos: String? = null
        val result = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (part in parts) {
            if (part.pos != null) lastPos = part.pos
            val pos = part.pos ?: lastPos
            val text = if (pos.isNullOrBlank()) part.body else "$pos ${part.body}"
            if (seen.add(text.lowercase())) result.add(text)
        }
        return if (result.size <= 1) listOf(raw) else result
    }

    /** 随机取一个义项；单义词或空释义原样返回 */
    fun randomVariant(meaning: String, random: Random = Random.Default): String {
        val variants = split(meaning)
        if (variants.isEmpty()) return meaning.trim()
        if (variants.size == 1) return variants[0]
        return variants[random.nextInt(variants.size)]
    }

    private fun trimEdges(text: String): String =
        text.trim()
            .trimEnd { it == ' ' || it == '。' || it == ';' || it == '；' || it == ',' || it == '，' || it == '、' }
            .replace(Regex("\\s+等$"), "")
            .trim()

    /** 按分隔符与段中词性标记切块，括号内的内容不参与切分 */
    private fun splitChunks(raw: String): List<String> {
        val chunks = mutableListOf<String>()
        val buf = StringBuilder()
        var depth = 0
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            when {
                ch in OPEN_BRACKETS -> {
                    depth++
                    buf.append(ch)
                    i++
                }
                ch in CLOSE_BRACKETS -> {
                    if (depth > 0) depth--
                    buf.append(ch)
                    i++
                }
                depth == 0 && isSeparator(ch) -> {
                    chunks.add(buf.toString())
                    buf.clear()
                    i++
                }
                depth == 0 && ch == ' ' && buf.isNotBlank() && posTagLengthAt(raw, i + 1) > 0 -> {
                    // 段中出现新词性标签（如 "...的 n. 主流"）时另起一段
                    chunks.add(buf.toString())
                    buf.clear()
                    i++
                }
                else -> {
                    buf.append(ch)
                    i++
                }
            }
        }
        chunks.add(buf.toString())
        return chunks
    }

    private fun isSeparator(ch: Char): Boolean =
        ch == ';' || ch == '；' || ch == ',' || ch == '，' || ch == '、'

    private fun posTagLengthAt(text: String, start: Int): Int {
        for (tag in POS_TAGS) {
            if (start + tag.length <= text.length &&
                text.regionMatches(start, tag, 0, tag.length, ignoreCase = true)
            ) {
                val after = start + tag.length
                // 词性标签后应紧跟空白或中文，不能是英文单词的一部分（如 "a.m."）
                if (after >= text.length || !text[after].isLetter()) return tag.length
            }
        }
        return 0
    }
}
