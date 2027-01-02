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
import java.io.File
import java.nio.ByteOrder
import java.util.Arrays
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** 固定评分基准：不再提供多档严格度设定 */
private const val TONE_CENTER = 0.85
private const val RHYTHM_CENTER = 0.55
private const val PASS_LINE = 55

/** 一次跟读评测的分项与纠错建议 */
data class PronunciationAssessment(
    val score: Int,
    val matchScore: Int,
    val toneScore: Int,
    val rhythmScore: Int,
    val paceScore: Int,
    val clarityScore: Int,
    val passLine: Int,
    val passed: Boolean,
    val worstSegment: Int,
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
        val result = if (!voiceStarted || voiceStartIndex < 0 || voiceMs < MIN_VOICE_MS) null
        else data.copyOfRange(voiceStartIndex, size)
        // 录制缓冲立即清零，手机内不保留任何录音残留
        chunk.fill(0)
        data.fill(0)
        return result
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
 * 离线读音纠错：将录音与标准发音参考解码为 PCM，提取音量包络 / 过零率 / 高频亮度，
 * 用动态时间规整（DTW）对齐后给出节奏匹配、语速、清晰度评分及具体纠错提示。
 * 参考音优先使用随包内置的真人录音（default_audio.bin），缺失时由设备 TextToSpeech 实时合成兜底。
 * 录音只在内存中即时分析，评测结束后立即丢弃：不写文件、不缓存、不上传，也不写入学习进度；
 * 纯声学对比用于纠正语速、重音节奏与吞音，音素级辨词可配合系统语音识别核对。
 */
object PronunciationCoach {
    private val referenceCache = ConcurrentHashMap<String, DecodedAudio>()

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
        // 裁掉首尾静音：避免空白帧污染 MFCC 均值方差和 DTW 对齐
        val userActive = trimSilence(resample(userPcm, sampleRate, SAMPLE_RATE))
        val activeDurationMs = userActive.size * 1000L / SAMPLE_RATE
        val userFrames = frames(userActive)
        if (userFrames.isEmpty()) return@withContext null
        val voicedRatio = userFrames.count { it.rms > KEEP_VOICE_RMS }.toFloat() / userFrames.size
        if (voicedRatio < 0.12f) return@withContext null
        val userMfcc = normalizeMfcc(mfcc(userActive))

        val decoded = runCatching { loadReferenceAudio(context, word) }.getOrNull()
        val refActive = decoded?.let { trimSilence(resample(it.pcm, it.sampleRate, SAMPLE_RATE)) }
        val refFrames = refActive?.let { frames(it) }
        val refMfcc = refActive?.let { normalizeMfcc(mfcc(it)) }

        val userRms = FloatArray(userFrames.size) { userFrames[it].rms }
        val userSyllables = syllablePeaks(userRms)
        val clarity = clarityScore(userRms, userActive)
        val tips = mutableListOf<String>()

        val matchScore: Int
        val toneScore: Int
        val rhythmScore: Int
        val paceScore: Int
        val refDurationMs: Long
        val refSyllables: Int
        var worstSegment = -1

        if (refActive != null && refFrames != null && refMfcc != null &&
            refMfcc.isNotEmpty() && userMfcc.isNotEmpty()
        ) {
            refDurationMs = refActive.size * 1000L / SAMPLE_RATE
            refSyllables = syllablePeaks(FloatArray(refFrames.size) { refFrames[it].rms })
            val ratio = activeDurationMs.toDouble() / refDurationMs.coerceAtLeast(1L)
            paceScore = (100 - abs(ln(ratio.coerceIn(0.2, 5.0))) * 110).roundToInt().coerceIn(0, 100)

            val envelopeDist = dtwDistance(normalize(userFrames), normalize(refFrames))
            val mfccDist = dtwDistance(userMfcc, refMfcc)
            val segment = dtwAlignment(userMfcc, refMfcc)
            worstSegment = segment.worstSegment

            // 距离→分数用 S 形曲线：接近标准音时宽松、明显偏离时快速衰减，避免线性分数虚高
            toneScore = sigmoidScore(mfccDist, TONE_CENTER, 4.2)
            rhythmScore = sigmoidScore(envelopeDist, RHYTHM_CENTER, 5.0)
            var combined = (toneScore * 0.65 + rhythmScore * 0.35).roundToInt().coerceIn(0, 100)
            // 分段一票否决：词首/词中/词尾任何一段严重不符时压到通过线以下
            if (segment.worstDistance > TONE_CENTER * 1.45) {
                combined = minOf(combined, PASS_LINE - 3)
            }
            matchScore = combined

            when {
                matchScore < PASS_LINE ->
                    tips += "读音与目标词差异明显，可能不是「$word」，请点「核对是否读对」确认"
                matchScore < PASS_LINE + 13 ->
                    tips += "音色与节奏偏差较大，建议点「慢速」听一遍再逐音节跟读"
                else ->
                    tips += "音色与节奏较接近标准发音，可点「核对是否读对」做最终确认"
            }
            when (worstSegment) {
                0 -> tips += "词首部分偏差最大，注意开头的辅音与元音"
                1 -> tips += "词中部分偏差最大，注意中间的元音与重音位置"
                2 -> tips += "词尾部分偏差最大，注意结尾辅音不要漏读或吞掉"
            }
            when {
                ratio > 1.28 -> tips += "语速偏慢（比标准音长约 ${((ratio - 1) * 100).roundToInt()}%），试着更连贯地读出"
                ratio < 0.76 -> tips += "语速偏快（比标准音短约 ${((1 - ratio) * 100).roundToInt()}%），注意读清每个音节"
                else -> tips += "语速与标准发音接近"
            }
            if (abs(userSyllables - refSyllables) >= 2) {
                tips += "音节分段与标准音不符（约 $userSyllables 段 / 标准 $refSyllables 段），检查是否漏读"
            }
            val tailRatio = tailEnergyRatio(userRms)
            if (tailRatio < 0.32f && activeDurationMs > 500L) {
                tips += "词尾音量明显减弱，注意不要把结尾吞掉"
            }
        } else {
            refDurationMs = 0L
            refSyllables = 0
            toneScore = 0
            rhythmScore = 0
            paceScore = 70
            matchScore = 0
            tips += "该词暂无可用标准发音，无法做音色比对，请点「核对是否读对」检查读音"
        }

        if (clarity < 68) tips += "声音偏小或环境杂音较多，靠近麦克风在安静处再试一次"
        // 总分构成：音色/节奏匹配 60% + 语速 15% + 清晰度 25%
        val score = (matchScore * 0.60 + paceScore * 0.15 + clarity * 0.25).roundToInt().coerceIn(0, 100)
        val passed = matchScore >= PASS_LINE && score >= PASS_LINE - 8
        PronunciationAssessment(
            score = score,
            matchScore = matchScore,
            toneScore = toneScore,
            rhythmScore = rhythmScore,
            paceScore = paceScore,
            clarityScore = clarity,
            passLine = PASS_LINE,
            passed = passed,
            worstSegment = worstSegment,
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

    /** 取标准发音参考音（内存缓存，最多 64 个词）：优先内置真人录音，缺失时用系统 TTS 合成 */
    private suspend fun loadReferenceAudio(context: Context, word: String): DecodedAudio? {
        val text = word.trim()
        val key = text.lowercase(Locale.US)
        if (key.isEmpty()) return null
        referenceCache[key]?.let { return it }
        val bytes = runCatching { BuiltInDictionary.audioBytes(context, text) }.getOrNull()
            ?: run {
                val file = File(context.cacheDir, "tts_ref_${key.hashCode()}.wav")
                val ok = runCatching { TtsSpeaker.synthesizeToFile(context, text, 1f, file) }
                    .getOrDefault(false)
                val data = if (ok && file.exists() && file.length() > 0) {
                    runCatching { file.readBytes() }.getOrNull()
                } else {
                    null
                }
                runCatching { file.delete() }
                data
            }
        val decoded = bytes?.let { decodeAudio(it) } ?: return null
        if (referenceCache.size >= 64) referenceCache.clear()
        referenceCache[key] = decoded
        return decoded
    }

    /** 解码音频字节：优先按 WAV(PCM) 解析（系统 TTS 合成输出），否则交给 MediaExtractor 解码 */
    private fun decodeAudio(bytes: ByteArray): DecodedAudio? =
        decodeWav(bytes) ?: decodeCompressedAudio(bytes)

    /** 解析标准 RIFF/WAVE PCM（8/16 bit）为单声道浮点 PCM */
    private fun decodeWav(bytes: ByteArray): DecodedAudio? {
        if (bytes.size < 44) return null
        if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
            bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte() ||
            bytes[8] != 'W'.code.toByte() || bytes[9] != 'A'.code.toByte() ||
            bytes[10] != 'V'.code.toByte() || bytes[11] != 'E'.code.toByte()
        ) return null
        fun le16(p: Int): Int = (bytes[p].toInt() and 0xFF) or ((bytes[p + 1].toInt() and 0xFF) shl 8)
        fun le32(p: Int): Int = (bytes[p].toInt() and 0xFF) or
            ((bytes[p + 1].toInt() and 0xFF) shl 8) or
            ((bytes[p + 2].toInt() and 0xFF) shl 16) or
            ((bytes[p + 3].toInt() and 0xFF) shl 24)

        var pos = 12
        var audioFormat = 0
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1
        var dataSize = 0
        while (pos + 8 <= bytes.size) {
            val chunk = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = le32(pos + 4)
            val body = pos + 8
            if (chunkSize < 0) return null
            when (chunk) {
                "fmt " -> if (body + 16 <= bytes.size) {
                    audioFormat = le16(body)
                    channels = le16(body + 2)
                    sampleRate = le32(body + 4)
                    bitsPerSample = le16(body + 14)
                }
                "data" -> {
                    dataOffset = body
                    dataSize = minOf(chunkSize, bytes.size - body)
                    if (dataSize > 0) break
                }
            }
            pos = body + chunkSize + (chunkSize and 1)
        }
        if (audioFormat != 1 || channels <= 0 || sampleRate <= 0 ||
            bitsPerSample != 8 && bitsPerSample != 16 || dataOffset < 0 || dataSize <= 0
        ) return null
        val bytesPerSample = bitsPerSample / 8
        val frameSize = bytesPerSample * channels
        val frameCount = dataSize / frameSize
        if (frameCount <= 0) return null
        val pcm = FloatArray(frameCount)
        for (i in 0 until frameCount) {
            val base = dataOffset + i * frameSize
            var sum = 0f
            for (c in 0 until channels) {
                val p = base + c * bytesPerSample
                val v = if (bitsPerSample == 16) {
                    val raw = (bytes[p].toInt() and 0xFF) or (bytes[p + 1].toInt() shl 8)
                    raw.toShort().toFloat() / 32768f
                } else {
                    ((bytes[p].toInt() and 0xFF) - 128).toFloat() / 128f
                }
                sum += v
            }
            pcm[i] = sum / channels
        }
        return DecodedAudio(pcm, sampleRate)
    }

    /** 使用 MediaExtractor + MediaCodec 将 MP3/其他压缩音频解码为单声道浮点 PCM */
    private fun decodeCompressedAudio(bytes: ByteArray): DecodedAudio? {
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

    private const val FFT_SIZE = 512
    private const val MFCC_WIN = 320
    private const val MFCC_HOP = 160
    private const val MEL_FILTERS = 22
    private const val MFCC_DIM = 12

    private val melFilterBank: Array<DoubleArray> by lazy {
        val low = hzToMel(80.0)
        val high = hzToMel(7600.0)
        val points = DoubleArray(MEL_FILTERS + 2) { i ->
            melToHz(low + (high - low) * i / (MEL_FILTERS + 1))
        }
        val bins = DoubleArray(points.size) { i -> points[i] * FFT_SIZE / SAMPLE_RATE }
        Array(MEL_FILTERS) { m ->
            DoubleArray(FFT_SIZE / 2 + 1) { k ->
                val left = bins[m]
                val center = bins[m + 1]
                val right = bins[m + 2]
                when {
                    k < left || k > right -> 0.0
                    k <= center -> if (center > left) (k - left) / (center - left) else 0.0
                    else -> if (right > center) (right - k) / (right - center) else 0.0
                }
            }
        }
    }

    private fun hzToMel(hz: Double): Double = 2595.0 * log10(1.0 + hz / 700.0)
    private fun melToHz(mel: Double): Double = 700.0 * (10.0.pow(mel / 2595.0) - 1.0)

    /** 12 维 MFCC：Hamming 窗 + 512 点 FFT + 22 个 Mel 三角滤波 + DCT，反映音色与共振峰 */
    private fun mfcc(pcm: FloatArray): List<DoubleArray> {
        if (pcm.size < MFCC_WIN) return emptyList()
        val out = ArrayList<DoubleArray>(pcm.size / MFCC_HOP)
        val re = DoubleArray(FFT_SIZE)
        val im = DoubleArray(FFT_SIZE)
        val logEnergies = DoubleArray(MEL_FILTERS)
        var pos = 0
        while (pos + MFCC_WIN <= pcm.size) {
            for (i in 0 until MFCC_WIN) {
                val win = 0.54 - 0.46 * cos(2.0 * PI * i / (MFCC_WIN - 1))
                re[i] = pcm[pos + i].toDouble() * win
            }
            Arrays.fill(re, MFCC_WIN, FFT_SIZE, 0.0)
            Arrays.fill(im, 0.0)
            fft(re, im)
            for (m in 0 until MEL_FILTERS) {
                var sum = 0.0
                val filter = melFilterBank[m]
                for (k in 1 until filter.size) {
                    if (filter[k] != 0.0) sum += filter[k] * (re[k] * re[k] + im[k] * im[k])
                }
                logEnergies[m] = ln(maxOf(1e-10, sum))
            }
            val cep = dct(logEnergies, MFCC_DIM + 1)
            // c0 是总能量（已由包络特征覆盖），取 c1..c12
            out.add(DoubleArray(MFCC_DIM) { cep[it + 1] })
            pos += MFCC_HOP
        }
        return out
    }

    /** 倒谱均值方差归一化：消除说话人音量、麦克风增益差异，只保留音色形状 */
    private fun normalizeMfcc(seq: List<DoubleArray>): List<DoubleArray> {
        if (seq.isEmpty()) return emptyList()
        val mean = DoubleArray(MFCC_DIM)
        val variance = DoubleArray(MFCC_DIM)
        for (f in seq) for (k in 0 until MFCC_DIM) mean[k] += f[k]
        for (k in 0 until MFCC_DIM) mean[k] = mean[k] / seq.size
        for (f in seq) {
            for (k in 0 until MFCC_DIM) {
                val d = f[k] - mean[k]
                variance[k] += d * d
            }
        }
        for (k in 0 until MFCC_DIM) variance[k] = sqrt(variance[k] / seq.size)
        return seq.map { f ->
            DoubleArray(MFCC_DIM) { k -> (f[k] - mean[k]) / maxOf(0.05, variance[k]) }
        }
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenRe = cos(ang)
            val wLenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wr = 1.0
                var wi = 0.0
                val half = len / 2
                for (k in 0 until half) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + half] * wr - im[i + k + half] * wi
                    val vIm = re[i + k + half] * wi + im[i + k + half] * wr
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + half] = uRe - vRe
                    im[i + k + half] = uIm - vIm
                    val nextWr = wr * wLenRe - wi * wLenIm
                    wi = wr * wLenIm + wi * wLenRe
                    wr = nextWr
                }
                i += len
            }
            len *= 2
        }
    }

    private fun dct(input: DoubleArray, dim: Int): DoubleArray {
        val n = input.size
        return DoubleArray(dim) { k ->
            var sum = 0.0
            for (i in 0 until n) {
                sum += input[i] * cos(PI * k * (2.0 * i + 1) / (2.0 * n))
            }
            sum * (if (k == 0) sqrt(1.0 / n) else sqrt(2.0 / n))
        }
    }

    private fun dtwDistance(a: List<DoubleArray>, b: List<DoubleArray>): Double {
        val n = a.size
        val m = b.size
        if (n == 0 || m == 0) return 2.0
        val dim = minOf(a[0].size, b[0].size)
        val weight = 1.0 / dim.coerceAtLeast(1)
        val prev = DoubleArray(m + 1) { Double.POSITIVE_INFINITY }
        val curr = DoubleArray(m + 1) { Double.POSITIVE_INFINITY }
        prev[0] = 0.0
        for (i in 1..n) {
            curr[0] = Double.POSITIVE_INFINITY
            for (j in 1..m) {
                var d = 0.0
                for (k in 0 until dim) {
                    val diff = a[i - 1][k] - b[j - 1][k]
                    d += diff * diff
                }
                curr[j] = d * weight + minOf(prev[j], curr[j - 1], prev[j - 1])
            }
            for (j in 0..m) prev[j] = curr[j]
        }
        return sqrt(prev[m] / (n + m))
    }

    private data class SegmentAlignment(val worstSegment: Int, val worstDistance: Double)

    /** 通过 DTW 回溯路径把录音分为词首/词中/词尾三段，找出偏差最大的一段 */
    private fun dtwAlignment(a: List<DoubleArray>, b: List<DoubleArray>): SegmentAlignment {
        val n = a.size
        val m = b.size
        if (n < 6 || m == 0) return SegmentAlignment(-1, 0.0)
        val dim = minOf(a[0].size, b[0].size)
        val weight = 1.0 / dim.coerceAtLeast(1)
        val prev = DoubleArray(m + 1) { Double.POSITIVE_INFINITY }
        val curr = DoubleArray(m + 1) { Double.POSITIVE_INFINITY }
        val back = Array(n + 1) { IntArray(m + 1) }
        prev[0] = 0.0
        for (i in 1..n) {
            curr[0] = Double.POSITIVE_INFINITY
            for (j in 1..m) {
                val d = frameDistance(a[i - 1], b[j - 1], dim, weight)
                val diag = prev[j - 1]
                val up = prev[j]
                val left = curr[j - 1]
                val best = minOf(diag, up, left)
                curr[j] = d + best
                back[i][j] = when {
                    best == diag -> 0
                    best == up -> 1
                    else -> 2
                }
            }
            for (j in 0..m) prev[j] = curr[j]
        }
        val costs = DoubleArray(n)
        var i = n
        var j = m
        while (i > 0 && j > 0) {
            costs[i - 1] = sqrt(frameDistance(a[i - 1], b[j - 1], dim, weight))
            when (back[i][j]) {
                0 -> { i--; j-- }
                1 -> i--
                else -> j--
            }
        }
        var worstSeg = 0
        var worstAvg = 0.0
        for (s in 0 until 3) {
            val from = s * n / 3
            val to = (s + 1) * n / 3
            var sum = 0.0
            for (idx in from until to) sum += costs[idx]
            val avg = sum / maxOf(1, to - from)
            if (avg > worstAvg) {
                worstAvg = avg
                worstSeg = s
            }
        }
        return SegmentAlignment(worstSeg, worstAvg)
    }

    private fun frameDistance(a: DoubleArray, b: DoubleArray, dim: Int, weight: Double): Double {
        var sum = 0.0
        for (k in 0 until dim) {
            val diff = a[k] - b[k]
            sum += diff * diff
        }
        return sum * weight
    }

    /** S 形距离→分数映射：dist=center 时 50 分，明显小于 center 趋近 100，大于则快速下降 */
    private fun sigmoidScore(dist: Double, center: Double, slope: Double): Int =
        (100.0 / (1.0 + exp((dist - center) * slope))).roundToInt().coerceIn(0, 100)

    /** 按 10ms 窗口去除首尾静音，保留 30ms 余量，避免空白帧干扰特征统计 */
    private fun trimSilence(pcm: FloatArray): FloatArray {
        if (pcm.size < SAMPLE_RATE / 10) return pcm
        val hop = SAMPLE_RATE / 100
        val levels = ArrayList<Float>(pcm.size / hop)
        var pos = 0
        while (pos + hop <= pcm.size) {
            var sum = 0f
            for (i in pos until pos + hop) sum += pcm[i] * pcm[i]
            levels.add(sqrt(sum / hop))
            pos += hop
        }
        if (levels.isEmpty()) return pcm
        val threshold = maxOf(0.006f, (levels.maxOrNull() ?: 0f) * 0.12f)
        val first = levels.indexOfFirst { it > threshold }
        val last = levels.indexOfLast { it > threshold }
        if (first < 0 || last <= first) return pcm
        val start = maxOf(0, (first - 3) * hop)
        val end = minOf(pcm.size, (last + 4) * hop)
        return if (end - start < SAMPLE_RATE / 8) pcm else pcm.copyOfRange(start, end)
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
