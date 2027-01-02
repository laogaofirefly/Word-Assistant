package com.example.vocabapp.notification

import android.content.Context
import android.media.MediaDataSource
import android.media.MediaPlayer
import com.example.vocabapp.data.BuiltInDictionary
import java.io.File

/** 播放单词发音：优先用户上传的自定义音频，否则从内置词库内存字节解码 MP3 */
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
        val bytes = if (customFile == null) BuiltInDictionary.audioBytes(context, word) else null
        stop()
        if (customFile == null && bytes == null) {
            onFinished()
            return
        }
        val mp = MediaPlayer()
        player = mp
        try {
            if (customFile != null) {
                mp.setDataSource(customFile.absolutePath)
            } else {
                val audio = bytes ?: run { stop(); onFinished(); return }
                mp.setDataSource(object : MediaDataSource() {
                    override fun getSize(): Long = audio.size.toLong()

                    override fun close() = Unit

                    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                        val start = position.toInt()
                        if (start >= audio.size) return -1
                        val len = minOf(size, audio.size - start)
                        System.arraycopy(audio, start, buffer, offset, len)
                        return len
                    }
                })
            }
            mp.setOnPreparedListener { player ->
                if (speed != 1f) {
                    runCatching {
                        player.playbackParams = player.playbackParams.setSpeed(speed)
                    }
                }
                player.start()
            }
            mp.setOnCompletionListener { stop(); onFinished() }
            mp.setOnErrorListener { _, _, _ -> stop(); onFinished(); true }
            mp.prepareAsync()
        } catch (e: Exception) {
            stop()
            onFinished()
        }
    }

    fun stop() {
        player?.runCatching { release() }
        player = null
    }
}
