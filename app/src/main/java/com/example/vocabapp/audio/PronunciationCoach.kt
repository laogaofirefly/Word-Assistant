package com.example.vocabapp.audio

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import com.example.vocabapp.data.BuiltInDictionary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 一次跟读评测的分项与纠错建议 */
data class PronunciationAssessment(
    val score: Int,
    val grade: String,
    val matchScore: Int,
    val paceScore: Int,
    val clarityScore: Int,
    val userDurationMs: Long,
    val refDurationMs: Long,
    val userSyllables: Int,
    val refSyllables: Int,
    val tips: List<String>
)

private const val SAMPLE_RATE = 16000
private const val FRAME_MS = 20
private const val HOP_MS = 10
private const val CHUNK_MS = 50L
/** 等待用户开口的最长时间；这段时间内只有底噪则不评分 */
private const val MAX_WAIT_VOICE_MS = 8000L
/** 开口后最长录制时长 */
private const val MAX_SPEECH_MS = 6000L
/** 判定「真的开口」的绝对下限，高于常见麦克风底噪 */
private const val MIN_START_RMS = 0.028f
/** 开口后维持录音的较低门槛 */
private const val KEEP_VOICE_RMS = 0.015f
/** 尾部静音多久自动结束 */
private const val SILENCE_TAIL_MS = 550L
/** 至少要有这么长的有效人声才允许评分 */
private const val MIN_VOICE_MS = 220L

/**
 * 跟读录音器：16kHz 单声道 16-bit PCM。
 * 先采集 100ms 环境底噪自适应抬高门槛，必须检测到真实开口才开始计时与保留音频；
 * 始终没有开口则返回 null（不评分），开口后检测到尾部静音自动结束，最长 6 秒。
 * recordUntilSilence 为阻塞调用，必须在后台线程执行。
 */
class VoiceRecorder {
    @Volatile private var active = false
    private var record: AudioRecord? = null
    private val _hearingVoice = MutableStateFlow(false)
    val hearingVoice: StateFlow<Boolean> = _hearingVoice

    fun start(): Boolean {
        if (active) return false
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return false
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        } catch (e: Exception) {
            return false
        }
        return try {
            rec.startRecording()
            record = rec
            _hearingVoice.value = false
            active = true
            true
        } catch (e: Exception) {
            rec.runCatching { release() }
            false
        }
    }

    fun recordUntilSilence(): ShortArray? {
        val rec = record ?: return null
        val chunk = ShortArray(SAMPLE_RATE * CHUNK_MS.toInt() / 1000) // 50ms
        var data = ShortArray(SAMPLE_RATE * 3)
        var size = 0
        var noiseSum = 0f
        var noiseChunks = 0
        var startThreshold = MIN_START_RMS
        var voiceStarted = false
        var voiceStartedAt = 0L
        var consecutiveVoice = 0
        var voiceStartIndex = -1
        var voiceSamples = 0
        val start = System.nanoTime()
        var lastVoiceAt = start

        while (active) {
            val read = try {
                rec.read(chunk, 0, chunk.size)
            } catch (e: Exception) {
                break
            }
            if (read <= 0) break
            if (size + read > data.size) data = data.copyOf(data.size * 2)
            System.arraycopy(chunk, 0, data, size, read)
            size += read
            val now = System.nanoTime()
            val level = rms(chunk, read)
            val elapsed = (now - start) / 1_000_000L

            if (!voiceStarted) {
                if (noiseChunks < 2) {
                    // 前 100ms 测量底噪，避免把环境噪声误判为开口
                    noiseSum += level
                    noiseChunks++
                    startThreshold = maxOf(MIN_START_RMS, (noiseSum / noiseChunks) * 3.6f)
                } else {
                    startThreshold = maxOf(startThreshold, (noiseSum / noiseChunks) * 3.6f)
                    if (level > startThreshold) {
                        consecutiveVoice++
                        if (consecutiveVoice >= 2) {
                            voiceStarted = true
                            voiceStartedAt = now
                            _hearingVoice.value = true
                            // 保留开口前约 120ms 作为起音预卷，去掉更早的空白底噪
                            voiceStartIndex = maxOf(0, size - read - SAMPLE_RATE / 8)
                            voiceSamples = maxOf(0, size - voiceStartIndex)
                            lastVoiceAt = now
                        }
                    } else {
                        consecutiveVoice = 0
                    }
                }
                if (elapsed >= MAX_WAIT_VOICE_MS) break
            } else {
                if (level > KEEP_VOICE_RMS) {
                    lastVoiceAt = now
                    voiceSamples += read
                }
                if ((now - lastVoiceAt) / 1_000_000L > SILENCE_TAIL_MS) break
                if ((now - voiceStartedAt) / 1_000_000L >= MAX_SPEECH_MS) break
            }
        }
        _hearingVoice.value = false
        val voiceMs = voiceSamples * 1000L / SAMPLE_RATE
        if (!voiceStarted || voiceStartIndex < 0 || voiceMs < MIN_VOICE_MS) return null
        return data.copyOfRange(voiceStartIndex, size)
    }

    fun stop() {
        active = false
        _hearingVoice.value = false
        record?.runCatching {
            stop()
            release()
        }
        record = null
    }
}

