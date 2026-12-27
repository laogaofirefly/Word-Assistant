package com.example.vocabapp.data

/** 学习板块：只认识 / 认识并会写 */
enum class StudyMode(val title: String, val subtitle: String) {
    RECOGNIZE(
        title = "板块一 · 只认识即可",
        subtitle = "看英文从 5 个释义中选正确答案，按用时与正误评定 1~10 档熟练度"
    ),
    SPELL(
        title = "板块二 · 既要认识也要会写",
        subtitle = "先完成释义选择题，再看中文拼写英文（忽略大小写），综合评定 1~10 档"
    )
}

/** 某个单词在某个板块下的熟练度记录 */
data class ProgressRecord(
    val recognizeLevel: Int? = null,
    val spellLevel: Int? = null,
    val combinedLevel: Int? = null,
    val recognizeCount: Int = 0,
    val spellCount: Int = 0,
    val lastTestedAt: Long = 0L
) {
    fun levelFor(mode: StudyMode): Int? = when (mode) {
        StudyMode.RECOGNIZE -> recognizeLevel
        StudyMode.SPELL -> combinedLevel
    }
}

fun progressKey(deckId: String, word: String): String = "$deckId::${word.trim().lowercase()}"
