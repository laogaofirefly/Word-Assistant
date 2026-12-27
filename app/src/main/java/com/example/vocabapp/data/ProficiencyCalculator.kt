package com.example.vocabapp.data

import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 1~10 档熟练度评定与自测出题。
 *
 * 选择题：答对时 2 秒内为 10 档，每慢 1.8 秒降 1 档（最低 4 档）；答错为 1~2 档（快速瞎猜记 1 档）。
 * 拼写题：以 max(3 秒, 字母数 × 0.9 秒) 为合理基准，答对时超出基准每 2 秒降 1 档（最低 4 档）；答错为 1~2 档。
 * 板块二综合：识别 40% + 拼写 60%；识别答错封顶 2 档，拼写答错封顶 3 档。
 */
object ProficiencyCalculator {

    fun recognizeLevel(correct: Boolean, elapsedMs: Long): Int {
        val seconds = maxOf(0.0, elapsedMs / 1000.0)
        if (!correct) return if (seconds < 5.0) 1 else 2
        return (10.0 - maxOf(0.0, seconds - 2.0) / 1.8).roundToInt().coerceIn(4, 10)
    }

    fun spellLevel(correct: Boolean, elapsedMs: Long, wordLength: Int): Int {
        val seconds = maxOf(0.0, elapsedMs / 1000.0)
        val expected = maxOf(3.0, wordLength * 0.9)
        if (!correct) return if (seconds < expected) 1 else 2
        return (10.0 - maxOf(0.0, seconds - expected) / 2.0).roundToInt().coerceIn(4, 10)
    }

    fun combinedLevel(
        recognizeLevel: Int,
        spellLevel: Int,
        recognizeCorrect: Boolean,
        spellCorrect: Boolean
    ): Int {
        if (!recognizeCorrect) return minOf(recognizeLevel, 2)
        if (!spellCorrect) return minOf(spellLevel, 3)
        return (recognizeLevel * 0.4 + spellLevel * 0.6).roundToInt().coerceIn(1, 10)
    }

    fun levelLabel(level: Int): String = when (level) {
        10, 9 -> "熟练"
        8, 7 -> "较熟"
        6, 5, 4 -> "巩固中"
        3, 2 -> "模糊"
        else -> "生疏"
    }

    data class Choice(val text: String, val isCorrect: Boolean)

    /**
     * 生成 5 选 1（词库不足 5 词时按实际词数生成）：
     * 1 个正确释义 + 最多 4 个来自同一词库其他单词的释义，优先取不同释义，最后打乱顺序。
     */
    fun buildChoices(
        words: List<Word>,
        targetIndex: Int,
        pool: List<Word> = words,
        random: Random = Random(System.nanoTime())
    ): List<Choice> {
        val target = words[targetIndex]
        val others = pool.filter { !it.word.equals(target.word, ignoreCase = true) }.shuffled(random)
        val distractors = mutableListOf<Word>()
        val seenMeanings = mutableSetOf<String>()
        for (w in others) {
            if (seenMeanings.add(w.meaning.trim())) distractors.add(w)
            if (distractors.size == 4) break
        }
        if (distractors.size < 4) {
            for (w in others) {
                if (distractors.size >= 4) break
                if (distractors.none { it.word.equals(w.word, ignoreCase = true) }) distractors.add(w)
            }
        }
        return (listOf(Choice(target.meaning, true)) + distractors.take(4).map { Choice(it.meaning, false) })
            .shuffled(random)
    }

    /** 拼写校验：忽略大小写与首尾空格 */
    fun isSpellingCorrect(input: String, expected: String): Boolean =
        input.trim().equals(expected.trim(), ignoreCase = true)
}
