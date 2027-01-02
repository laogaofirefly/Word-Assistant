package com.example.vocabapp.pk

import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.ProficiencyCalculator
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

object PkConstants {
    const val TCP_PORT = 45876
    const val UDP_PORT = 45877
    const val DEFAULT_ROUNDS = 5
}

/** PK 玩家信息：昵称、等级、称号 */
data class PkPlayer(
    val name: String,
    val level: Int,
    val title: String
)

/** PK 题目：单词、释义、选项与正确选项下标（仅房主持有 answerIndex） */
data class PkQuestion(
    val word: String,
    val meaning: String,
    val options: List<String>,
    val answerIndex: Int = -1
)

/** 局域网中广播的房间信息 */
data class PkRoomInfo(
    val hostName: String,
    val address: String,
    val port: Int,
    val deckName: String,
    val rounds: Int,
    val playing: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

/** 一题结算：双方选择、耗时、正误、本题得分与累计得分 */
data class PkRoundResult(
    val index: Int,
    val answerIndex: Int,
    val hostChoice: Int,
    val hostMs: Long,
    val hostCorrect: Boolean,
    val guestChoice: Int,
    val guestMs: Long,
    val guestCorrect: Boolean,
    val hostGained: Int,
    val guestGained: Int,
    val hostTotal: Int,
    val guestTotal: Int
)

/** 基于行的 JSON 文本协议（TCP 每行一条消息，UDP 广播房间） */
object PkProtocol {
    fun buildQuestions(
        deck: Deck,
        rounds: Int,
        random: Random = Random(System.nanoTime())
    ): List<PkQuestion> {
        if (deck.words.size < 2) return emptyList()
        val count = rounds.coerceAtLeast(1).coerceAtMost(deck.words.size)
        val indices = deck.words.indices.shuffled(random).take(count)
        return indices.mapNotNull { idx ->
            val word = deck.words[idx]
            val choices = ProficiencyCalculator.buildChoices(deck.words, idx, deck.words, random)
            if (choices.size < 2) return@mapNotNull null
            PkQuestion(
                word = word.word,
                meaning = word.meaning,
                options = choices.map { it.text },
                answerIndex = choices.indexOfFirst { it.isCorrect }
            )
        }
    }

    /** 答对得 100 基础分 + 最多 100 速度奖励（10 秒内按用时折算），答错 0 分 */
    fun scoreFor(correct: Boolean, elapsedMs: Long): Int {
        if (!correct) return 0
        val speed = ((10_000L - elapsedMs.coerceAtLeast(0L)) / 100L).coerceIn(0L, 100L).toInt()
        return 100 + speed
    }

    fun hello(player: PkPlayer): String = JSONObject()
        .put("type", "hello")
        .put("name", player.name)
        .put("level", player.level)
        .put("title", player.title)
        .toString()

    fun welcome(host: PkPlayer, questions: List<PkQuestion>): String {
        val arr = JSONArray()
        questions.forEach { q ->
            arr.put(
                JSONObject()
                    .put("word", q.word)
                    .put("meaning", q.meaning)
                    .put("options", JSONArray().apply { q.options.forEach { put(it) } })
            )
        }
        return JSONObject()
            .put("type", "welcome")
            .put("name", host.name)
            .put("level", host.level)
            .put("title", host.title)
            .put("questions", arr)
            .toString()
    }

    fun answer(index: Int, choice: Int, elapsedMs: Long): String = JSONObject()
        .put("type", "answer")
        .put("index", index)
        .put("choice", choice)
        .put("ms", elapsedMs.coerceAtLeast(0L))
        .toString()

    fun result(r: PkRoundResult): String = JSONObject()
        .put("type", "result")
        .put("index", r.index)
        .put("answer", r.answerIndex)
        .put("hostChoice", r.hostChoice)
        .put("hostMs", r.hostMs)
        .put("hostCorrect", r.hostCorrect)
        .put("guestChoice", r.guestChoice)
        .put("guestMs", r.guestMs)
        .put("guestCorrect", r.guestCorrect)
        .put("hostGained", r.hostGained)
        .put("guestGained", r.guestGained)
        .put("hostTotal", r.hostTotal)
        .put("guestTotal", r.guestTotal)
        .toString()

    /** 双方同步切题 / 进入结算：at 为约定的执行时间戳（毫秒），两端对齐后同时切换 */
    fun advance(index: Int, summary: Boolean, at: Long): String = JSONObject()
        .put("type", "advance")
        .put("index", index)
        .put("summary", summary)
        .put("at", at)
        .toString()

    fun parseAdvance(obj: JSONObject): Triple<Int, Boolean, Long>? {
        if (obj.optString("type") != "advance") return null
        val index = obj.optInt("index", -1)
        if (index < 0) return null
        return Triple(index, obj.optBoolean("summary", false), obj.optLong("at", 0L))
    }

    fun room(hostName: String, port: Int, deckName: String, rounds: Int, playing: Boolean = false): String =
        JSONObject()
            .put("type", "room")
            .put("host", hostName)
            .put("port", port)
            .put("deck", deckName)
            .put("rounds", rounds)
            .put("playing", playing)
            .toString()

    /** 心跳消息：保持 TCP 连接活跃，避免因 Wi-Fi 省电或空闲超时被静默断开 */
    fun ping(): String = JSONObject().put("type", "ping").toString()
    fun pong(): String = JSONObject().put("type", "pong").toString()

    fun parsePlayer(obj: JSONObject): PkPlayer = PkPlayer(
        name = obj.optString("name").ifBlank { "玩家" }.take(16),
        level = obj.optInt("level", 1).coerceAtLeast(1),
        title = obj.optString("title").ifBlank { "初识词海" }.take(12)
    )

    fun parseQuestions(obj: JSONObject): List<PkQuestion> {
        val arr = obj.optJSONArray("questions") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val item = arr.optJSONObject(i) ?: return@mapNotNull null
            val word = item.optString("word").ifBlank { return@mapNotNull null }
            val optionArr = item.optJSONArray("options") ?: return@mapNotNull null
            val options = (0 until optionArr.length()).mapNotNull { j ->
                optionArr.optString(j).takeIf { it.isNotBlank() }
            }
            if (options.size < 2) return@mapNotNull null
            PkQuestion(
                word = word,
                meaning = item.optString("meaning"),
                options = options,
                answerIndex = -1
            )
        }
    }

    fun parseAnswer(obj: JSONObject): Triple<Int, Int, Long>? {
        if (obj.optString("type") != "answer") return null
        val index = obj.optInt("index", -1)
        val choice = obj.optInt("choice", -1)
        if (index < 0 || choice < 0) return null
        return Triple(index, choice, obj.optLong("ms", 0L).coerceAtLeast(0L))
    }

    fun parseResult(obj: JSONObject): PkRoundResult? {
        if (obj.optString("type") != "result") return null
        val index = obj.optInt("index", -1)
        if (index < 0) return null
        return PkRoundResult(
            index = index,
            answerIndex = obj.optInt("answer", -1),
            hostChoice = obj.optInt("hostChoice", -1),
            hostMs = obj.optLong("hostMs", 0L).coerceAtLeast(0L),
            hostCorrect = obj.optBoolean("hostCorrect", false),
            guestChoice = obj.optInt("guestChoice", -1),
            guestMs = obj.optLong("guestMs", 0L).coerceAtLeast(0L),
            guestCorrect = obj.optBoolean("guestCorrect", false),
            hostGained = obj.optInt("hostGained", 0).coerceAtLeast(0),
            guestGained = obj.optInt("guestGained", 0).coerceAtLeast(0),
            hostTotal = obj.optInt("hostTotal", 0).coerceAtLeast(0),
            guestTotal = obj.optInt("guestTotal", 0).coerceAtLeast(0)
        )
    }

    fun parseRoom(obj: JSONObject, address: String): PkRoomInfo? {
        if (obj.optString("type") != "room") return null
        val host = obj.optString("host").ifBlank { return null }
        val port = obj.optInt("port", PkConstants.TCP_PORT)
        if (port !in 1..65535) return null
        return PkRoomInfo(
            hostName = host.take(16),
            address = address,
            port = port,
            deckName = obj.optString("deck").ifBlank { "词库" }.take(24),
            rounds = obj.optInt("rounds", PkConstants.DEFAULT_ROUNDS).coerceIn(1, 50),
            playing = obj.optBoolean("playing", false)
        )
    }
}