/**
 * 离线读音纠错：将录音与内置标准发音解码为 PCM，提取音量包络 / 过零率 / 高频亮度，
 * 用动态时间规整（DTW）对齐后给出节奏匹配、语速、清晰度评分及具体纠错提示。
 * 不上传音频，不写入任何学习进度；纯声学对比用于纠正语速、重音节奏与吞音，
 * 音素级辨词可配合系统语音识别核对。
 */
object PronunciationCoach {

    suspend fun evaluate(
        context: Context,
        word: String,
        pcm: ShortArray,
        sampleRate: Int = SAMPLE_RATE
    ): PronunciationAssessment? = withContext(Dispatchers.Default) {
        // 有效性闸门：没开口或只是环境底噪时直接不评分，避免「没读就出分」
        if (pcm.size < sampleRate / 5) return@withContext null
        val peakShort = pcm.maxOfOrNull { abs(it.toInt()) } ?: 0
        if (peakShort < 900) return@withContext null

        val userPcm = FloatArray(pcm.size) { pcm[it] / 32768f }
        val userDurationMs = userPcm.size * 1000L / sampleRate
        val userFrames = frames(resample(userPcm, sampleRate, SAMPLE_RATE))
        if (userFrames.isEmpty()) return@withContext null
        val voicedRatio = userFrames.count { it.rms > KEEP_VOICE_RMS }.toFloat() / userFrames.size
        if (voicedRatio < 0.12f) return@withContext null

        val refBytes = runCatching { BuiltInDictionary.audioBytes(context, word) }.getOrNull()
        val decoded = refBytes?.let { decodeAudio(it) }
        val refFrames = decoded?.let { frames(resample(it.pcm, it.sampleRate, SAMPLE_RATE)) }

        val userRms = FloatArray(userFrames.size) { userFrames[it].rms }
        val userSyllables = syllablePeaks(userRms)
        val clarity = clarityScore(userRms, userPcm)
        val tips = mutableListOf<String>()

        val matchScore: Int
        val paceScore: Int
        val refDurationMs: Long
        val refSyllables: Int

        if (refFrames != null && decoded != null) {
            refDurationMs = decoded.pcm.size * 1000L / decoded.sampleRate
            refSyllables = syllablePeaks(FloatArray(refFrames.size) { refFrames[it].rms })
            val ratio = userDurationMs.toDouble() / refDurationMs.coerceAtLeast(1L)
            paceScore = (100 - abs(ln(ratio.coerceIn(0.2, 5.0))) * 110).roundToInt().coerceIn(20, 100)
            val dtw = dtwDistance(normalize(userFrames), normalize(refFrames))
            matchScore = (100 - dtw * 200).roundToInt().coerceIn(25, 100)

            when {
                ratio > 1.28 -> tips += "语速偏慢（比标准音长约 ${((ratio - 1) * 100).roundToInt()}%），试着更连贯地读出"
                ratio < 0.76 -> tips += "语速偏快（比标准音短约 ${((1 - ratio) * 100).roundToInt()}%），注意读清每个音节与词尾"
                else -> tips += "语速与标准发音接近"
            }
            if (abs(userSyllables - refSyllables) >= 2) {
                tips += "音节分段与标准音不符（约 $userSyllables 段 / 标准 $refSyllables 段），检查是否漏读"
            }
            if (matchScore < 68) {
                tips += "节奏与重音分布偏差较大，建议点「慢速」听一遍再跟读"
            }
            val tailRatio = tailEnergyRatio(userRms)
            if (tailRatio < 0.32f && userDurationMs > 500L) {
                tips += "词尾音量明显减弱，注意不要把结尾吞掉"
            }
        } else {
            refDurationMs = 0L
            refSyllables = 0
            paceScore = 70
            matchScore = 65
            tips += "该词暂无内置标准发音，仅评估录音清晰度，可点「识别核对」检查是否读对单词"
        }

        val clarityLow = clarity < 68
        if (clarityLow) tips += "声音偏小或环境杂音较多，靠近麦克风在安静处再试一次"
        val score = (matchScore * 0.50 + paceScore * 0.25 + clarity * 0.25).roundToInt().coerceIn(0, 100)
        val grade = when {
            score >= 85 -> "发音优秀"
            score >= 72 -> "发音良好"
            score >= 58 -> "继续加油"
            else -> "需要纠正"
        }
        if (tips.isEmpty() || (score >= 85 && tips.size == 1 && tips[0] == "语速与标准发音接近")) {
            tips += "节奏、语速与清晰度都很接近标准发音！"
        }
        PronunciationAssessment(
            score = score,
            grade = grade,
            matchScore = matchScore,
            paceScore = paceScore,
            clarityScore = clarity,
            userDurationMs = userDurationMs,
            refDurationMs = refDurationMs,
            userSyllables = userSyllables,
            refSyllables = refSyllables,
            tips = tips.take(3)
        )
    }

