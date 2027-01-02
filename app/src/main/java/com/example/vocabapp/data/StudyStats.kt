package com.example.vocabapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val DAY_MS = 24L * 60 * 60 * 1000

/** 单个词库或小组的学习统计 */
data class DeckStat(
    val id: String,
    val name: String,
    val isGroup: Boolean,
    val total: Int,
    val tested: Int,
    val averageLevel: Double,
    val dueCount: Int
)

/** 全局学习统计快照 */
data class LearningStats(
    val testedCount: Int = 0,
    val averageLevel: Double = 0.0,
    val masteredCount: Int = 0,
    val todayLearned: Int = 0,
    val streakDays: Int = 0,
    val totalActiveDays: Int = 0,
    /** 近 7 天：日期短标签（MM-dd）到当日学习词数 */
    val recentWeek: List<Pair<String, Int>> = emptyList(),
    /** 熟练度 1~10 档对应的记录数 */
    val distribution: List<Int> = List(10) { 0 },
    val deckStats: List<DeckStat> = emptyList()
)

object DateKeys {
    private fun format(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun today(now: Long = System.currentTimeMillis()): String = format().format(Date(now))

    fun shift(dayKey: String, deltaDays: Int): String {
        val calendar = Calendar.getInstance()
        val parsed = runCatching { format().parse(dayKey) }.getOrNull() ?: Date()
        calendar.time = parsed
        calendar.add(Calendar.DAY_OF_YEAR, deltaDays)
        return format().format(calendar.time)
    }

    fun shortLabel(dayKey: String): String = if (dayKey.length >= 10) dayKey.substring(5) else dayKey
}

/** 学习打卡日志：按天记录当天自测过的单词键（去重），用于统计今日学习与连续打卡 */
class StudyLogRepository(private val context: Context) {
    private val storeFile: File get() = File(context.filesDir, "study_log.json")
    private val keepDays = 120
    private val mutex = Mutex()

    suspend fun load(): Map<String, Set<String>> = withContext(Dispatchers.IO) { read() }

