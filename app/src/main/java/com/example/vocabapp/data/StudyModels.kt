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
    val reviewCount: Int = 0,
    val nextReviewAt: Long = 0L,
    val lastTestedAt: Long = 0L
) {
    fun levelFor(mode: StudyMode): Int? = when (mode) {
        StudyMode.RECOGNIZE -> recognizeLevel
        StudyMode.SPELL -> combinedLevel
    }

    /** 用于遗忘曲线排期的有效档位：取两个板块中较低的档位（短板决定复习频率） */
    fun effectiveLevel(): Int? = listOfNotNull(recognizeLevel, combinedLevel).minOrNull()
}

fun progressKey(deckId: String, word: String): String = "$deckId::${word.trim().lowercase()}"

/** 学习进度键：小组使用带 GROUP_DECK_PREFIX 的唯一虚拟词库 ID，与原词库及其他小组完全隔离 */
fun deckProgressKey(deckId: String, word: String): String = progressKey(deckId, word)

/** 每日推送设置 */
data class PushSettings(
    val enabled: Boolean = true,
    val hour: Int = 8,
    val minute: Int = 0
)
