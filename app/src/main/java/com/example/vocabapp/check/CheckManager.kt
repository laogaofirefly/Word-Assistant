package com.example.vocabapp.check

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.vocabapp.data.CheckHistoryItem
import com.example.vocabapp.data.CheckWord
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

/** 单词检查会话状态 */
sealed interface CheckUiState {
    data object Idle : CheckUiState

    /** 背诵端已建房，等待检查端加入 */
    data class HostWaiting(
        val ip: String,
        val port: Int,
        val scope: String,
        val count: Int
    ) : CheckUiState

    /** 背诵端：逐词显示英文，等待检查端判定 */
    data class Reciting(
        val scope: String,
        val checkerName: String,
        val words: List<CheckWord>,
        val index: Int = 0,
        val judgements: List<CheckJudgement> = emptyList(),
        val lastJudgement: CheckJudgement? = null,
        val finished: Boolean = false
    ) : CheckUiState

    /** 检查端：扫描局域网房间 */
    data class Scanning(
        val rooms: List<CheckRoomInfo> = emptyList(),
        val scanning: Boolean = true
    ) : CheckUiState

    /** 检查端：正在连接背诵端 */
    data class Connecting(val address: String) : CheckUiState

    /** 检查端：显示英文与释义，点击正确/错误推进 */
    data class Checking(
        val scope: String,
        val reciterName: String,
        val words: List<CheckWord>,
        val index: Int = 0,
        val judgements: List<CheckJudgement> = emptyList(),
        val finished: Boolean = false
    ) : CheckUiState

    data class Error(val message: String) : CheckUiState
}

/**
 * 局域网单词检查会话管理：
 * 背诵端 = 房主（TCP 监听 + UDP 广播房间，并下发词表、接收判定、结束时回传历史记录）；
 * 检查端 = 客机（扫描/手动 IP 连接，逐词判定正确或错误）。
 */
