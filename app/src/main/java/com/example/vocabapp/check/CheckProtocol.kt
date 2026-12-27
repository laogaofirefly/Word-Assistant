package com.example.vocabapp.check

import com.example.vocabapp.data.CheckWord
import org.json.JSONArray
import org.json.JSONObject

/** 单词检查使用独立端口，避免与局域网 PK 冲突 */
object CheckConstants {
    const val TCP_PORT = 45878
    const val UDP_PORT = 45879
}

/** 局域网中广播的检查房间信息 */
data class CheckRoomInfo(
    val hostName: String,
    val address: String,
    val port: Int,
    val scope: String,
    val count: Int,
    val checking: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

/** 单次判定结果 */
data class CheckJudgement(
    val index: Int,
    val word: CheckWord,
    val correct: Boolean,
    val elapsedMs: Long,
    val judgedAt: Long = System.currentTimeMillis()
)

/** 基于行的 JSON 文本协议：TCP 每行一条消息，UDP 广播房间 */
object CheckProtocol {
    fun room(hostName: String, port: Int, scope: String, count: Int, checking: Boolean = false): String =
        JSONObject()
            .put("type", "check_room")
            .put("host", hostName)
            .put("port", port)
            .put("scope", scope)
            .put("count", count)
            .put("checking", checking)
            .toString()

    fun ping(): String = JSONObject().put("type", "check_ping").toString()
    fun pong(): String = JSONObject().put("type", "check_pong").toString()

    fun parseRoom(obj: JSONObject, address: String): CheckRoomInfo? {
        if (obj.optString("type") != "check_room") return null
        val host = obj.optString("host").ifBlank { return null }
        val port = obj.optInt("port", CheckConstants.TCP_PORT)
        if (port !in 1..65535) return null
        return CheckRoomInfo(
            hostName = host.take(16),
            address = address,
            port = port,
            scope = obj.optString("scope").ifBlank { "单词检查" }.take(40),
            count = obj.optInt("count", 0).coerceAtLeast(0),
            checking = obj.optBoolean("checking", false),
            updatedAt = System.currentTimeMillis()
        )
    }

    /** 检查端 → 背诵端：握手 */
    fun hello(name: String): String = JSONObject()
        .put("type", "check_hello")
        .put("name", name)
        .toString()

    fun parseHello(obj: JSONObject): String? =
        if (obj.optString("type") == "check_hello") obj.optString("name").ifBlank { "检查者" }.take(16) else null

    /** 背诵端 → 检查端：下发本次要检查的词表（含释义，供检查端判断） */
    fun start(hostName: String, scope: String, words: List<CheckWord>): String {
        val arr = JSONArray()
        words.forEach { arr.put(it.toJson()) }
        return JSONObject()
            .put("type", "check_start")
            .put("host", hostName)
            .put("scope", scope)
            .put("words", arr)
            .toString()
    }

    fun parseStart(obj: JSONObject): Triple<String, String, List<CheckWord>>? {
        if (obj.optString("type") != "check_start") return null
        val host = obj.optString("host").ifBlank { "背诵者" }.take(16)
        val scope = obj.optString("scope").ifBlank { "单词检查" }.take(40)
        val arr = obj.optJSONArray("words") ?: return null
        val words = (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let(CheckWord::fromJson)
        }
        if (words.isEmpty()) return null
        return Triple(host, scope, words)
    }

    /** 检查端 → 背诵端：对第 index 个词判定正确/错误 */
    fun judge(index: Int, correct: Boolean, elapsedMs: Long): String = JSONObject()
        .put("type", "check_judge")
        .put("index", index)
        .put("correct", correct)
        .put("ms", elapsedMs.coerceAtLeast(0L))
        .toString()

    fun parseJudge(obj: JSONObject): Triple<Int, Boolean, Long>? {
        if (obj.optString("type") != "check_judge") return null
        val index = obj.optInt("index", -1)
        if (index < 0) return null
        return Triple(index, obj.optBoolean("correct", false), obj.optLong("ms", 0L).coerceAtLeast(0L))
    }

    fun bye(): String = JSONObject().put("type", "bye").toString()
}
