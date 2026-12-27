package com.example.vocabapp.notification

import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 应用内背景音乐播放器（顺序播放 / 列表循环 / 单曲循环），随 Activity 生命周期暂停与恢复。
 * 所有曲目均为已复制到应用私有目录的本地文件，因此删除手机原文件不影响播放。
 *
 * 暂停分两类且互不干扰：Activity 进后台（activityPaused）与单词发音临时让路（wordPaused），
 * 避免切回前台或单词播完时误恢复 / 不恢复。
 */
object BackgroundMusicPlayer {
    enum class PlayMode(val key: String, val label: String) {
        SEQUENTIAL("sequential", "顺序播放"),
        LOOP("loop", "列表循环"),
        SINGLE("single", "单曲循环");

        companion object {
            fun fromKey(key: String): PlayMode = entries.firstOrNull { it.key == key } ?: LOOP
        }
    }

    /** 当前实际播放曲目下标（自动切歌时同步更新，UI 可读取） */
    var activeIndex by mutableStateOf(0)
        private set

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var tracks: List<String> = emptyList()
    private var mode: PlayMode = PlayMode.LOOP
    private var enabled: Boolean = false
    private var activityPaused: Boolean = false
    private var wordPaused: Boolean = false
    /** 顺序播放播到列表末尾后的停止状态，避免回到前台又重播最后一首 */
    private var sequentialFinished: Boolean = false

    /** 设置页改动后调用：按新的列表 / 当前曲目 / 模式 / 开关重新配置 */
    fun configure(
        paths: List<String>,
        index: Int,
        playMode: PlayMode,
        isEnabled: Boolean
    ) {
        val previousPath = tracks.getOrNull(activeIndex)
        val wasEnabled = enabled
        val newEnabled = isEnabled && paths.isNotEmpty()
        val newIndex = index.coerceIn(0, (paths.size - 1).coerceAtLeast(0))
        val newPath = paths.getOrNull(newIndex)
        tracks = paths
        mode = playMode
        enabled = newEnabled
        activeIndex = newIndex
        sequentialFinished = false
        if (!newEnabled) {
            releasePlayer()
            return
        }
        // 同一首歌仍在播放（如新增曲目、切换模式、仅保存设置）时不打断当前播放
        if (wasEnabled && player != null && previousPath == newPath && !activityPaused && !wordPaused) return
        if (activityPaused || wordPaused) {
            releasePlayer()
            return
        }
        startCurrent()
    }

    /** 单词发音开始前临时让路 */
    fun pauseForWord() {
        wordPaused = true
        pausePlayer()
    }

    /** 单词发音结束后恢复（若 App 仍在后台则保持暂停） */
    fun resumeAfterWord() {
        wordPaused = false
        if (activityPaused) return
        resumeIfNeeded()
    }

    /** Activity 进入后台：暂停并停止自动切歌 */
    fun pauseForBackground() {
        activityPaused = true
        pausePlayer()
    }

    /** Activity 回到前台：恢复播放（若仍在播放单词则等待单词播完） */
    fun resumeFromBackground() {
        activityPaused = false
        if (wordPaused) return
        resumeIfNeeded()
    }

    /** 彻底停止并清空播放列表（清空音乐 / 退出时） */
    fun stop() {
        enabled = false
        wordPaused = false
        sequentialFinished = false
        tracks = emptyList()
        releasePlayer()
    }

    private fun resumeIfNeeded() {
        if (!enabled || sequentialFinished) return
        val mp = player
        if (mp == null) {
            startCurrent()
            return
        }
        runCatching { if (!mp.isPlaying) mp.start() }
    }

    private fun pausePlayer() {
        runCatching { player?.takeIf { it.isPlaying }?.pause() }
    }

    private fun startCurrent() {
        releasePlayer()
        val path = tracks.getOrNull(activeIndex) ?: return
        try {
            val mp = MediaPlayer()
            player = mp
            mp.setDataSource(path)
            mp.setVolume(0.35f, 0.35f)
            mp.setOnCompletionListener { onTrackCompleted() }
            mp.setOnErrorListener { _, _, _ ->
                onTrackCompleted()
                true
            }
            // 异步准备，避免打开软件或切换曲目时阻塞主线程造成卡顿
            mp.setOnPreparedListener {
                if (player == mp && enabled && !activityPaused && !wordPaused) {
                    mp.start()
                } else {
                    mp.release()
                    if (player == mp) player = null
                }
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            releasePlayer()
        }
    }

    private fun onTrackCompleted() {
        handler.post {
            if (!enabled) return@post
            when (mode) {
                PlayMode.SINGLE -> {
                    runCatching {
                        player?.seekTo(0)
                        player?.start()
                    }
                }

                PlayMode.SEQUENTIAL -> {
                    if (activeIndex + 1 < tracks.size) {
                        activeIndex += 1
                        startCurrent()
                    } else {
                        sequentialFinished = true
                        releasePlayer()
                    }
                }

                PlayMode.LOOP -> {
                    if (tracks.isNotEmpty()) {
                        activeIndex = (activeIndex + 1) % tracks.size
                        startCurrent()
                    }
                }
            }
        }
    }

    private fun releasePlayer() {
        val mp = player
        player = null
        if (mp != null) {
            runCatching { mp.setOnCompletionListener(null) }
            runCatching { mp.setOnErrorListener(null) }
            runCatching { mp.release() }
        }
    }
}
