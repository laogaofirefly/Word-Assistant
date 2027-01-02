package com.example.vocabapp.pk

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.vocabapp.data.Deck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.BindException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** 局域网 PK 界面状态 */
sealed interface PkUiState {
    /** 大厅：创建房间或加入房间 */
    data object Home : PkUiState

    /** 房主已创建房间，等待好友连接 */
    data class HostWaiting(
        val ip: String,
        val port: Int,
        val deckName: String,
        val rounds: Int
    ) : PkUiState

    /** 扫描局域网房间 */
    data class Scanning(
        val rooms: List<PkRoomInfo> = emptyList(),
        val scanning: Boolean = true
    ) : PkUiState

    /** 正在连接房主 */
    data class Connecting(val address: String) : PkUiState

    /** 对战中 */
    data class Playing(
        val isHost: Boolean,
        val me: PkPlayer,
        val opponent: PkPlayer,
        val questions: List<PkQuestion>,
        val index: Int = 0,
        val myChoice: Int? = null,
        val myMs: Long? = null,
        val result: PkRoundResult? = null,
        val myTotal: Int = 0,
        val oppTotal: Int = 0,
        val summaryShown: Boolean = false,
        /** 已有一方点击下一题/结算，双方等待同一时间戳同时切换 */
        val syncing: Boolean = false
    ) : PkUiState

    /** 出错 / 对方断开 */
    data class Error(val message: String) : PkUiState
}

/**
 * 局域网 PK 会话管理：
 * 房主：TCP 监听 + UDP 广播房间，生成题目发给对方并结算每题结果；
 * 客机：UDP 监听发现房间 / 手动 IP，TCP 连接房主并同步答题。
 * 状态字段为 Compose 状态，网络读写都在 IO 线程，UI 更新统一回到主线程。
 */
