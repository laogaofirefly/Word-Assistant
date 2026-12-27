package com.example.vocabapp.notification

import android.media.MediaPlayer

/** 应用内循环背景音乐播放，随 Activity 生命周期暂停/恢复 */
object BackgroundMusicPlayer {
    private var player: MediaPlayer? = null
    private var playingPath: String? = null

    fun play(path: String) {
        if (playingPath == path && player != null) {
            resume()
            return
        }
        stop()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(path)
                isLooping = true
                setVolume(0.35f, 0.35f)
                prepare()
                start()
            }
            player = mp
            playingPath = path
        } catch (e: Exception) {
            stop()
        }
    }

    fun pause() {
        try {
            player?.takeIf { it.isPlaying }?.pause()
        } catch (e: Exception) {
            // 忽略释放后的状态异常
        }
    }

    fun resume() {
        try {
            player?.takeIf { !it.isPlaying }?.start()
        } catch (e: Exception) {
            // 忽略释放后的状态异常
        }
    }

    fun stop() {
        try {
            player?.release()
        } catch (e: Exception) {
            // 忽略释放异常
        }
        player = null
        playingPath = null
    }
}
