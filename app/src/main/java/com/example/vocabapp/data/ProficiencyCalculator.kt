package com.example.vocabapp.data

import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 1~10 档熟练度评定与自测出题。
 *
 * 设计原则：
 * 1. 用时基准随词长与题型变化，避免长词被误判、短词被过度宽容；
 * 2. 单次表现先折算为「本次表现档位」，再与历史档位平滑递推，
 *    连续答对逐步升档（首次答对封顶 8 档），一次失误阶梯式降档而非清零；
 * 3. 板块二综合以识别 40% + 拼写 60% 计算，任一环节答错设置合理上限，
 *    并与历史综合档位平滑融合。
 */
object ProficiencyCalculator {
    const val RECITE_REQUIRED_REMEMBERS = 3

    /** 识别题合理用时（秒）：读题 + 比较 5 个释义 */
    fun expectedRecognizeSeconds(wordLength: Int, optionCount: Int = 5): Double =
        maxOf(2.5, 1.2 + maxOf(1, wordLength) * 0.28 + maxOf(2, optionCount) * 0.35)

    /** 拼写题合理用时（秒）：按字母数线性给出 */
    fun expectedSpellSeconds(wordLength: Int): Double =
        maxOf(3.5, maxOf(1, wordLength) * 0.85)

    /** 识别题单次作答的原始 1~10 档 */
    fun rawRecognizeLevel(
        correct: Boolean,
        elapsedMs: Long,
        wordLength: Int = 5,
        optionCount: Int = 5
    ): Int {
        val seconds = maxOf(0.0, elapsedMs / 1000.0)
        val expected = expectedRecognizeSeconds(wordLength, optionCount)
        if (!correct) {
            return when {
                seconds < 4.0 -> 1 // 秒选，基本是瞎猜
                seconds < expected -> 2
                else -> 3 // 认真辨析过但选错
            }
        }
        // 答对最低 6 档：慢一点仍算认识，只是不够熟练
        return (10.0 - maxOf(0.0, seconds - expected) / 3.0).roundToInt().coerceIn(6, 10)
    }

    /** 拼写题单次作答的原始 1~10 档 */
    fun rawSpellLevel(correct: Boolean, elapsedMs: Long, wordLength: Int): Int {
        val seconds = maxOf(0.0, elapsedMs / 1000.0)
        val expected = expectedSpellSeconds(wordLength)
        if (!correct) {
            return when {
                seconds < expected * 0.6 -> 1
                seconds < expected * 1.4 -> 2
                else -> 3
            }
        }
        // 答对最低 5 档：拼写正确即具备基础书写能力
        return (10.0 - maxOf(0.0, seconds - expected) / 2.5).roundToInt().coerceIn(5, 10)
    }

    /** 将单次表现与历史档位平滑融合：连对稳步升档，答错阶梯降档 */
    fun mergeLevel(previousLevel: Int?, rawLevel: Int, correct: Boolean, correctStreak: Int): Int {
        val prev = previousLevel?.coerceIn(1, 10)
        if (prev == null) {
            // 首次接触：答对最高 8 档，需要多次稳定答对才可能达到 9~10 档
            return if (correct) rawLevel.coerceIn(5, 8) else rawLevel.coerceIn(1, 3)
        }
        if (!correct) {
            val drop = maxOf(2, prev / 2)
            return maxOf(1, minOf(prev - drop, 4))
        }
        val streak = maxOf(1, correctStreak)
        val bonus = when {
            streak >= 4 -> 2
            streak >= 2 -> 1
            else -> 0
        }
        val raised = minOf(10, prev + bonus)
        val blended = (prev * 3 + rawLevel) / 4
        return maxOf(raised, blended).coerceIn(1, 10)
    }

    fun recognizeLevel(
        correct: Boolean,
        elapsedMs: Long,
        wordLength: Int = 5,
        previousLevel: Int? = null,
        correctStreak: Int = 0
    ): Int = mergeLevel(
        previousLevel,
        rawRecognizeLevel(correct, elapsedMs, wordLength),
        correct,
        if (correct) maxOf(1, correctStreak) else 0
    )

    fun spellLevel(
        correct: Boolean,
        elapsedMs: Long,
        wordLength: Int,
        previousLevel: Int? = null,
        correctStreak: Int = 0
    ): Int = mergeLevel(
        previousLevel,
        rawSpellLevel(correct, elapsedMs, wordLength),
        correct,
        if (correct) maxOf(1, correctStreak) else 0
    )

    fun combinedLevel(
        recognizeLevel: Int,
        spellLevel: Int,
        recognizeCorrect: Boolean,
        spellCorrect: Boolean,
        previousCombinedLevel: Int? = null
    ): Int {
        val base = (recognizeLevel * 0.4 + spellLevel * 0.6).roundToInt().coerceIn(1, 10)
        val capped = when {
            !recognizeCorrect && !spellCorrect -> minOf(base, 2)
            !recognizeCorrect -> minOf(base, 3)
            !spellCorrect -> minOf(base, 4)
            else -> base
        }
        val prev = previousCombinedLevel?.coerceIn(1, 10)
        return if (prev == null) capped else ((prev + capped + 1) / 2).coerceIn(1, 10)
    }

    fun levelLabel(level: Int): String = when (level.coerceIn(1, 10)) {
        10, 9 -> "熟练"
        8, 7 -> "较熟"
        6, 5, 4 -> "巩固中"
        3, 2 -> "模糊"
        else -> "生疏"
    }

    data class Choice(val text: String, val isCorrect: Boolean)

    /**
     * 生成 5 选 1（词库不足 5 词时按实际词数生成）：
     * 1 个正确释义 + 最多 4 个来自同一词库其他单词的释义，
     * 排除与正确释义相同的干扰项，优先取不同释义，最后打乱顺序。
     */
    fun buildChoices(
        words: List<Word>,
        targetIndex: Int,
        pool: List<Word> = words,
        random: Random = Random(System.nanoTime())
    ): List<Choice> {
        val target = words[targetIndex]
        // 多义词每次随机抽取一个义项展示，同一轮里的干扰项也各自随机取一个义项
        val targetMeaning = MeaningVariants.randomVariant(target.meaning, random)
        val others = pool.filter { !it.word.equals(target.word, ignoreCase = true) }.shuffled(random)
        val distractors = mutableListOf<String>()
        val usedWords = mutableSetOf(target.word.trim().lowercase())
        val seenMeanings = mutableSetOf(targetMeaning.trim().lowercase())
        for (w in others) {
            val variant = MeaningVariants.randomVariant(w.meaning, random)
            if (seenMeanings.add(variant.trim().lowercase())) {
                distractors.add(variant)
                usedWords.add(w.word.trim().lowercase())
            }
            if (distractors.size == 4) break
        }
        if (distractors.size < 4) {
            for (w in others) {
                if (distractors.size >= 4) break
                if (usedWords.add(w.word.trim().lowercase())) {
                    distractors.add(MeaningVariants.randomVariant(w.meaning, random))
                }
            }
        }
        return (listOf(Choice(targetMeaning, true)) + distractors.take(4).map { Choice(it, false) })
            .shuffled(random)
    }

    /** 拼写校验：忽略大小写与首尾空格 */
    fun isSpellingCorrect(input: String, expected: String): Boolean =
        input.trim().equals(expected.trim(), ignoreCase = true)
}
