package com.example.vocabapp.notification

import android.content.Context
import android.media.MediaDataSource
import android.media.MediaPlayer
import com.example.vocabapp.data.BuiltInDictionary

/** 播放内置词库的单词发音（直接从内存字节解码 MP3，无需写临时文件） */
object WordAudioPlayer {
    private var player: MediaPlayer? = null

    fun play(context: Context, word: String, speed: Float = 1f, onFinished: () -> Unit = {}) {
        val bytes = BuiltInDictionary.audioBytes(context, word)
        stop()
        if (bytes == null) {
            onFinished()
            return
        }
        val mp = MediaPlayer()
        player = mp
        try {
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