    /** 记录一次学习，返回更新后的全部日志（仅保留最近 120 天）；串行化写入避免连续答题丢记录 */
    suspend fun record(key: String, now: Long = System.currentTimeMillis()): Map<String, Set<String>> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val current = read().toMutableMap()
                val day = DateKeys.today(now)
                current[day] = (current[day] ?: emptySet()) + key
                val trimmed = current.entries
                    .sortedByDescending { it.key }
                    .take(keepDays)
                    .associate { it.key to it.value }
                save(trimmed)
                trimmed
            }
        }

    private fun read(): Map<String, Set<String>> {
        if (!storeFile.exists()) return emptyMap()
        return try {
            val root = JSONObject(storeFile.readText(Charsets.UTF_8))
            val days = root.optJSONObject("days") ?: return emptyMap()
            val result = mutableMapOf<String, Set<String>>()
            val keys = days.keys()
            while (keys.hasNext()) {
                val day = keys.next()
                val arr = days.optJSONArray(day) ?: continue
                val words = mutableSetOf<String>()
                for (i in 0 until arr.length()) {
                    val k = arr.optString(i)
                    if (k.isNotEmpty()) words.add(k)
                }
                result[day] = words
            }
            result
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun save(days: Map<String, Set<String>>) {
        val root = JSONObject()
        val obj = JSONObject()
        days.forEach { (day, keys) ->
            val arr = JSONArray()
            keys.forEach { arr.put(it) }
            obj.put(day, arr)
        }
        root.put("days", obj)
        val tmp = File(storeFile.parentFile, "study_log.json.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (storeFile.exists()) storeFile.delete()
        tmp.renameTo(storeFile)
    }
}

/** 首页与复习页所需的全部派生数据：由一次全量遍历同时产出，避免答题时重复扫描词库 */
data class DerivedStats(
    val dueWords: List<DueWord> = emptyList(),
    val upcomingDue: List<DueWord> = emptyList(),
    val testedCount: Int = 0,
    val learningStats: LearningStats = LearningStats()
)

object StatsCalculator {
    /**
     * 合并计算「今日待巩固 + 未来到期预览 + 全局/分词库统计」。
     *
     * 原先 dueWords、upcomingWords、compute、testedCount 分别独立遍历全部词库，
     * 每次熟练度变化都要重复扫描 4 遍（内置词库 14942 词 + 用户词库 + 小组）；
     * 现合并为一次遍历，进度键也只计算一次，显著降低答题时的后台开销。
     */
    fun computeDerived(
        decks: List<Deck>,
        progress: Map<String, ProgressRecord>,
        studyLog: Map<String, Set<String>>,
        now: Long = System.currentTimeMillis(),
        dueLimit: Int = EbbinghausScheduler.DAILY_LIMIT,
        upcomingDays: Int = 3,
        upcomingLimit: Int = 5
    ): DerivedStats {
        // 全局档位分布：与进度记录总数一致，不依赖词库遍历
        val levels = progress.values.mapNotNull { it.effectiveLevel() }
        val distribution = (1..10).map { level -> levels.count { it == level } }
        val today = DateKeys.today(now)
        val todayCount = studyLog[today]?.size ?: 0

        var streak = 0
        var cursor = if (todayCount > 0) today else DateKeys.shift(today, -1)
        while ((studyLog[cursor]?.size ?: 0) > 0 && streak < 3660) {
            streak += 1
            cursor = DateKeys.shift(cursor, -1)
        }
        val week = (6 downTo 0).map { back ->
            val day = DateKeys.shift(today, -back)
            DateKeys.shortLabel(day) to (studyLog[day]?.size ?: 0)
        }

        val horizon = now + upcomingDays * DAY_MS
        val dueCollect = mutableListOf<DueWord>()
        val upcomingCollect = mutableListOf<Pair<Long, DueWord>>()
        // 同一词可能出现在多个词库：到期清单按进度键跨词库去重，避免重复推送
        val seen = mutableSetOf<String>()

        val deckStats = decks.map { deck ->
            var tested = 0
            var levelSum = 0.0
            var due = 0
            deck.words.forEach { word ->
                val key = progressKeyForDeck(deck.id, word.word)
                val record = progress[key]
                val level = record?.effectiveLevel()
                if (level != null) {
                    tested += 1
                    levelSum += level
                }
                if (record != null && EbbinghausScheduler.isDue(record, now)) due += 1

                if (record != null && level != null && seen.add(key)) {
                    val dueAt = if (record.nextReviewAt > 0L) {
                        record.nextReviewAt
                    } else {
                        EbbinghausScheduler.nextReviewAt(level, record.reviewCount, record.lastTestedAt)
                    }
                    if (dueAt <= now) {
                        dueCollect.add(
                            DueWord(
                                deck = deck,
                                word = word,
                                level = level,
                                retention = EbbinghausScheduler.retention(record, now),
                                lastTestedAt = record.lastTestedAt,
                                nextReviewAt = record.nextReviewAt
                            )
                        )
                    } else if (dueAt <= horizon) {
                        upcomingCollect.add(
                            dueAt to DueWord(
                                deck = deck,
                                word = word,
                                level = level,
                                retention = EbbinghausScheduler.retention(record, now),
                                lastTestedAt = record.lastTestedAt,
                                nextReviewAt = dueAt
                            )
                        )
                    }
                }
            }
            DeckStat(
                id = deck.id,
                name = deck.name,
                isGroup = deck.id.startsWith(GROUP_DECK_PREFIX),
                total = deck.words.size,
                tested = tested,
                averageLevel = if (tested == 0) 0.0 else levelSum / tested,
                dueCount = due
            )
        }

        return DerivedStats(
            dueWords = dueCollect.sortedBy { it.retention }.take(dueLimit),
            upcomingDue = upcomingCollect.sortedBy { it.first }.take(upcomingLimit).map { it.second },
            testedCount = levels.size,
            learningStats = LearningStats(
                testedCount = levels.size,
                averageLevel = if (levels.isEmpty()) 0.0 else levels.average(),
                masteredCount = levels.count { it >= 7 },
                todayLearned = todayCount,
                streakDays = streak,
                totalActiveDays = studyLog.count { it.value.isNotEmpty() },
                recentWeek = week,
                distribution = distribution,
                deckStats = deckStats
            )
        )
    }

    fun compute(
        decks: List<Deck>,
        progress: Map<String, ProgressRecord>,
        studyLog: Map<String, Set<String>>,
        now: Long = System.currentTimeMillis()
    ): LearningStats {
        val levels = progress.values.mapNotNull { it.effectiveLevel() }
        val distribution = (1..10).map { level -> levels.count { it == level } }
        val today = DateKeys.today(now)
        val todayCount = studyLog[today]?.size ?: 0

        var streak = 0
        var cursor = if ((studyLog[today]?.size ?: 0) > 0) today else DateKeys.shift(today, -1)
        while ((studyLog[cursor]?.size ?: 0) > 0 && streak < 3660) {
            streak += 1
            cursor = DateKeys.shift(cursor, -1)
        }

        val week = (6 downTo 0).map { back ->
            val day = DateKeys.shift(today, -back)
            DateKeys.shortLabel(day) to (studyLog[day]?.size ?: 0)
        }

        val deckStats = decks.map { deck ->
            var tested = 0
            var levelSum = 0.0
            var due = 0
            deck.words.forEach { word ->
                val record = progress[progressKeyForDeck(deck.id, word.word)]
                val level = record?.effectiveLevel()
                if (level != null) {
                    tested += 1
                    levelSum += level
                }
                if (record != null && EbbinghausScheduler.isDue(record, now)) due += 1
            }
            DeckStat(
                id = deck.id,
                name = deck.name,
                isGroup = deck.id.startsWith(GROUP_DECK_PREFIX),
                total = deck.words.size,
                tested = tested,
                averageLevel = if (tested == 0) 0.0 else levelSum / tested,
                dueCount = due
            )
        }

        return LearningStats(
            testedCount = levels.size,
            averageLevel = if (levels.isEmpty()) 0.0 else levels.average(),
            masteredCount = levels.count { it >= 7 },
            todayLearned = todayCount,
            streakDays = streak,
            totalActiveDays = studyLog.count { it.value.isNotEmpty() },
            recentWeek = week,
            distribution = distribution,
            deckStats = deckStats
        )
    }
}