class PkManager(
    private val appContext: Context,
    private val scope: CoroutineScope
) {
    companion object {
        /** 切题同步提前量：给通知送达留足时间，两端按同一时间戳同时切换 */
        private const val SYNC_LEAD_MS = 180L
    }

    private val prefs = appContext.getSharedPreferences("pk_prefs", Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val writeLock = Any()
    private val answerLock = Any()
    private val tokenGenerator = AtomicInteger(0)

    var state by mutableStateOf<PkUiState>(PkUiState.Home)
        private set

    var myName by mutableStateOf(prefs.getString("name", null) ?: defaultName())
        private set

    private var sessionToken = 0

    private var hostJob: Job? = null
    private var broadcastJob: Job? = null
    private var scanJob: Job? = null
    private var guestJob: Job? = null
    private var heartbeatJob: Job? = null
    private var advanceRunnable: Runnable? = null
    /** 最近一次收到对端消息的时间，用于区分空闲波动与真正断线 */
    private val lastPeerSeen = AtomicLong(0L)

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var scanSocket: DatagramSocket? = null
    @Volatile private var peerSocket: Socket? = null
    @Volatile private var peerReader: BufferedReader? = null
    @Volatile private var peerWriter: BufferedWriter? = null

    // 仅房主使用：题目、双方答案、累计分数
    private var hostQuestions: List<PkQuestion> = emptyList()
    private val roundAnswers = HashMap<Int, MutableMap<String, Pair<Int, Long>>>()
    private val resolvedRounds = HashSet<Int>()
    private var hostTotal = 0
    private var guestTotal = 0

    fun updateName(value: String) {
        myName = value.replace("\n", " ").take(12)
    }

    private fun saveName(name: String) {
        val trimmed = name.trim().ifBlank { defaultName() }.replace("\n", " ").take(12)
        myName = trimmed
        prefs.edit().putString("name", trimmed).apply()
    }

    private fun defaultName(): String = "学习者" + (1000 + (Math.random() * 9000).toInt())

    private fun post(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    // ------------------------------------------------------------------ 房主

    fun startHosting(deck: Deck, rounds: Int, me: PkPlayer) {
        if (deck.words.size < 2) {
            state = PkUiState.Error("「${deck.name}」至少需要 2 个单词才能开始 PK")
            return
        }
        saveName(me.name)
        val roundCount = rounds.coerceIn(1, deck.words.size)
        val token = beginSession()
        hostTotal = 0
        guestTotal = 0
        synchronized(answerLock) {
            roundAnswers.clear()
            resolvedRounds.clear()
            hostQuestions = emptyList()
        }
        val ip = localIpAddress()
        state = PkUiState.HostWaiting(ip, PkConstants.TCP_PORT, deck.name, roundCount)
        val host = me.copy(name = myName)

        hostJob = scope.launch(Dispatchers.IO) {
            var localServer: ServerSocket? = null
            var localSocket: Socket? = null
            var localWriter: BufferedWriter? = null
            try {
                val server = ServerSocket()
                server.reuseAddress = true
                server.bind(InetSocketAddress(PkConstants.TCP_PORT))
                localServer = server
                if (token != sessionToken) return@launch
                serverSocket = server
                broadcastJob = launch {
                    // 对局开始后仍继续广播，扫描端可见「对战中」而不是房间凭空消失
                    broadcastRoom(token, host.name, PkConstants.TCP_PORT, deck.name, roundCount) {
                        state is PkUiState.Playing
                    }
                }

                val socket = server.accept()
                localSocket = socket
                if (token != sessionToken) return@launch
                socket.tcpNoDelay = true
                peerSocket = socket
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                localWriter = writer
                peerReader = reader
                peerWriter = writer

                val helloLine = reader.readLine() ?: throw IOException("对方已断开连接")
                val hello = runCatching { JSONObject(helloLine) }.getOrNull()
                    ?: throw IOException("收到无法识别的内容")
                if (hello.optString("type") != "hello") throw IOException("对方协议不兼容")
                val guest = PkProtocol.parsePlayer(hello)

                val questions = PkProtocol.buildQuestions(deck, roundCount)
                if (questions.size < 2) throw IOException("可用单词不足，无法出题")
                synchronized(answerLock) {
                    hostQuestions = questions
                    roundAnswers.clear()
                    resolvedRounds.clear()
                    hostTotal = 0
                    guestTotal = 0
                }
                if (!writeLineInternal(PkProtocol.welcome(host, questions))) {
                    throw IOException("无法发送题目")
                }
                post {
                    if (token == sessionToken) {
                        state = PkUiState.Playing(
                            isHost = true,
                            me = host,
                            opponent = guest,
                            questions = questions,
                            index = 0
                        )
                    }
                }
                startHeartbeat(token)

                while (true) {
                    val line = reader.readLine() ?: break
                    if (token != sessionToken) break
                    val obj = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    lastPeerSeen.set(System.currentTimeMillis())
                    when (obj.optString("type")) {
                        "ping" -> writeLineInternal(PkProtocol.pong())
                        "pong" -> Unit

                        "answer" -> {
                            val ans = PkProtocol.parseAnswer(obj) ?: continue
                            synchronized(answerLock) {
                                roundAnswers.getOrPut(ans.first) { mutableMapOf() }["guest"] =
                                    ans.second to ans.third
                            }
                            resolveRoundIfReady(ans.first, token)
                        }

                        "advance" -> handleIncomingAdvance(obj, token)

                        "bye" -> break
                    }
                }
                if (token == sessionToken) {
                    post {
                        if (token == sessionToken) {
                            val cur = state
                            if (cur is PkUiState.Playing && !isSummaryShown(cur)) {
                                state = PkUiState.Error("对方已离开房间")
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: BindException) {
                if (token == sessionToken) post {
                    if (token == sessionToken) {
                        state = PkUiState.Error("端口 ${PkConstants.TCP_PORT} 已被占用，请关闭其他联机房间后重试")
                    }
                }
            } catch (e: SocketException) {
                if (token == sessionToken) post {
                    if (token == sessionToken) {
                        state = PkUiState.Error("网络连接中断：${e.message ?: "无法建立房间"}")
                    }
                }
            } catch (e: Exception) {
                if (token == sessionToken) post {
                    if (token == sessionToken) {
                        state = PkUiState.Error("创建房间失败：${e.message ?: "网络不可用"}")
                    }
                }
            } finally {
                broadcastJob?.cancel()
                broadcastJob = null
                runCatching { localServer?.close() }
                runCatching { localWriter?.flush() }
                runCatching { localSocket?.close() }
                if (token == sessionToken) {
                    serverSocket = null
                    peerSocket = null
                    peerReader = null
                    peerWriter = null
                }
            }
        }
    }

    private suspend fun broadcastRoom(
        token: Int,
        hostName: String,
        port: Int,
        deckName: String,
        rounds: Int,
        playingProvider: () -> Boolean
    ) {
        val socket = try {
            DatagramSocket().apply { broadcast = true }
        } catch (e: Exception) {
            return
        }
        try {
            val targets = broadcastTargets()
            while (currentCoroutineContext().isActive && token == sessionToken) {
                val payload = PkProtocol.room(hostName, port, deckName, rounds, playingProvider())
                    .toByteArray(Charsets.UTF_8)
                targets.forEach { addr ->
                    runCatching {
                        socket.send(
                            DatagramPacket(
                                payload, payload.size,
                                InetAddress.getByName(addr), PkConstants.UDP_PORT
                            )
                        )
                    }
                }
                delay(800)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 广播失败不影响已建立的对战
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun broadcastTargets(): List<String> {
        val result = linkedSetOf("255.255.255.255")
        runCatching {
            Collections.list(NetworkInterface.getNetworkInterfaces()).forEach { nif ->
                if (nif.isUp && !nif.isLoopback) {
                    nif.interfaceAddresses.forEach { addr ->
                        addr.broadcast?.hostAddress?.let { result.add(it) }
                    }
                }
            }
        }
        return result.toList()
    }

    /** 房主：记录自己答案并发送给对方，双方都作答后结算 */
    private fun submitHostAnswer(cur: PkUiState.Playing, choice: Int, elapsedMs: Long) {
        val token = sessionToken
        synchronized(answerLock) {
            roundAnswers.getOrPut(cur.index) { mutableMapOf() }["host"] = choice to elapsedMs
        }
        if (writeLineInternal(PkProtocol.answer(cur.index, choice, elapsedMs))) {
            state = cur.copy(myChoice = choice, myMs = elapsedMs)
            scope.launch(Dispatchers.IO) { resolveRoundIfReady(cur.index, token) }
        } else {
            scope.launch(Dispatchers.IO) {
                if (writeLineWithRetry(PkProtocol.answer(cur.index, choice, elapsedMs), token)) {
                    post {
                        if (token == sessionToken) {
                            val c = state as? PkUiState.Playing ?: return@post
                            if (c.myChoice == null) state = c.copy(myChoice = choice, myMs = elapsedMs)
                        }
                    }
                    resolveRoundIfReady(cur.index, token)
                } else {
                    post {
                        if (token == sessionToken) {
                            state = PkUiState.Error("发送失败，对方可能已离开房间")
                        }
                    }
                }
            }
        }
    }

    private suspend fun resolveRoundIfReady(index: Int, token: Int) {
        var result: PkRoundResult? = null
        var payload: String? = null
        synchronized(answerLock) {
            if (index in resolvedRounds) return
            val byRole = roundAnswers[index] ?: return
            val hostAns = byRole["host"] ?: return
            val guestAns = byRole["guest"] ?: return
            val question = hostQuestions.getOrNull(index) ?: return
            val hostCorrect = hostAns.first == question.answerIndex
            val guestCorrect = guestAns.first == question.answerIndex
            val hostGain = PkProtocol.scoreFor(hostCorrect, hostAns.second)
            val guestGain = PkProtocol.scoreFor(guestCorrect, guestAns.second)
            hostTotal += hostGain
            guestTotal += guestGain
            val r = PkRoundResult(
                index = index,
                answerIndex = question.answerIndex,
                hostChoice = hostAns.first,
                hostMs = hostAns.second,
                hostCorrect = hostCorrect,
                guestChoice = guestAns.first,
                guestMs = guestAns.second,
                guestCorrect = guestCorrect,
                hostGained = hostGain,
                guestGained = guestGain,
                hostTotal = hostTotal,
                guestTotal = guestTotal
            )
            resolvedRounds.add(index)
            result = r
            payload = PkProtocol.result(r)
        }
        val r = result ?: return
        val out = payload ?: return
        if (token != sessionToken) return
        val sent = writeLineWithRetry(out, token)
        post {
            if (token == sessionToken) {
                val cur = state as? PkUiState.Playing ?: return@post
                if (cur.isHost && cur.index == r.index) {
                    state = cur.copy(
                        result = r,
                        myChoice = r.hostChoice,
                        myMs = r.hostMs,
                        myTotal = r.hostTotal,
                        oppTotal = r.guestTotal
                    )
                }
            }
        }
        if (!sent) {
            post {
                if (token == sessionToken) state = PkUiState.Error("发送失败，对方可能已离开房间")
            }
        }
    }

    // ------------------------------------------------------------------ 客机

    /** 扫描局域网中正在广播的房间（持续 12 秒，期间实时更新列表） */
    fun startScanning() {
        val token = beginSession()
        state = PkUiState.Scanning(emptyList(), scanning = true)
        scanJob = scope.launch(Dispatchers.IO) {
            val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val lock = try {
                wifi?.createMulticastLock("pk_discovery")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            } catch (e: Exception) {
                null
            }
            val socket = try {
                DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    soTimeout = 400
                    bind(InetSocketAddress(PkConstants.UDP_PORT))
                }
            } catch (e: Exception) {
                runCatching { lock?.release() }
                post {
                    if (token == sessionToken) {
                        state = PkUiState.Error("无法启动局域网扫描：端口 ${PkConstants.UDP_PORT} 被占用")
                    }
                }
                return@launch
            }
            if (token != sessionToken) {
                runCatching { socket.close() }
                runCatching { lock?.release() }
                return@launch
            }
            scanSocket = socket
            val rooms = linkedMapOf<String, PkRoomInfo>()
            val startedAt = System.currentTimeMillis()
            val duration = 20_000L
            try {
                while (currentCoroutineContext().isActive &&
                    token == sessionToken &&
                    System.currentTimeMillis() - startedAt < duration
                ) {
                    val now = System.currentTimeMillis()
                    val iterator = rooms.entries.iterator()
                    while (iterator.hasNext()) {
                        if (now - iterator.next().value.updatedAt > 10_000L) iterator.remove()
                    }
                    try {
                        val buffer = ByteArray(4096)
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val line = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                        val obj = runCatching { JSONObject(line) }.getOrNull() ?: continue
                        val address = packet.address?.hostAddress ?: continue
                        val room = PkProtocol.parseRoom(obj, address) ?: continue
                        rooms["$address:${room.port}:${room.hostName}"] = room.copy(updatedAt = now)
                    } catch (e: SocketTimeoutException) {
                        // 等待下一个广播包
                    }
                    val snapshot = rooms.values.sortedBy { it.hostName }
                    post {
                        if (token == sessionToken) {
                            val cur = state as? PkUiState.Scanning ?: return@post
                            state = cur.copy(rooms = snapshot)
                        }
                    }
                }
                post {
                    if (token == sessionToken) {
                        val cur = state as? PkUiState.Scanning ?: return@post
                        state = cur.copy(rooms = cur.rooms, scanning = false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                post {
                    if (token == sessionToken) {
                        val cur = state as? PkUiState.Scanning
                        if (cur != null) state = cur.copy(scanning = false)
                    }
                }
            } finally {
                runCatching { socket.close() }
                if (scanSocket === socket) scanSocket = null
                runCatching { lock?.release() }
            }
        }
    }

    /** 客机：连接房主并开始答题；支持「IP」或「IP:端口」格式 */
    fun connectTo(address: String, port: Int = PkConstants.TCP_PORT, me: PkPlayer) {
        val cleaned = address.trim()
        if (cleaned.isEmpty()) return
        val host: String
        val resolvedPort: Int
        if (cleaned.count { it == ':' } == 1) {
            val parts = cleaned.split(':')
            host = parts[0].trim()
            resolvedPort = parts.getOrNull(1)?.trim()?.toIntOrNull()
                ?.takeIf { it in 1..65535 } ?: port
        } else {
            host = cleaned
            resolvedPort = port
        }
        if (host.isEmpty()) return
        saveName(me.name)
        val token = beginSession()
        state = PkUiState.Connecting(host)
        val guest = me.copy(name = myName)

        guestJob = scope.launch(Dispatchers.IO) {
            var socket: Socket? = null
            try {
                val s = Socket()
                s.tcpNoDelay = true
                s.connect(InetSocketAddress(host, resolvedPort), 4000)
                s.soTimeout = 8000
                socket = s
                if (token != sessionToken) return@launch
                peerSocket = s
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
                peerReader = reader
                peerWriter = writer
                if (!writeLineInternal(PkProtocol.hello(guest))) {
                    throw IOException("无法发送握手信息")
                }
                val welcomeLine = reader.readLine() ?: throw IOException("房主已关闭房间")
                val welcome = runCatching { JSONObject(welcomeLine) }.getOrNull()
                    ?: throw IOException("收到无法识别的内容")
                if (welcome.optString("type") != "welcome") throw IOException("房间协议不兼容")
                val hostPlayer = PkProtocol.parsePlayer(welcome)
                val questions = PkProtocol.parseQuestions(welcome)
                if (questions.size < 2) throw IOException("房间题目不足")
                s.soTimeout = 0

                post {
                    if (token == sessionToken) {
                        state = PkUiState.Playing(
                            isHost = false,
                            me = guest,
                            opponent = hostPlayer,
                            questions = questions,
                            index = 0
                        )
                    }
                }
                startHeartbeat(token)

                while (true) {
                    val line = reader.readLine() ?: break
                    if (token != sessionToken) break
                    val msg = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    lastPeerSeen.set(System.currentTimeMillis())
                    when (msg.optString("type")) {
                        "ping" -> writeLineInternal(PkProtocol.pong())
                        "pong" -> Unit

                        "result" -> {
                            val r = PkProtocol.parseResult(msg) ?: continue
                            post {
                                if (token == sessionToken) {
                                    val cur = state as? PkUiState.Playing ?: return@post
                                    if (cur.isHost) return@post
                                    state = cur.copy(
                                        index = r.index,
                                        myChoice = r.guestChoice,
                                        myMs = r.guestMs,
                                        result = r,
                                        myTotal = r.guestTotal,
                                        oppTotal = r.hostTotal
                                    )
                                }
                            }
                        }

                        "advance" -> handleIncomingAdvance(msg, token)

                        "bye" -> break
                    }
                }
                if (token == sessionToken) {
                    post {
                        if (token == sessionToken) {
                            val cur = state
                            if (cur is PkUiState.Playing && !isSummaryShown(cur)) {
                                state = PkUiState.Error("房主已离开房间")
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocketTimeoutException) {
                if (token == sessionToken) post {
                    if (token == sessionToken) {
                        state = PkUiState.Error("连接超时：请确认房主已创建房间，且双方连接同一 Wi-Fi")
                    }
                }
            } catch (e: Exception) {
                if (token == sessionToken) post {
                    if (token == sessionToken) {
                        val cur = state
                        if (cur !is PkUiState.Error) {
                            state = PkUiState.Error("连接失败：${e.message ?: "请确认地址正确且双方在同一 Wi-Fi"}")
                        }
                    }
                }
            } finally {
                runCatching { socket?.close() }
                if (token == sessionToken) {
                    peerSocket = null
                    peerReader = null
                    peerWriter = null
                }
            }
        }
    }

    // ------------------------------------------------------------------ 对局操作

    fun submitAnswer(choice: Int, elapsedMs: Long) {
        val cur = state as? PkUiState.Playing ?: return
        if (cur.myChoice != null || cur.result != null) return
        if (cur.isHost) {
            submitHostAnswer(cur, choice, elapsedMs)
        } else {
            if (writeLineInternal(PkProtocol.answer(cur.index, choice, elapsedMs))) {
                state = cur.copy(myChoice = choice, myMs = elapsedMs)
            } else {
                val token = sessionToken
                scope.launch(Dispatchers.IO) {
                    if (writeLineWithRetry(PkProtocol.answer(cur.index, choice, elapsedMs), token)) {
                        post {
                            if (token == sessionToken) {
                                val c = state as? PkUiState.Playing ?: return@post
                                if (c.myChoice == null) state = c.copy(myChoice = choice, myMs = elapsedMs)
                            }
                        }
                    } else {
                        post {
                            if (token == sessionToken) {
                                state = PkUiState.Error("发送失败，房主可能已离开房间")
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * 任一方点击「下一题 / 查看对局结果」时调用：
     * 约定一个稍后的执行时间戳并通知对方，两端到点同时切题，避免各自点击造成进度错位。
     */
    fun requestAdvance(summary: Boolean) {
        val cur = state as? PkUiState.Playing ?: return
        if (cur.result == null || cur.syncing) return
        val isLast = cur.index >= cur.questions.lastIndex
        if (summary != isLast) return
        val targetIndex = if (summary) cur.index else cur.index + 1
        val at = System.currentTimeMillis() + SYNC_LEAD_MS
        val token = sessionToken
        val payload = PkProtocol.advance(targetIndex, summary, at)
        if (writeLineInternal(payload)) {
            beginAdvance(cur, targetIndex, summary, at, token)
        } else {
            scope.launch(Dispatchers.IO) {
                if (writeLineWithRetry(payload, token)) {
                    post {
                        if (token == sessionToken) {
                            val c = state as? PkUiState.Playing ?: return@post
                            if (!c.syncing && c.result != null) {
                                beginAdvance(c, targetIndex, summary, at, token)
                            }
                        }
                    }
                } else {
                    post {
                        if (token == sessionToken) state = PkUiState.Error("发送失败，对方可能已离开房间")
                    }
                }
            }
        }
    }

    /** 收到对方发来的切题通知，校验进度一致后对齐同一时间戳 */
    private fun handleIncomingAdvance(obj: JSONObject, token: Int) {
        val adv = PkProtocol.parseAdvance(obj) ?: return
        post {
            if (token != sessionToken) return@post
            val cur = state as? PkUiState.Playing ?: return@post
            if (cur.result == null || cur.syncing) return@post
            val isLast = cur.index >= cur.questions.lastIndex
            if (adv.second != isLast) return@post
            val expected = if (adv.second) cur.index else cur.index + 1
            if (adv.first != expected) return@post
            beginAdvance(cur, adv.first, adv.second, adv.third, token)
        }
    }

    private fun beginAdvance(
        cur: PkUiState.Playing,
        index: Int,
        summary: Boolean,
        at: Long,
        token: Int
    ) {
        if (advanceRunnable != null) return
        state = cur.copy(syncing = true)
        scheduleAdvance(index, summary, at, token)
    }

    private fun scheduleAdvance(index: Int, summary: Boolean, at: Long, token: Int) {
        advanceRunnable?.let { mainHandler.removeCallbacks(it) }
        val delay = (at - System.currentTimeMillis()).coerceAtLeast(0L)
        val runnable = Runnable {
            advanceRunnable = null
            if (token != sessionToken) return@Runnable
            val cur = state as? PkUiState.Playing ?: return@Runnable
            if (!cur.syncing) return@Runnable
            state = if (summary) {
                cur.copy(summaryShown = true, syncing = false)
            } else {
                cur.copy(
                    index = index,
                    myChoice = null,
                    myMs = null,
                    result = null,
                    summaryShown = false,
                    syncing = false
                )
            }
        }
        advanceRunnable = runnable
        mainHandler.postDelayed(runnable, delay)
    }

    /** 结束当前会话并回到大厅 */
    fun backToHome() {
        sendBye()
        val token = beginSession()
        post {
            if (token == sessionToken) state = PkUiState.Home
        }
    }

    /** 离开 PK 页时释放全部连接 */
    fun close() {
        sendBye()
        beginSession()
        state = PkUiState.Home
    }

    // ------------------------------------------------------------------ 基础设施

    private fun beginSession(): Int {
        val token = tokenGenerator.incrementAndGet()
        sessionToken = token
        advanceRunnable?.let { mainHandler.removeCallbacks(it) }
        advanceRunnable = null
        cancelJobs()
        closeSockets()
        return token
    }

    private fun cancelJobs() {
        hostJob?.cancel()
        broadcastJob?.cancel()
        scanJob?.cancel()
        guestJob?.cancel()
        heartbeatJob?.cancel()
        hostJob = null
        broadcastJob = null
        scanJob = null
        guestJob = null
        heartbeatJob = null
    }

    /** 每 2 秒发送心跳保持连接活跃；发送连续失败或长时间收不到对端消息即判定真正断线 */
    private fun startHeartbeat(token: Int) {
        heartbeatJob?.cancel()
        lastPeerSeen.set(System.currentTimeMillis())
        heartbeatJob = scope.launch(Dispatchers.IO) {
            var sendFailures = 0
            while (currentCoroutineContext().isActive && token == sessionToken) {
                delay(2_000L)
                if (token != sessionToken) break
                if (System.currentTimeMillis() - lastPeerSeen.get() > 15_000L) {
                    post {
                        if (token == sessionToken) {
                            val cur = state as? PkUiState.Playing
                            if (cur != null && !isSummaryShown(cur)) {
                                state = PkUiState.Error("长时间未收到对方响应，连接已断开，可返回大厅重新联机")
                            }
                        }
                    }
                    break
                }
                if (!writeLineInternal(PkProtocol.ping())) {
                    sendFailures++
                    if (sendFailures >= 2) {
                        post {
                            if (token == sessionToken) {
                                val cur = state as? PkUiState.Playing
                                if (cur != null && !isSummaryShown(cur)) {
                                    state = PkUiState.Error("连接已断开，可返回大厅重新联机")
                                }
                            }
                        }
                        break
                    }
                } else {
                    sendFailures = 0
                }
            }
        }
    }

    private fun sendBye() {
        synchronized(writeLock) {
            if (peerWriter != null) {
                writeLineInternal(JSONObject().put("type", "bye").toString())
            }
        }
    }

    private fun closeSockets() = synchronized(writeLock) {
        runCatching { serverSocket?.close() }
        runCatching { scanSocket?.close() }
        runCatching { peerSocket?.close() }
        serverSocket = null
        scanSocket = null
        peerSocket = null
        peerReader = null
        peerWriter = null
    }

    private fun writeLineInternal(line: String): Boolean = synchronized(writeLock) {
        val writer = peerWriter ?: return false
        try {
            writer.write(line)
            writer.newLine()
            writer.flush()
            true
        } catch (e: Exception) {
            false
        }
    }

    /** 发送一条消息，失败后短暂等待并重试一次，用于区分瞬时网络波动与真正断线 */
    private suspend fun writeLineWithRetry(line: String, token: Int): Boolean {
        if (writeLineInternal(line)) return true
        delay(150)
        if (token != sessionToken) return false
        return writeLineInternal(line)
    }

    private fun isSummaryShown(p: PkUiState.Playing): Boolean =
        p.summaryShown || (p.result != null && p.result.index >= p.questions.lastIndex)

    fun localIpAddress(): String {
        return try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (nif in interfaces) {
                if (!nif.isUp || nif.isLoopback) continue
                val addresses = Collections.list(nif.inetAddresses)
                for (addr in addresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        addr.hostAddress?.let { return it }
                    }
                }
            }
            "未知"
        } catch (e: Exception) {
            "未知"
        }
    }
}
