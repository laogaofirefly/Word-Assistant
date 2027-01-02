package com.example.vocabapp.notification

import android.content.Context
import android.media.MediaPlayer
import com.example.vocabapp.audio.TtsSpeaker
import java.io.File

/** 播放单词发音：优先用户上传的自定义音频，否则使用系统 TextToSpeech 朗读（不再内置音频文件） */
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
            val mp = MediaPlayer()
            player = mp
            try {
                mp.setDataSource(customFile.absolutePath)
                mp.setOnPreparedListener { p ->
                    if (speed != 1f) {
                        runCatching { p.playbackParams = p.playbackParams.setSpeed(speed) }
                    }
                    p.start()
                }
                mp.setOnCompletionListener { stop(); onFinished() }
                mp.setOnErrorListener { _, _, _ -> stop(); onFinished(); true }
                mp.prepareAsync()
            } catch (e: Exception) {
                stop()
                onFinished()
            }
            return
        }
        // 未提供自定义音频时直接调用系统 TTS 朗读
        TtsSpeaker.speak(context, word.trim(), speed, onFinished)
    }

    fun stop() {
        player?.runCatching { release() }
        player = null
        TtsSpeaker.stop()
    }
}
