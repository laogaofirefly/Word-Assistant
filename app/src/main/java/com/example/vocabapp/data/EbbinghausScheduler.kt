package com.example.vocabapp.data

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/** 今日待巩固的一个单词 */
data class DueWord(
    val deck: Deck,
    val word: Word,
    val level: Int,
    val retention: Double,
    val lastTestedAt: Long,
    val nextReviewAt: Long
)

/**
 * 艾宾浩斯遗忘曲线 + 熟练度驱动的每日复习排期。
 *
 * 记忆保持率 R(t) = exp(-t / S)，其中记忆强度 S（天）由熟练度决定，并随每次巩固递增：
 *   S = base(level) × min(3, 1 + 0.35 × 已巩固次数)
 * 当 R(t) 降至 RETENTION_THRESHOLD（0.75）时判定为到期，进入当日待巩固清单。
 * 1~3 档为易忘词，最短间隔 1 天；高档位随熟练度与复习次数逐步拉长，贴合艾宾浩斯递增间隔。
 */
object EbbinghausScheduler {
    const val RETENTION_THRESHOLD = 0.75
    const val DAILY_LIMIT = 20
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private val DECAY_FACTOR = -ln(RETENTION_THRESHOLD)

    /** 熟练度 1~10 档对应的初始记忆稳定期 S（天） */
    fun baseStabilityDays(level: Int): Double = when (level.coerceIn(1, 10)) {
        1 -> 0.5
        2 -> 0.8
        3 -> 1.5
        4 -> 2.5
        5 -> 4.0
        6 -> 6.0
        7 -> 9.0
        8 -> 14.0
        9 -> 21.0
        else -> 30.0
    }

    /** 每次巩固后的记忆稳定期（间隔随复习次数递增） */
    fun stabilityDays(level: Int, reviewCount: Int): Double =
        baseStabilityDays(level) * min(3.0, 1.0 + 0.35 * maxOf(0, reviewCount))

    /** 计算下一次应复习的时刻：保持率降到 0.75 时；低档位至少隔 1 天 */
    fun nextReviewAt(level: Int, reviewCount: Int, from: Long = System.currentTimeMillis()): Long {
        val minDays = if (level <= 3) 1.0 else 0.3
        val intervalDays = maxOf(minDays, stabilityDays(level, reviewCount) * DECAY_FACTOR)
        return from + (intervalDays * DAY_MS).toLong()
    }

    /** 当前记忆保持率 0~1 */
    fun retention(record: ProgressRecord, now: Long = System.currentTimeMillis()): Double {
        val level = record.effectiveLevel() ?: return 0.0
        if (record.lastTestedAt <= 0L) return 0.0
        val days = maxOf(0.0, (now - record.lastTestedAt) / DAY_MS.toDouble())
        val stability = maxOf(0.2, stabilityDays(level, record.reviewCount))
        return exp(-days / stability)
    }

    /** 是否已到巩固时间；未自测过的词不安排推送 */
    fun isDue(record: ProgressRecord?, now: Long = System.currentTimeMillis()): Boolean {
        if (record == null) return false
        val level = record.effectiveLevel() ?: return false
        val dueAt = if (record.nextReviewAt > 0L) {
            record.nextReviewAt
        } else {
            nextReviewAt(level, record.reviewCount, record.lastTestedAt)
        }
        return now >= dueAt
    }

    /** 今日待巩固词表：只含已自测且到期的词，按保持率从低到高（最易遗忘优先），每日最多 limit 个 */
    fun dueWords(
        decks: List<Deck>,
        progress: Map<String, ProgressRecord>,
        now: Long = System.currentTimeMillis(),
        limit: Int = DAILY_LIMIT
    ): List<DueWord> {
        val result = mutableListOf<DueWord>()
        // 自由词库的进度按单词合并，同一个词可能出现在多个词库，按进度键去重避免重复推送
        val seen = mutableSetOf<String>()
        decks.forEach { deck ->
            deck.words.forEach wordLoop@{ word ->
                val key = progressKeyForDeck(deck.id, word.word)
                if (!seen.add(key)) return@wordLoop
                val record = progress[key] ?: return@wordLoop
                val level = record.effectiveLevel() ?: return@wordLoop
                if (!isDue(record, now)) return@wordLoop
                result.add(
                    DueWord(
                        deck = deck,
                        word = word,
                        level = level,
                        retention = retention(record, now),
                        lastTestedAt = record.lastTestedAt,
                        nextReviewAt = record.nextReviewAt
                    )
                )
            }
        }
        return result.sortedBy { it.retention }.take(limit)
    }

    /** 未来 days 天内将要到期的单词预览（不含今日已到期），按到期时间升序 */
    fun upcomingWords(
        decks: List<Deck>,
        progress: Map<String, ProgressRecord>,
        days: Int = 3,
        limit: Int = 5,
        now: Long = System.currentTimeMillis()
    ): List<DueWord> {
        val horizon = now + days * DAY_MS
        val result = mutableListOf<Pair<Long, DueWord>>()
        val seen = mutableSetOf<String>()
        decks.forEach { deck ->
            deck.words.forEach wordLoop@{ word ->
                val key = progressKeyForDeck(deck.id, word.word)
                if (!seen.add(key)) return@wordLoop
                val record = progress[key] ?: return@wordLoop
                val level = record.effectiveLevel() ?: return@wordLoop
                val dueAt = if (record.nextReviewAt > 0L) {
                    record.nextReviewAt
                } else {
                    nextReviewAt(level, record.reviewCount, record.lastTestedAt)
                }
                if (dueAt <= now || dueAt > horizon) return@wordLoop
                result += dueAt to DueWord(
                    deck = deck,
                    word = word,
                    level = level,
                    retention = retention(record, now),
                    lastTestedAt = record.lastTestedAt,
                    nextReviewAt = dueAt
                )
            }
        }
        return result.sortedBy { it.first }.take(limit).map { it.second }
    }
}