class CheckManager(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val onFinished: (CheckHistoryItem) -> Unit
) {
    private val prefs = appContext.getSharedPreferences("check_prefs", Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val writeLock = Any()
    private val tokenGenerator = AtomicInteger(0)

    var state by mutableStateOf<CheckUiState>(CheckUiState.Idle)
        private set

    var myName by mutableStateOf(prefs.getString("name", null) ?: defaultName())
        private set

    private var sessionToken = 0
    private var hostJob: Job? = null
    private var broadcastJob: Job? = null
    private var scanJob: Job? = null
    private var guestJob: Job? = null
    private var heartbeatJob: Job? = null
    private val lastPeerSeen = AtomicLong(0L)

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var scanSocket: DatagramSocket? = null
    @Volatile private var peerSocket: Socket? = null
    @Volatile private var peerReader: BufferedReader? = null
    @Volatile private var peerWriter: BufferedWriter? = null

    fun updateName(value: String) {
        myName = value.replace("\n", " ").take(12)
    }

    private fun saveName(name: String) {
        val trimmed = name.trim().ifBlank { defaultName() }.replace("\n", " ").take(12)
        myName = trimmed
        prefs.edit().putString("name", trimmed).apply()
    }

    private fun defaultName(): String = "背诵者" + (1000 + (Math.random() * 9000).toInt())

    private fun post(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    // ------------------------------------------------------------------ 背诵端

    fun startHosting(words: List<CheckWord>, scopeLabel: String, me: String) {
        if (words.isEmpty()) {
            state = CheckUiState.Error("请先选择至少一个要检查的单词")
            return
        }
        saveName(me)
        val token = beginSession()
        val host = myName
        val ip = localIpAddress()
        state = CheckUiState.HostWaiting(ip, CheckConstants.TCP_PORT, scopeLabel, words.size)

        hostJob = scope.launch(Dispatchers.IO) {
            var localServer: ServerSocket? = null
            var localSocket: Socket? = null
            var localWriter: BufferedWriter? = null
            try {
                val server = ServerSocket()
                server.reuseAddress = true
                server.bind(InetSocketAddress(CheckConstants.TCP_PORT))
                localServer = server
                if (token != sessionToken) return@launch
                serverSocket = server
                broadcastJob = launch {
                    // 检查开始后继续广播，扫描端可见「检查中」而不是房间消失
                    broadcastRoom(token, host, scopeLabel, words.size) {
                        state is CheckUiState.Reciting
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

                val helloLine = reader.readLine() ?: throw IOException("检查端已断开连接")
                val hello = runCatching { JSONObject(helloLine) }.getOrNull()
                    ?: throw IOException("收到无法识别的内容")
                val checkerName = CheckProtocol.parseHello(hello) ?: throw IOException("设备协议不兼容")

                if (!writeLineInternal(CheckProtocol.start(host, scopeLabel, words))) {
                    throw IOException("无法下发词表")
                }
                post {
                    if (token == sessionToken) {
                        state = CheckUiState.Reciting(
                            scope = scopeLabel,
                            checkerName = checkerName,
                            words = words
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
                        "check_ping" -> writeLineInternal(CheckProtocol.pong())
                        "check_pong" -> Unit
                        "bye" -> break
                    }
                    val judgement = CheckProtocol.parseJudge(obj) ?: continue
                    val cur = state as? CheckUiState.Reciting ?: continue
                    if (cur.finished || judgement.first != cur.judgements.size) continue
                    if (judgement.first !in cur.words.indices) continue
                    val item = CheckJudgement(
                        index = judgement.first,
                        word = cur.words[judgement.first],
                        correct = judgement.second,
                        elapsedMs = judgement.third
                    )
                    val next = cur.judgements + item
                    val done = next.size >= cur.words.size
                    post {
                        if (token == sessionToken) {
                            state = CheckUiState.Reciting(
                                scope = cur.scope,
                                checkerName = cur.checkerName,
                                words = cur.words,
                                index = next.size,
                                judgements = next,
                                lastJudgement = item,
                                finished = done
                            )
                        }
                    }
                    if (done) {
                        val wrong = next.filterNot { it.correct }.map { it.word }
                        onFinished(
                            CheckHistoryItem(
                                scope = cur.scope,
                                checkerName = cur.checkerName,
                                total = cur.words.size,
                                wrong = wrong
                            )
                        )
                        // 判定已收齐，释放端口以便下次检查；检查端本地已标记完成
                        break
                    }
                }
                if (token == sessionToken) {
                    post {
                        if (token == sessionToken) {
                            val cur = state
                            if (cur is CheckUiState.Reciting && !cur.finished) {
                                state = CheckUiState.Error("检查端已离开，本次检查未完成")
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: BindException) {
                if (token == sessionToken) post {
                    if (token == sessionToken) {
                        state = CheckUiState.Error("端口 ${CheckConstants.TCP_PORT} 已被占用，请稍后重试")
                    }
                }
            } catch (e: SocketException) {
                if (token == sessionToken) post {
                    if (token == sessionToken) {
                        state = CheckUiState.Error("网络连接中断：${e.message ?: "无法建立房间"}")
                    }
                }
            } catch (e: Exception) {
                if (token == sessionToken) post {
                    if (token == sessionToken) {
                        state = CheckUiState.Error("创建检查失败：${e.message ?: "网络不可用"}")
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
        scope: String,
        count: Int,
        checkingProvider: () -> Boolean
    ) {
        val socket = try {
            DatagramSocket().apply { broadcast = true }
        } catch (e: Exception) {
            return
        }
        try {
            val targets = broadcastTargets()
            while (currentCoroutineContext().isActive && token == sessionToken) {
                val payload = CheckProtocol.room(
                    hostName, CheckConstants.TCP_PORT, scope, count, checkingProvider()
                ).toByteArray(Charsets.UTF_8)
                targets.forEach { addr ->
                    runCatching {
                        socket.send(
                            DatagramPacket(
                                payload, payload.size,
                                InetAddress.getByName(addr), CheckConstants.UDP_PORT
                            )
                        )
                    }
                }
                delay(800)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 广播失败不影响已建立的连接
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

    // ------------------------------------------------------------------ 检查端

    fun startScanning() {
        val token = beginSession()
        state = CheckUiState.Scanning(emptyList(), scanning = true)
        scanJob = scope.launch(Dispatchers.IO) {
            val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val lock = try {
                wifi?.createMulticastLock("check_discovery")?.apply {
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
                    bind(InetSocketAddress(CheckConstants.UDP_PORT))
                }
            } catch (e: Exception) {
                runCatching { lock?.release() }
                post {
                    if (token == sessionToken) {
                        state = CheckUiState.Error("无法启动局域网扫描：端口 ${CheckConstants.UDP_PORT} 被占用")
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
            val rooms = linkedMapOf<String, CheckRoomInfo>()
            val startedAt = System.currentTimeMillis()
            try {
                while (currentCoroutineContext().isActive &&
                    token == sessionToken &&
                    System.currentTimeMillis() - startedAt < 20_000L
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
                        val room = CheckProtocol.parseRoom(obj, address) ?: continue
                        rooms["$address:${room.port}:${room.hostName}"] = room.copy(updatedAt = now)
                    } catch (e: SocketTimeoutException) {
                        // 等待下一个广播包
                    }
                    val snapshot = rooms.values.sortedBy { it.hostName }
                    post {
                        if (token == sessionToken) {
                            val cur = state as? CheckUiState.Scanning ?: return@post
                            state = cur.copy(rooms = snapshot)
                        }
                    }
                }
                post {
                    if (token == sessionToken) {
                        val cur = state as? CheckUiState.Scanning ?: return@post
                        state = cur.copy(scanning = false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                post {
                    if (token == sessionToken) {
                        val cur = state as? CheckUiState.Scanning ?: return@post
                        state = cur.copy(scanning = false)
                    }
                }
            } finally {
                runCatching { socket.close() }
                if (scanSocket === socket) scanSocket = null
                runCatching { lock?.release() }
            }
        }
    }

    /** 连接背诵端；支持「IP」或「IP:端口」 */
    fun connectTo(address: String, port: Int = CheckConstants.TCP_PORT, me: String) {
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
        saveName(me)
        val token = beginSession()
        state = CheckUiState.Connecting(host)
        val guest = myName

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
                if (!writeLineInternal(CheckProtocol.hello(guest))) {
                    throw IOException("无法发送握手信息")
                }
                val line = reader.readLine() ?: throw IOException("背诵端已关闭房间")
                val obj = runCatching { JSONObject(line) }.getOrNull()
                    ?: throw IOException("收到无法识别的内容")
                val started = CheckProtocol.parseStart(obj) ?: throw IOException("房间协议不兼容")
                s.soTimeout = 0

                post {
                    if (token == sessionToken) {
                        state = CheckUiState.Checking(
                            scope = started.second,
                            reciterName = started.first,
                            words = started.third
                        )
                    }
                }
                startHeartbeat(token)

                while (true) {
                    val incoming = reader.readLine() ?: break
                    if (token != sessionToken) break
                    val msg = runCatching { JSONObject(incoming) }.getOrNull() ?: continue
                    lastPeerSeen.set(System.currentTimeMillis())
                    when (msg.optString("type")) {
                        "check_ping" -> writeLineInternal(CheckProtocol.pong())
                        "check_pong" -> Unit
                        "bye" -> break
                    }
                }
                if (token == sessionToken) {
                    post {
                        if (token == sessionToken) {
                            val cur = state
                            if (cur is CheckUiState.Checking && !cur.finished) {
                                state = CheckUiState.Error("背诵端已结束本次检查")
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocketTimeoutException) {
                if (token == sessionToken) post {
                    if (token == sessionToken) {
                        state = CheckUiState.Error("连接超时：请确认背诵端仍在等待，且双方连接同一 Wi-Fi")
                    }
                }
            } catch (e: Exception) {
                if (token == sessionToken) post {
                    if (token == sessionToken) {
                        val cur = state
                        if (cur !is CheckUiState.Error) {
                            state = CheckUiState.Error("连接失败：${e.message ?: "请确认地址正确且双方在同一 Wi-Fi"}")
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

    /** 检查端：提交本词判定并立即进入下一个单词 */
    fun submitJudgement(correct: Boolean, elapsedMs: Long) {
        val cur = state as? CheckUiState.Checking ?: return
        if (cur.finished || cur.index >= cur.words.size) return
        val index = cur.index
        val word = cur.words[index]
        val token = sessionToken
        if (writeLineInternal(CheckProtocol.judge(index, correct, elapsedMs))) {
            val item = CheckJudgement(index, word, correct, elapsedMs)
            val next = cur.judgements + item
            val done = next.size >= cur.words.size
            state = cur.copy(index = next.size, judgements = next, finished = done)
            if (done) runCatching { peerSocket?.close() }
        } else {
            // 瞬时网络波动：短暂等待后重试一次，成功则补推进，仍失败才提示断线
            scope.launch(Dispatchers.IO) {
                if (writeLineWithRetry(CheckProtocol.judge(index, correct, elapsedMs), token)) {
                    post {
                        if (token == sessionToken) {
                            val c = state as? CheckUiState.Checking ?: return@post
                            if (c.index == index && !c.finished) {
                                val item = CheckJudgement(index, word, correct, elapsedMs)
                                val next = c.judgements + item
                                val done = next.size >= c.words.size
                                state = c.copy(index = next.size, judgements = next, finished = done)
                                if (done) runCatching { peerSocket?.close() }
                            }
                        }
                    }
                } else {
                    post {
                        if (token == sessionToken) {
                            state = CheckUiState.Error("发送失败，背诵端可能已退出")
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ 会话控制

    fun backToIdle() {
        sendBye()
        val token = beginSession()
        post {
            if (token == sessionToken) state = CheckUiState.Idle
        }
    }

    fun close() {
        sendBye()
        beginSession()
        state = CheckUiState.Idle
    }

    private fun beginSession(): Int {
        val token = tokenGenerator.incrementAndGet()
        sessionToken = token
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

    /** 每 2 秒心跳保活；发送连续失败或长时间收不到对端消息即判定真正断线 */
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
                            val unfinished = when (val cur = state) {
                                is CheckUiState.Reciting -> !cur.finished
                                is CheckUiState.Checking -> !cur.finished
                                else -> false
                            }
                            if (unfinished) {
                                state = CheckUiState.Error("长时间未收到对方响应，连接已断开，可返回角色选择重试")
                            }
                        }
                    }
                    break
                }
                if (!writeLineInternal(CheckProtocol.ping())) {
                    sendFailures++
                    if (sendFailures >= 2) {
                        post {
                            if (token == sessionToken) {
                                val unfinished = when (val cur = state) {
                                    is CheckUiState.Reciting -> !cur.finished
                                    is CheckUiState.Checking -> !cur.finished
                                    else -> false
                                }
                                if (unfinished) {
                                    state = CheckUiState.Error("连接已断开，可返回角色选择重试")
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
            val writer = peerWriter ?: return@synchronized
            runCatching {
                writer.write(CheckProtocol.bye())
                writer.newLine()
                writer.flush()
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
