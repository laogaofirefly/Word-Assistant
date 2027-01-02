package com.example.vocabapp.notification

import android.content.Context
import android.media.MediaDataSource
import android.media.MediaPlayer
import com.example.vocabapp.audio.TtsSpeaker
import com.example.vocabapp.data.BuiltInDictionary
import java.io.File

/**
 * 播放单词发音：优先用户上传的自定义音频，其次随包内置的真人录音（default_audio.bin），
 * 只有没有真人录音的词条（补齐词表新增词、词典外自建词）才用系统 TextToSpeech 兜底朗读。
 */
object WordAudioPlayer {
    private var player: MediaPlayer? = null

    fun play(
        context: Context,
        word: String,
        speed: Float = 1f,
        customPath: String? = null,
        onFinished: () -> Unit = {}
    ) {
        val customFile = customPath?.let { File(it) }?.takeIf { it.exists() && it.isFile }
        stop()
        if (customFile != null) {
            val ok = playSource(speed, onFinished) { mp -> mp.setDataSource(customFile.absolutePath) }
            if (!ok) onFinished()
            return
        }
        // 随包内置的真人录音（LDream 原始 MP3 片段）
        val bytes = runCatching { BuiltInDictionary.audioBytes(context, word) }.getOrNull()
        if (bytes != null && playSource(speed, onFinished) { mp ->
                mp.setDataSource(object : MediaDataSource() {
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
            }
        ) return
        // 无真人录音（或内置音频读取失败）时回退系统 TTS
        TtsSpeaker.speak(context, word.trim(), speed, onFinished)
    }

    /** 用 MediaPlayer 异步准备音源；同步准备失败返回 false（由调用方决定兜底或回调） */
    private fun playSource(speed: Float, onFinished: () -> Unit, bind: (MediaPlayer) -> Unit): Boolean {
        val mp = MediaPlayer()
        player = mp
        return try {
            bind(mp)
            mp.setOnPreparedListener { p ->
                if (speed != 1f) {
                    runCatching { p.playbackParams = p.playbackParams.setSpeed(speed) }
                }
                p.start()
            }
            mp.setOnCompletionListener { stop(); onFinished() }
            mp.setOnErrorListener { _, _, _ -> stop(); onFinished(); true }
            mp.prepareAsync()
            true
        } catch (e: Exception) {
            stop()
            false
        }
    }

    fun stop() {
        player?.runCatching { release() }
        player = null
        TtsSpeaker.stop()
    }
}
