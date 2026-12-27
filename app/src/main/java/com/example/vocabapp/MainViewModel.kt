package com.example.vocabapp

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vocabapp.data.AppPrefsRepository
import com.example.vocabapp.data.AppSettings
import com.example.vocabapp.data.BuiltInDictionary
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.DeckRepository
import com.example.vocabapp.data.ImportOutcome
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.ProgressRepository
import com.example.vocabapp.data.PushSettings
import com.example.vocabapp.data.SettingsRepository
import com.example.vocabapp.notification.BackgroundMusicPlayer
import com.example.vocabapp.notification.ReviewNotifier
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DeckRepository(application)
    private val progressRepository = ProgressRepository(application)
    private val settingsRepository = SettingsRepository(application)
    private val appPrefsRepository = AppPrefsRepository(application)

    val decks = mutableStateOf<List<Deck>>(emptyList())
    val progress = mutableStateOf<Map<String, ProgressRecord>>(emptyMap())
    val pushSettings = mutableStateOf(PushSettings())
    val appSettings = mutableStateOf(AppSettings())
    val message = mutableStateOf<String?>(null)
    val isBusy = mutableStateOf(false)

    init {
        refresh()
    }

    fun refresh() = viewModelScope.launch {
        reloadDecks()
        progress.value = progressRepository.load()
        pushSettings.value = settingsRepository.load()
        appSettings.value = appPrefsRepository.load()
        ReviewNotifier.ensureDailyAlarm(getApplication(), pushSettings.value)
        applyMusic()
    }

    fun updateFontScale(scale: Float) = saveAppSettings(appSettings.value.copy(fontScale = scale))

    fun setBackgroundImage(uri: Uri) = viewModelScope.launch {
        val path = appPrefsRepository.saveImage(uri)
        if (path == null) {
            message.value = "无法读取所选图片"
            return@launch
        }
        saveAppSettings(appSettings.value.copy(backgroundImagePath = path))
        message.value = "背景图片已更新"
    }

    fun clearBackgroundImage() = viewModelScope.launch {
        appPrefsRepository.deleteImage()
        saveAppSettings(appSettings.value.copy(backgroundImagePath = null))
        message.value = "已恢复默认背景"
    }

    fun setBackgroundMusic(uri: Uri) = viewModelScope.launch {
        val path = appPrefsRepository.saveMusic(uri)
        if (path == null) {
            message.value = "无法读取所选音频"
            return@launch
        }
        val next = appSettings.value.copy(musicPath = path, musicEnabled = true)
        saveAppSettings(next)
        applyMusic(next)
        message.value = "背景音乐已设置并开启"
    }

    fun setMusicEnabled(enabled: Boolean) {
        val next = appSettings.value.copy(musicEnabled = enabled && appSettings.value.musicPath != null)
        saveAppSettings(next)
        applyMusic(next)
    }

    fun clearBackgroundMusic() = viewModelScope.launch {
        appPrefsRepository.deleteMusic()
        val next = appSettings.value.copy(musicPath = null, musicEnabled = false)
        saveAppSettings(next)
        BackgroundMusicPlayer.stop()
        message.value = "已移除背景音乐"
    }

    fun pauseMusic() = BackgroundMusicPlayer.pause()

    fun resumeMusic() {
        if (appSettings.value.musicEnabled) BackgroundMusicPlayer.resume()
    }

    private fun saveAppSettings(settings: AppSettings) = viewModelScope.launch {
        appPrefsRepository.save(settings)
        appSettings.value = settings
    }

    private fun applyMusic(settings: AppSettings = appSettings.value) {
        val path = settings.musicPath
        if (settings.musicEnabled && path != null) {
            BackgroundMusicPlayer.play(path)
        } else {
            BackgroundMusicPlayer.stop()
        }
    }

    fun updatePushSettings(settings: PushSettings) = viewModelScope.launch {
        settingsRepository.save(settings)
        pushSettings.value = settings
        ReviewNotifier.ensureDailyAlarm(getApplication(), settings)
    }

    fun sendTestNotification() = viewModelScope.launch {
        ReviewNotifier.sendDailyNotification(getApplication())
        message.value = "已发送今日巩固测试通知"
    }

    fun saveProgress(key: String, record: ProgressRecord) = viewModelScope.launch {
        val next = progress.value.toMutableMap()
        next[key] = record
        progress.value = next
        progressRepository.save(next)
    }

    fun importFile(uri: Uri) = viewModelScope.launch {
        isBusy.value = true
        val outcome = repository.importFile(uri)
        if (outcome.deck != null) reloadDecks()
        isBusy.value = false
        notifyOutcome(outcome)
    }

    fun importText(name: String, text: String) = viewModelScope.launch {
        isBusy.value = true
        val outcome = repository.importText(name, text)
        if (outcome.deck != null) reloadDecks()
        isBusy.value = false
        notifyOutcome(outcome)
    }

    private suspend fun reloadDecks() {
        val loaded = repository.loadDecks()
        decks.value = BuiltInDictionary.enrich(getApplication(), loaded)
    }

    fun deleteDeck(id: String) = viewModelScope.launch {
        decks.value = repository.deleteDeck(id)
        val nextProgress = progress.value.filterNot { it.key.startsWith("$id::") }
        progress.value = nextProgress
        progressRepository.save(nextProgress)
        message.value = "已删除词库"
    }

    fun consumeMessage() {
        message.value = null
    }

    private fun notifyOutcome(outcome: ImportOutcome) {
        val deck = outcome.deck
        message.value = if (deck == null) {
            outcome.errorMessage ?: "导入失败，请检查文件内容"
        } else {
            buildString {
                append("已导入「${deck.name}」：${deck.words.size} 个单词")
                if (outcome.skippedCount > 0) append("，跳过 ${outcome.skippedCount} 行/条")
            }
        }
    }
}
