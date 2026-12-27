package com.example.vocabapp.data

/** 等级信息：由每日学习打卡日志（每天自测过的不同单词数）累计经验推导 */
data class LevelInfo(
    val level: Int = 1,
    val title: String = "初识词海",
    /** 累计经验（每个单词首次在当天被自测计 1 点经验） */
    val totalXp: Int = 0,
    /** 当前等级内已获得的经验 */
    val xpInLevel: Int = 0,
    /** 当前等级升级到下一级所需经验 */
    val xpForNext: Int = 30,
    /** 今日通过背单词 / 自测获得的经验 */
    val todayXp: Int = 0,
    /** 当前等级进度 0f~1f */
    val progress: Float = 0f
)

/**
 * 等级系统：每天背单词数量（当日自测去重词数）即当日经验，累计经验自动升级。
 * 升级所需经验逐级递增：Lv1→2 需 30，Lv2→3 需 50，Lv3→4 需 70 …… 每级比上一级多 20。
 * 等级完全由本地学习日志推导，无需额外存储，也不会因为卸载重装以外的操作丢失。
 */
object LevelSystem {
    /** 从 level 升到 level + 1 所需的经验 */
    fun xpForNext(level: Int): Int = 30 + (level.coerceAtLeast(1) - 1) * 20

    fun titleFor(level: Int): String = when (level) {
        1, 2 -> "初识词海"
        3, 4 -> "词汇学徒"
        5, 6 -> "词海行者"
        7, 8 -> "词汇达人"
        9, 10, 11 -> "词林高手"
        12, 13, 14, 15 -> "单词大师"
        else -> "词海宗师"
    }

    fun fromStudyLog(
        studyLog: Map<String, Set<String>>,
        today: String = DateKeys.today()
    ): LevelInfo {
        val totalXp = studyLog.values.sumOf { it.size }
        var level = 1
        var remaining = totalXp
        while (level < 999) {
            val need = xpForNext(level)
            if (remaining < need) break
            remaining -= need
            level += 1
        }
        val need = xpForNext(level)
        return LevelInfo(
            level = level,
            title = titleFor(level),
            totalXp = totalXp,
            xpInLevel = remaining,
            xpForNext = need,
            todayXp = studyLog[today]?.size ?: 0,
            progress = (remaining.toFloat() / need).coerceIn(0f, 1f)
        )
    }
}
