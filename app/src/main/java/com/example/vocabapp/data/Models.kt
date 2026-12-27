package com.example.vocabapp.data

/** 单个词条 */
data class Word(
    val word: String,
    val meaning: String,
    val example: String? = null
)

/** 一份用户上传的词库 */
data class Deck(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val words: List<Word>
)

/** 解析结果 */
data class ParseResult(
    val words: List<Word> = emptyList(),
    val skippedLines: List<String> = emptyList(),
    val errorMessage: String? = null
)

/** 导入结果 */
data class ImportOutcome(
    val deck: Deck? = null,
    val skippedCount: Int = 0,
    val errorMessage: String? = null
)