    /** 轻量文本归一化 + 编辑距离，用于系统语音识别结果与目标单词比对 */
    fun similarity(spoken: String, target: String): Double {
        val a = normalizeWord(spoken)
        val b = normalizeWord(target)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        if (a.contains(b) || b.contains(a)) return 0.85
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val tmp = dp[j]
                dp[j] = minOf(
                    dp[j] + 1,
                    dp[j - 1] + 1,
                    prev + if (a[i - 1] == b[j - 1]) 0 else 1
                )
                prev = tmp
            }
        }
        return (1.0 - dp[b.length].toDouble() / maxOf(a.length, b.length)).coerceIn(0.0, 1.0)
    }

    private fun normalizeWord(text: String): String =
        text.lowercase().replace(Regex("[^a-z' ]"), " ").trim()
            .split(Regex("\\s+")).filter { it.isNotEmpty() }
            .let { parts -> parts.lastOrNull { it.length >= 2 } ?: parts.lastOrNull() ?: "" }

    private data class DecodedAudio(val pcm: FloatArray, val sampleRate: Int)
    private data class Frame(val rms: Float, val zcr: Float, val brightness: Float)

    /** 使用 MediaExtractor + MediaCodec 将内置 MP3 解码为单声道 16kHz 浮点 PCM */
    private fun decodeAudio(bytes: ByteArray): DecodedAudio? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(object : MediaDataSource() {
                override fun getSize(): Long = bytes.size.toLong()
                override fun close() = Unit
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                    val start = position.toInt()
                    if (start >= bytes.size) return -1
                    val len = minOf(size, bytes.size - start)
                    System.arraycopy(bytes, start, buffer, offset, len)
                    return len
                }
            })
            val track = (0 until extractor.trackCount).firstOrNull { idx ->
                extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            val codec = MediaCodec.createDecoderByType(mime)
            val samples = ArrayList<Float>(4096)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                val timeoutUs = 5_000L
                var channelPos = 0
                var eos = false
                while (!eos) {
                    val inputIndex = codec.dequeueInputBuffer(timeoutUs)
                    if (inputIndex >= 0) {
                        val input = codec.getInputBuffer(inputIndex) ?: break
                        input.clear()
                        val read = extractor.readSampleData(input, 0)
                        if (read < 0) {
                            codec.queueInputBuffer(
                                inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                    var outIndex = codec.dequeueOutputBuffer(info, timeoutUs)
                    while (outIndex >= 0) {
                        if (info.size > 0) {
                            val out = codec.getOutputBuffer(outIndex)
                            if (out != null) {
                                out.order(ByteOrder.LITTLE_ENDIAN)
                                var pos = info.offset
                                val end = info.offset + info.size
                                while (pos + 1 < end) {
                                    if (channelPos % channels == 0) {
                                        samples.add(out.getShort(pos) / 32768f)
                                    }
                                    channelPos++
                                    pos += 2
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            eos = true
                            break
                        }
                        if (inputIndex < 0) break
                        outIndex = codec.dequeueOutputBuffer(info, timeoutUs)
                    }
                    if (inputIndex < 0 && outIndex < 0) break
                }
            } finally {
                codec.runCatching {
                    stop()
                    release()
                }
            }
            if (samples.isEmpty()) null else DecodedAudio(FloatArray(samples.size) { samples[it] }, srcRate)
        } catch (e: Exception) {
            null
        } finally {
            extractor.runCatching { release() }
        }
    }

    private fun resample(input: FloatArray, fromRate: Int, toRate: Int): FloatArray {
        if (fromRate == toRate || input.isEmpty()) return input
        val ratio = fromRate.toDouble() / toRate
        val len = maxOf(1, (input.size / ratio).toInt())
        return FloatArray(len) { idx ->
            val p = idx * ratio
            val i0 = minOf(input.size - 1, p.toInt())
            val i1 = minOf(input.size - 1, i0 + 1)
            val f = (p - i0).toFloat()
            input[i0] * (1f - f) + input[i1] * f
        }
    }

    private fun frames(pcm: FloatArray): List<Frame> {
        val frameLen = (SAMPLE_RATE * FRAME_MS / 1000).coerceAtLeast(64)
        val hop = (SAMPLE_RATE * HOP_MS / 1000).coerceAtLeast(32)
        val out = ArrayList<Frame>(pcm.size / hop)
        var pos = 0
        while (pos + frameLen <= pcm.size) {
            var sum = 0f
            var changes = 0
            var diff = 0f
            for (i in pos until pos + frameLen) {
                val v = pcm[i]
                sum += v * v
                if (i > pos) {
                    if ((v >= 0f) != (pcm[i - 1] >= 0f)) changes++
                    diff += abs(v - pcm[i - 1])
                }
            }
            out.add(
                Frame(
                    rms = sqrt(sum / frameLen),
                    zcr = changes.toFloat() / frameLen,
                    brightness = diff / frameLen
                )
            )
            pos += hop
        }
        return out
    }

    /** 对数压缩 RMS 后按各序列最大值归一化，使节奏形状可比而对绝对音量不敏感 */
    private fun normalize(frames: List<Frame>): List<DoubleArray> {
        val logRms = DoubleArray(frames.size) { ln(1.0 + frames[it].rms * 22.0) }
        val maxRms = logRms.maxOrNull()?.coerceAtLeast(0.001) ?: 1.0
        val maxZcr = frames.maxOfOrNull { it.zcr.toDouble() }?.coerceAtLeast(0.001) ?: 1.0
        val maxBri = frames.maxOfOrNull { it.brightness.toDouble() }?.coerceAtLeast(0.001) ?: 1.0
        return frames.mapIndexed { i, f ->
            doubleArrayOf(
                logRms[i] / maxRms,
                f.zcr / maxZcr,
                sqrt(f.brightness.toDouble()) / sqrt(maxBri)
            )
        }
    }

    /** 能量包络局部峰计数，粗略估计音节数 */
    private fun syllablePeaks(rms: FloatArray): Int {
        if (rms.size < 5) return 1
        val smooth = FloatArray(rms.size) { i ->
            var s = 0f
            var n = 0
            for (j in maxOf(0, i - 2)..minOf(rms.size - 1, i + 2)) {
                s += rms[j]
                n++
            }
            s / n
        }
        val threshold = (smooth.maxOrNull() ?: 0f) * 0.22f
        var count = 0
        var lastPeak = -12
        for (i in 1 until smooth.size - 1) {
            if (smooth[i] > threshold && smooth[i] >= smooth[i - 1] &&
                smooth[i] > smooth[i + 1] && i - lastPeak >= 12
            ) {
                count++
                lastPeak = i
            }
        }
        return count.coerceAtLeast(1)
    }

    private fun clarityScore(rms: FloatArray, pcm: FloatArray): Int {
        if (pcm.isEmpty()) return 0
        val peak = rms.maxOrNull() ?: 0f
        val voicedRatio = rms.count { it > KEEP_VOICE_RMS }.toFloat() / rms.size
        var penalty = 0
        if (peak < 0.045f) penalty += 28
        else if (peak < 0.09f) penalty += 12
        if (voicedRatio < 0.35f) penalty += 20
        else if (voicedRatio > 0.95f) penalty += 8
        if (pcm.count { abs(it) > 32000 } > pcm.size / 200) penalty += 10
        return (100 - penalty).coerceIn(20, 100)
    }

    private fun tailEnergyRatio(rms: FloatArray): Float {
        val tail = rms.takeLast(maxOf(3, rms.size / 4))
        val head = rms.take(maxOf(3, rms.size / 2))
        val tailAvg = tail.average().toFloat()
        val headAvg = head.average().toFloat()
        return if (headAvg <= 0.0001f) 1f else tailAvg / headAvg
    }

    private fun dtwDistance(a: List<DoubleArray>, b: List<DoubleArray>): Double {
        val n = a.size
        val m = b.size
        if (n == 0 || m == 0) return 1.0
        val prev = DoubleArray(m + 1) { Double.POSITIVE_INFINITY }
        val curr = DoubleArray(m + 1) { Double.POSITIVE_INFINITY }
        prev[0] = 0.0
        for (i in 1..n) {
            curr[0] = Double.POSITIVE_INFINITY
            for (j in 1..m) {
                var d = 0.0
                for (k in 0..2) {
                    val diff = a[i - 1][k] - b[j - 1][k]
                    d += diff * diff * when (k) {
                        0 -> 1.3
                        1 -> 0.9
                        else -> 0.6
                    }
                }
                curr[j] = d + minOf(prev[j], curr[j - 1], prev[j - 1])
            }
            for (j in 0..m) prev[j] = curr[j]
        }
        return sqrt(prev[m] / (n + m))
    }
}

private fun rms(buf: ShortArray, len: Int): Float {
    if (len <= 0) return 0f
    var sum = 0.0
    for (i in 0 until len) {
        val v = buf[i] / 32768.0
        sum += v * v
    }
    return sqrt(sum / len).toFloat()
}
