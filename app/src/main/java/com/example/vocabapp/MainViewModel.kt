package com.example.vocabapp

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vocabapp.check.CheckManager
import com.example.vocabapp.data.AppPrefsRepository
import com.example.vocabapp.data.AppSettings
import com.example.vocabapp.data.BuiltInDictionary
import com.example.vocabapp.data.CheckHistoryItem
import com.example.vocabapp.data.CheckHistoryRepository
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.DeckExportFormat
import com.example.vocabapp.data.DeckRepository
import com.example.vocabapp.data.GroupRepository
import com.example.vocabapp.data.ImportOutcome
import com.example.vocabapp.data.LevelSystem
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.ProgressRepository
import com.example.vocabapp.data.PushSettings
import com.example.vocabapp.data.ReciteRepository
import com.example.vocabapp.data.SettingsRepository
import com.example.vocabapp.data.StudyLogRepository
import com.example.vocabapp.data.StudyMode
import com.example.vocabapp.data.Word
import com.example.vocabapp.data.WordGroup
import com.example.vocabapp.data.deckProgressKey
import com.example.vocabapp.data.groupDeckId
import com.example.vocabapp.data.progressKeyForDeck
import com.example.vocabapp.notification.BackgroundMusicPlayer
import com.example.vocabapp.notification.ReviewNotifier
import com.example.vocabapp.ocr.CloudOcrClient
import com.example.vocabapp.pk.PkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DeckRepository(application)
    private val progressRepository = ProgressRepository(application)
    private val reciteRepository = ReciteRepository(application)
    private val settingsRepository = SettingsRepository(application)
    private val appPrefsRepository = AppPrefsRepository(application)
    private val groupRepository = GroupRepository(application)
    private val studyLogRepository = StudyLogRepository(application)
    private val checkHistoryRepository = CheckHistoryRepository(application)

    /** 局域网会话由 ViewModel 持有：屏幕旋转、主题切换或后台返回导致 Activity 重建时不会误关连接 */
    val pkManager = PkManager(application, viewModelScope)
    val checkManager = CheckManager(application, viewModelScope) { item ->
        viewModelScope.launch(Dispatchers.IO) {
            val updated = checkHistoryRepository.add(item)
            withContext(Dispatchers.Main) { checkHistory.value = updated }
        }
    }
    val checkHistory = mutableStateOf<List<CheckHistoryItem>>(emptyList())

    fun clearCheckHistory() = viewModelScope.launch(Dispatchers.IO) {
        checkHistoryRepository.clear()
        withContext(Dispatchers.Main) { checkHistory.value = emptyList() }
    }

    override fun onCleared() {
        pkManager.close()
        checkManager.close()
        super.onCleared()
    }

    val decks = mutableStateOf<List<Deck>>(emptyList())
    val groups = mutableStateOf<List<WordGroup>>(emptyList())
    /** 学习打卡日志：日期 -> 当日自测过的单词键集合 */
    val studyLog = mutableStateOf<Map<String, Set<String>>>(emptyMap())
    /** 每个小组对应一个独立虚拟词库，使小组的熟练度、干扰项与复习排期互不干扰 */
    val groupDecks: List<Deck> get() = groups.value.map { it.asDeck() }
    val progress = mutableStateOf<Map<String, ProgressRecord>>(emptyMap())
    /** 背诵巩固进度：进度键 -> 已连续记住次数（3 次为完成） */
    val reciteProgress = mutableStateOf<Map<String, Int>>(emptyMap())
    val pushSettings = mutableStateOf(PushSettings())
    val appSettings = mutableStateOf(AppSettings())
    val message = mutableStateOf<String?>(null)
    val isBusy = mutableStateOf(false)

    init {
        refresh()
    }

    /** 启动并行加载：小配置文件优先就绪，词典重建与闹钟/音乐放后台，避免首帧卡顿 */
    fun refresh() = viewModelScope.launch {
        val decksJob = async { reloadDecks() }
        val groupsJob = async { reloadGroups() }
        val progressJob = async(Dispatchers.IO) { progressRepository.load() }
        val reciteJob = async(Dispatchers.IO) { reciteRepository.load() }
        val studyLogJob = async(Dispatchers.IO) { studyLogRepository.load() }
        val checkHistoryJob = async(Dispatchers.IO) { checkHistoryRepository.load() }
        val pushJob = async(Dispatchers.IO) { settingsRepository.load() }
        val appPrefsJob = async(Dispatchers.IO) { appPrefsRepository.load() }

        appSettings.value = appPrefsJob.await()
        progress.value = progressJob.await()
        reciteProgress.value = reciteJob.await()
        studyLog.value = studyLogJob.await()
        pushSettings.value = pushJob.await()
        checkHistory.value = checkHistoryJob.await()
        decksJob.await()
        groupsJob.await()

        launch(Dispatchers.IO) {
            ReviewNotifier.ensureDailyAlarm(getApplication(), pushSettings.value)
        }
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

    fun addBackgroundMusic(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        val added = mutableListOf<com.example.vocabapp.data.MusicTrack>()
        val usedNames = appSettings.value.musicTracks.map { it.name }.toMutableSet()
        for (uri in uris) {
            appPrefsRepository.addMusic(uri, usedNames)?.let { track ->
                added.add(track)
                usedNames.add(track.name)
            }
        }
        if (added.isEmpty()) {
            message.value = "无法读取所选音频"
            return@launch
        }
        val current = appSettings.value
        val wasEmpty = current.musicTracks.isEmpty()
        val next = current.copy(
            musicTracks = current.musicTracks + added,
            musicIndex = if (wasEmpty) 0 else current.musicIndex.coerceIn(0, current.musicTracks.size - 1),
            musicEnabled = true
        )
        saveAppSettings(next)
        applyMusic(next)
        message.value = if (added.size == 1) "已添加音乐「${added.first().name}」" else "已添加 ${added.size} 首音乐并开启播放"
    }

    fun removeBackgroundMusic(trackId: String) = viewModelScope.launch {
        val current = appSettings.value
        val target = current.musicTracks.firstOrNull { it.id == trackId } ?: return@launch
        val removedIndex = current.musicTracks.indexOf(target)
        val remaining = current.musicTracks.filterNot { it.id == trackId }
        appPrefsRepository.deleteMusicFile(target.path)
        val nextIndex = when {
            remaining.isEmpty() -> 0
            removedIndex < current.musicIndex -> current.musicIndex - 1
            removedIndex == current.musicIndex -> current.musicIndex.coerceAtMost(remaining.size - 1)
            else -> current.musicIndex
        }.coerceIn(0, (remaining.size - 1).coerceAtLeast(0))
        val next = current.copy(
            musicTracks = remaining,
            musicIndex = nextIndex,
            musicEnabled = current.musicEnabled && remaining.isNotEmpty()
        )
        saveAppSettings(next)
        applyMusic(next)
        message.value = "已移除音乐「${target.name}」"
    }

    fun renameBackgroundMusic(trackId: String, name: String) {
        val clean = name.trim().take(60)
        if (clean.isBlank()) return
        val current = appSettings.value
        val next = current.copy(
            musicTracks = current.musicTracks.map {
                if (it.id == trackId) it.copy(name = clean) else it
            }
        )
        if (next.musicTracks == current.musicTracks) return
        saveAppSettings(next)
        message.value = "已重命名为「$clean」"
    }

    fun selectMusic(index: Int) {
        val current = appSettings.value
        if (index !in current.musicTracks.indices) return
        val next = current.copy(musicIndex = index, musicEnabled = true)
        saveAppSettings(next)
        applyMusic(next)
    }

    fun setMusicPlayMode(mode: String) {
        if (mode !in setOf("sequential", "loop", "single")) return
        val next = appSettings.value.copy(musicPlayMode = mode)
        saveAppSettings(next)
        applyMusic(next)
    }

    fun setMusicEnabled(enabled: Boolean) {
        val next = appSettings.value.copy(
            musicEnabled = enabled && appSettings.value.musicTracks.isNotEmpty()
        )
        saveAppSettings(next)
        applyMusic(next)
    }

    fun setAutoPlayWordAudio(enabled: Boolean) {
        saveAppSettings(appSettings.value.copy(autoPlayWordAudio = enabled))
    }

    fun setDefaultReciteCount(count: Int) {
        saveAppSettings(appSettings.value.copy(defaultReciteCount = count.coerceIn(0, 999_999)))
    }

    fun setDefaultQuizMode(mode: StudyMode) {
        saveAppSettings(appSettings.value.copy(defaultQuizMode = mode.name))
    }

    fun clearBackgroundMusic() = viewModelScope.launch {
        appPrefsRepository.deleteAllMusic()
        val next = appSettings.value.copy(musicTracks = emptyList(), musicIndex = 0, musicEnabled = false)
        saveAppSettings(next)
        BackgroundMusicPlayer.stop()
        message.value = "已清空全部背景音乐"
    }

    /** 播放单词发音前临时暂停背景音乐 */
    fun pauseMusic() = BackgroundMusicPlayer.pauseForWord()

    /** Activity 进入后台时暂停并停止自动切歌 */
    fun pauseMusicForBackground() = BackgroundMusicPlayer.pauseForBackground()

    /** 单词发音结束后恢复背景音乐 */
    fun resumeMusic() = BackgroundMusicPlayer.resumeAfterWord()

    /** Activity 回到前台时恢复背景音乐 */
    fun onAppForeground() = BackgroundMusicPlayer.resumeFromBackground()

    private fun saveAppSettings(settings: AppSettings) = viewModelScope.launch {
        appPrefsRepository.save(settings)
        appSettings.value = settings
    }

    private fun applyMusic(settings: AppSettings = appSettings.value) {
        BackgroundMusicPlayer.configure(
            paths = settings.musicTracks.map { it.path },
            index = settings.musicIndex,
            playMode = BackgroundMusicPlayer.PlayMode.fromKey(settings.musicPlayMode),
            isEnabled = settings.musicEnabled
        )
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
        val next = progress.value.toMutableMap().apply { put(key, record) }
        val previousLevel = LevelSystem.fromStudyLog(studyLog.value).level
        val timestamp = record.lastTestedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
        // 打卡日志与进度并行落盘，减少答题后的串行 IO 等待；再在同一帧更新内存状态，避免重复触发统计
        val logJob = async { studyLogRepository.record(key, timestamp) }
        val saveJob = async { progressRepository.save(next) }
        val updatedLog = logJob.await()
        progress.value = next
        studyLog.value = updatedLog
        saveJob.await()
        val newLevel = LevelSystem.fromStudyLog(updatedLog).level
        if (newLevel > previousLevel) {
            message.value = "升级啦！Lv.$newLevel · ${LevelSystem.titleFor(newLevel)}"
        }
    }

    /** 更新某词在背诵巩固阶段的连续记住次数（3 次完成） */
    fun setReciteCount(key: String, count: Int) = viewModelScope.launch {
        reciteProgress.value = reciteRepository.setCount(key, count)
    }

    /** 重置指定词库（或小组）内单词的背诵完成记录 */
    fun resetReciteForDeck(deck: Deck) = viewModelScope.launch {
        val keys = deck.words.map { progressKeyForDeck(deck.id, it.word) }
        reciteProgress.value = reciteRepository.resetKeys(keys)
        message.value = "已重置「${deck.name}」的背诵完成记录"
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
        val loaded = withContext(Dispatchers.IO) { repository.loadDecks() }
        val enriched = withContext(Dispatchers.Default) {
            BuiltInDictionary.enrich(getApplication(), loaded)
        }
        decks.value = enriched
    }

    private suspend fun reloadGroups() {
        val loaded = withContext(Dispatchers.IO) { groupRepository.load() }
        val enriched = withContext(Dispatchers.Default) {
            loaded.map { group ->
                group.copy(words = BuiltInDictionary.enrichWords(getApplication(), group.words))
            }
        }
        groups.value = enriched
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
        val removedReciteKeys = reciteProgress.value.keys.filter { it.startsWith(prefix) }
        if (removedReciteKeys.isNotEmpty()) {
            reciteProgress.value = reciteProgress.value - removedReciteKeys
            viewModelScope.launch { reciteRepository.resetKeys(removedReciteKeys) }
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
        if (progressKey in reciteProgress.value) {
            reciteProgress.value = reciteProgress.value - progressKey
            viewModelScope.launch { reciteRepository.resetKeys(listOf(progressKey)) }
        }
        message.value = "已从小组移除 $word"
    }

    fun deleteDeck(id: String) = viewModelScope.launch {
        applyDecks(repository.deleteDeck(id))
        // 直接学习词库的进度统一保存在共享池中，不随单个词库删除而清空；
        // 小组进度按 group::<id>:: 隔离，由 deleteGroup 单独清理。
        message.value = "已删除词库"
    }

    /** 保存（新建或编辑）用户词库；内置词库只读会被 repository 拒绝 */
    fun saveDeck(deck: Deck, toast: String? = null) = viewModelScope.launch {
        // 先乐观更新内存列表，保证连续快速编辑都基于最新数据，避免异步写盘造成旧快照覆盖
        if (!deck.isBuiltIn && !deck.id.startsWith(BuiltInDictionary.BUILTIN_ID_PREFIX)) {
            val optimistic = deck.copy(
                name = deck.name.trim().ifBlank { "未命名词库" },
                words = deck.words.filter { it.word.isNotBlank() }
            )
            decks.value = decks.value.map { if (it.id == optimistic.id) optimistic else it }
        }
        applyDecks(repository.saveDeck(deck))
        if (toast != null) message.value = toast
    }

    fun createDeck(name: String, words: List<Word> = emptyList(), onCreated: (String) -> Unit = {}) =
        viewModelScope.launch {
            val deck = Deck(name = name.trim().ifBlank { "我的词库" }, words = words)
            applyDecks(repository.saveDeck(deck))
            onCreated(deck.id)
            message.value = "已创建词库「${deck.name}」"
        }

    fun renameDeck(id: String, name: String) = viewModelScope.launch {
        val trimmed = name.trim().take(60)
        if (trimmed.isBlank()) {
            message.value = "请输入词库名称"
            return@launch
        }
        decks.value = decks.value.map { if (it.id == id) it.copy(name = trimmed) else it }
        applyDecks(repository.renameDeck(id, trimmed))
        message.value = "词库已重命名为「$trimmed」"
    }

    suspend fun saveWordImage(uri: Uri): String? = repository.media.saveImage(uri)

    suspend fun saveWordAudio(uri: Uri): String? = repository.media.saveAudio(uri)

    fun deleteWordMedia(path: String?) = repository.media.delete(path)

    /** 云端高精度识别图片中的单词（OpenAI 兼容端点，需在设置中配置 API Key） */
    suspend fun recognizeCloudImage(uri: Uri): List<Word> {
        val s = appSettings.value
        return CloudOcrClient.recognize(
            getApplication(), uri, s.cloudOcrBaseUrl, s.cloudOcrApiKey, s.cloudOcrModel
        )
    }

    fun setCloudOcrConfig(apiKey: String, baseUrl: String, model: String) {
        saveAppSettings(
            appSettings.value.copy(
                cloudOcrApiKey = apiKey,
                cloudOcrBaseUrl = baseUrl,
                cloudOcrModel = model
            )
        )
    }

    suspend fun exportDeckText(
        deck: Deck,
        format: DeckExportFormat,
        embedMedia: Boolean = true
    ): String = repository.exportDeck(deck, format, embedMedia)

    private suspend fun applyDecks(loaded: List<Deck>) {
        decks.value = withContext(Dispatchers.Default) {
            BuiltInDictionary.enrich(getApplication(), loaded)
        }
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
