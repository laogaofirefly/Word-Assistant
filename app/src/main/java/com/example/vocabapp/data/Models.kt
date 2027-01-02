package com.example.vocabapp.data

/** 单个词条 */
data class Word(
    val word: String,
    val meaning: String,
    val example: String? = null,
    val phonetic: String? = null,
    val fullMeaning: String? = null,
    val hasAudio: Boolean = false,
    /** 是否标记为重点单词 */
    val isImportant: Boolean = false,
    /** 单词配图路径（保存在应用私有目录；导入 JSON 时可暂为 data URI） */
    val imagePath: String? = null,
    /** 用户为单词录制的自定义音频路径（保存在应用私有目录；导入 JSON 时可暂为 data URI） */
    val audioPath: String? = null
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
