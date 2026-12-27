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
import com.example.vocabapp.data.GroupRepository
import com.example.vocabapp.data.ImportOutcome
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.ProgressRepository
import com.example.vocabapp.data.PushSettings
import com.example.vocabapp.data.SettingsRepository
import com.example.vocabapp.data.StudyLogRepository
import com.example.vocabapp.data.Word
import com.example.vocabapp.data.WordGroup
import com.example.vocabapp.data.deckProgressKey
import com.example.vocabapp.data.groupDeckId
import com.example.vocabapp.notification.BackgroundMusicPlayer
import com.example.vocabapp.notification.ReviewNotifier
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DeckRepository(application)
    private val progressRepository = ProgressRepository(application)
    private val settingsRepository = SettingsRepository(application)
    private val appPrefsRepository = AppPrefsRepository(application)
    private val groupRepository = GroupRepository(application)
    private val studyLogRepository = StudyLogRepository(application)

    val decks = mutableStateOf<List<Deck>>(emptyList())
    val groups = mutableStateOf<List<WordGroup>>(emptyList())
    /** 学习打卡日志：日期 -> 当日自测过的单词键集合 */
    val studyLog = mutableStateOf<Map<String, Set<String>>>(emptyMap())
    /** 每个小组对应一个独立虚拟词库，使小组的熟练度、干扰项与复习排期互不干扰 */
    val groupDecks: List<Deck> get() = groups.value.map { it.asDeck() }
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
        reloadGroups()
        progress.value = progressRepository.load()
        studyLog.value = studyLogRepository.load()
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
        studyLog.value = studyLogRepository.record(
            key,
            record.lastTestedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
        )
    }

    fun setThemeMode(mode: String) = saveAppSettings(appSettings.value.copy(themeMode = mode))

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

    private suspend fun reloadGroups() {
        groups.value = groupRepository.load().map { group ->
            group.copy(words = BuiltInDictionary.enrichWords(getApplication(), group.words))
        }
    }

    fun createGroup(name: String) = viewModelScope.launch {
        val trimmed = name.trim()
        if (trimmed.isBlank()) {
            message.value = "请输入小组名称"
            return@launch
        }
        val next = groups.value + WordGroup(name = trimmed)
        groupRepository.save(next)
        groups.value = next
        message.value = "已创建小组「$trimmed」"
    }

    fun renameGroup(id: String, name: String) = viewModelScope.launch {
        val trimmed = name.trim()
        if (trimmed.isBlank()) {
            message.value = "请输入小组名称"
            return@launch
        }
        val next = groups.value.map { if (it.id == id) it.copy(name = trimmed) else it }
        groupRepository.save(next)
        groups.value = next
        message.value = "小组已重命名为「$trimmed」"
    }

    fun deleteGroup(id: String) = viewModelScope.launch {
        val target = groups.value.firstOrNull { it.id == id } ?: return@launch
        val next = groups.value.filterNot { it.id == id }
        groupRepository.save(next)
        groups.value = next
        val prefix = "${groupDeckId(id)}::"
        val nextProgress = progress.value.filterNot { it.key.startsWith(prefix) }
        if (nextProgress.size != progress.value.size) {
            progress.value = nextProgress
            progressRepository.save(nextProgress)
        }
        message.value = "已删除小组「${target.name}」"
    }

    fun addWordsToGroup(groupId: String, incoming: List<Word>) = viewModelScope.launch {
        val enriched = BuiltInDictionary.enrichWords(getApplication(), incoming)
        var added = 0
        val next = groups.value.map { group ->
            if (group.id != groupId) group else {
                val seen = group.words.map { it.word.trim().lowercase() }.toMutableSet()
                val toAdd = mutableListOf<Word>()
                enriched.forEach { w ->
                    val key = w.word.trim().lowercase()
                    if (key.isNotEmpty() && seen.add(key)) toAdd.add(w)
                }
                added = toAdd.size
                group.copy(words = group.words + toAdd)
            }
        }
        groupRepository.save(next)
        groups.value = next
        message.value = if (added > 0) "已添加 $added 个单词到小组" else "这些单词已在小组中"
    }

    fun removeWordFromGroup(groupId: String, word: String) = viewModelScope.launch {
        val key = word.trim().lowercase()
        val next = groups.value.map { group ->
            if (group.id == groupId) {
                group.copy(words = group.words.filterNot { it.word.trim().lowercase() == key })
            } else group
        }
        groupRepository.save(next)
        groups.value = next
        val progressKey = deckProgressKey(groupDeckId(groupId), word)
        if (progressKey in progress.value) {
            val nextProgress = progress.value - progressKey
            progress.value = nextProgress
            progressRepository.save(nextProgress)
        }
        message.value = "已从小组移除 $word"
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
