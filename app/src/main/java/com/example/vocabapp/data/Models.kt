package com.example.vocabapp.data

/** 单个词条 */
data class Word(
    val word: String,
    val meaning: String,
    val example: String? = null,
    val phonetic: String? = null,
    val fullMeaning: String? = null,
    val hasAudio: Boolean = false
)

/** 一份词库（包含用户上传与软件内置） */
data class Deck(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val words: List<Word>,
    val isBuiltIn: Boolean = false,
    val subtitle: String? = null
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
