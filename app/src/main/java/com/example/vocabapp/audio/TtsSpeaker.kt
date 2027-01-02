package com.example.vocabapp.audio

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * 系统 TextToSpeech 封装：替代原先随包内置的 44MB 单词音频。
 * 与参考项目（Recall 的 TtsManager / Figurova 的 speechSynthesis）一致，播放和读音纠错参考音
 * 都由设备系统语音引擎提供，不占用安装包体积；引擎不可用或无英语语音时静默降级。
 */
object TtsSpeaker {
    private const val INIT_TIMEOUT_MS = 4000L
    private const val SYNTH_TIMEOUT_MS = 6000L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var initState = 0 // 0 未初始化, 1 初始化中, 2 可用, -1 不可用
    private val pendingInit = ArrayList<(Boolean) -> Unit>()
    private val callbacks = ConcurrentHashMap<String, (Boolean) -> Unit>()
    private val idGen = AtomicInteger(0)

    private fun finishInit(code: Int) {
        if (initState != 1) return
        val e = engine
        if (code == TextToSpeech.SUCCESS && e != null) {
            var result = runCatching { e.setLanguage(Locale.US) }
                .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (result < TextToSpeech.LANG_AVAILABLE) {
                result = runCatching { e.setLanguage(Locale.UK) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            }
            if (result < TextToSpeech.LANG_AVAILABLE) {
                result = runCatching { e.setLanguage(Locale.ENGLISH) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            }
            initState = if (result >= TextToSpeech.LANG_AVAILABLE) 2 else -1
            if (initState == 2) {
                e.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) = dispatch(utteranceId, true)

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) = dispatch(utteranceId, false)
                    override fun onError(utteranceId: String?, errorCode: Int) =
                        dispatch(utteranceId, false)
                })
            }
        } else {
            initState = -1
        }
        val ok = initState == 2
        val listeners = pendingInit.toList()
        pendingInit.clear()
        listeners.forEach { runCatching { it(ok) } }
    }

    private fun dispatch(utteranceId: String?, success: Boolean) {
        val id = utteranceId ?: return
        val cb = callbacks.remove(id) ?: return
        mainHandler.post { runCatching { cb(success) } }
    }

    /** 初始化系统 TTS；完成后在主线回调，失败返回 false */
    fun ensureReady(context: Context, onResult: (Boolean) -> Unit) {
        val app = context.applicationContext
        mainHandler.post {
            when (initState) {
                2 -> onResult(true)
                -1 -> onResult(false)
                1 -> pendingInit.add(onResult)
                else -> {
                    initState = 1
                    pendingInit.add(onResult)
                    try {
                        engine = TextToSpeech(app) { code ->
                            mainHandler.post { finishInit(code) }
                        }
                        mainHandler.postDelayed({
                            if (initState == 1) finishInit(TextToSpeech.ERROR)
                        }, INIT_TIMEOUT_MS)
                    } catch (e: Exception) {
                        finishInit(TextToSpeech.ERROR)
                    }
                }
            }
        }
    }

    /** 朗读单词；完成或失败时回调 onFinished（主线程） */
    fun speak(context: Context, text: String, rate: Float, onFinished: () -> Unit) {
        if (text.isBlank()) {
            onFinished()
            return
        }
        ensureReady(context) { ok ->
            if (!ok) {
                onFinished()
                return@ensureReady
            }
            val e = engine
            if (e == null) {
                onFinished()
                return@ensureReady
            }
            val id = "utt_${idGen.incrementAndGet()}"
            callbacks[id] = { _ -> onFinished() }
            runCatching { e.setSpeechRate(rate.coerceIn(0.5f, 2f)) }
            val result = runCatching {
                e.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
            }.getOrDefault(TextToSpeech.ERROR)
            if (result != TextToSpeech.SUCCESS) {
                callbacks.remove(id)
                onFinished()
            }
        }
    }

    /** 用系统 TTS 合成单词音频到文件（供读音纠错生成参考音）；成功返回 true */
    suspend fun synthesizeToFile(context: Context, text: String, rate: Float, outFile: File): Boolean {
        if (text.isBlank()) return false
        val ready = withContext(Dispatchers.Main) {
            withTimeoutOrNull(INIT_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    ensureReady(context) { ok -> if (cont.isActive) cont.resume(ok) }
                }
            } ?: false
        }
        if (!ready) return false
        return withContext(Dispatchers.Main) {
            val e = engine ?: return@withContext false
            val id = "syn_${idGen.incrementAndGet()}"
            try {
                withTimeoutOrNull(SYNTH_TIMEOUT_MS) {
                    suspendCancellableCoroutine { cont ->
                        callbacks[id] = { success -> if (cont.isActive) cont.resume(success) }
                        runCatching { e.setSpeechRate(rate.coerceIn(0.5f, 2f)) }
                        val result = runCatching {
                            e.synthesizeToFile(
                                text,
                                Bundle().apply {
                                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f)
                                },
                                outFile,
                                id
                            )
                        }.getOrDefault(TextToSpeech.ERROR)
                        if (result != TextToSpeech.SUCCESS) {
                            callbacks.remove(id)
                            if (cont.isActive) cont.resume(false)
                        }
                    }
                } ?: false
            } finally {
                callbacks.remove(id)
            }
        }
    }

    /** 停止当前朗读（不触发播放结束回调，避免误恢复背景音乐） */
    fun stop() {
        callbacks.keys.filter { it.startsWith("utt_") }.forEach { callbacks.remove(it) }
        mainHandler.post { runCatching { engine?.stop() } }
    }
}
