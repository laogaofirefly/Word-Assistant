package com.example.vocabapp.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vocabapp.MainViewModel
import com.example.vocabapp.data.AppSettings
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.DeckExportFormat
import com.example.vocabapp.data.DueWord
import com.example.vocabapp.data.EbbinghausScheduler
import com.example.vocabapp.data.LevelSystem
import com.example.vocabapp.data.LearningStats
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.PushSettings
import com.example.vocabapp.data.StatsCalculator
import com.example.vocabapp.data.StudyMode
import com.example.vocabapp.data.Word
import com.example.vocabapp.data.progressKeyForDeck
import com.example.vocabapp.notification.ReviewNotifier
import com.example.vocabapp.notification.WordAudioPlayer
import com.example.vocabapp.ui.theme.EaseInCubic
import com.example.vocabapp.ui.theme.EaseOutExpo
import com.example.vocabapp.ui.theme.AppBackdrop
import com.example.vocabapp.ui.theme.AppTopBar
import com.example.vocabapp.ui.theme.LocalAdaptiveWindow
import com.example.vocabapp.ui.theme.LaunchSplash
import com.example.vocabapp.ui.theme.NavDirection
import com.example.vocabapp.ui.theme.SmoothProgress
import com.example.vocabapp.ui.theme.VocabTheme
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pageTransition
import com.example.vocabapp.ui.theme.pressClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val EXAMPLE_CSV = """word,meaning,example
apple,苹果,I eat an apple every day.
perseverance,毅力,Perseverance leads to success."""

/** 应用内页面路由，配合返回栈实现系统返回键逐级返回 */
private sealed interface AppRoute {
    data object Home : AppRoute
    data object Decks : AppRoute
    data object Study : AppRoute
    data object Review : AppRoute
    data object Stats : AppRoute
    data object Settings : AppRoute
    data class DeckDetail(val deckId: String) : AppRoute
    data object GroupList : AppRoute
    data class GroupDetail(val groupId: String) : AppRoute
    data object DueList : AppRoute
    data object ReciteSetup : AppRoute
    data class Recite(val config: ReciteConfig) : AppRoute
    data object Pronunciation : AppRoute
    data object FreeBrowseSetup : AppRoute
    data class DeckEditor(val deckId: String) : AppRoute
    data object DeckCreate : AppRoute
    data class FreeBrowse(val deck: Deck) : AppRoute
    data class Quiz(val config: QuizConfig) : AppRoute
    data object Pk : AppRoute
    data object Check : AppRoute
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabApp(viewModel: MainViewModel, initialTab: String? = null) {
    var backStack by remember {
        mutableStateOf(
            when (initialTab) {
                ReviewNotifier.TAB_DUE_LIST -> listOf(AppRoute.Home, AppRoute.DueList)
                ReviewNotifier.TAB_DAILY_REVIEW -> listOf(AppRoute.Home, AppRoute.Review)
                else -> listOf(AppRoute.Home)
            }
        )
    }
    val route = backStack.last()
    var navDirection by remember { mutableStateOf(NavDirection.Enter) }
    val activeNavDirection by rememberUpdatedState(navDirection)
    var routeTransitioning by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var deckToDelete by remember { mutableStateOf<Deck?>(null) }
    var showSplash by remember { mutableStateOf(true) }
    var studyDeckId by remember { mutableStateOf<String?>(null) }
    var studyMode by remember { mutableStateOf(StudyMode.RECOGNIZE) }
    var selfTestEnabled by remember { mutableStateOf(true) }
    var reviewMode by remember { mutableStateOf(StudyMode.RECOGNIZE) }
    val studyDeck = viewModel.decks.value.firstOrNull { it.id == studyDeckId }
        ?: viewModel.decks.value.firstOrNull()
    val allLearnDecks = remember(viewModel.decks.value, viewModel.groups.value) {
        viewModel.decks.value + viewModel.groups.value.map { it.asDeck() }
    }
    val context = LocalContext.current
    val customAudioByWord = remember(viewModel.decks.value, viewModel.groups.value) {
        (viewModel.decks.value.flatMap { it.words } + viewModel.groups.value.flatMap { it.words })
            .mapNotNull { w -> w.audioPath?.let { w.word.trim().lowercase() to it } }
            .distinctBy { it.first }
            .toMap()
    }
    DisposableEffect(Unit) { onDispose { WordAudioPlayer.stop() } }

    // 通知权限状态随页面回到前台实时刷新（用户可能刚从系统通知设置返回）
    var notificationGranted by remember { mutableStateOf(ReviewNotifier.isNotificationEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationGranted = ReviewNotifier.isNotificationEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        ReviewNotifier.createChannel(context)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun navigateTo(target: AppRoute) {
        navDirection = NavDirection.Forward
        backStack = backStack + target
    }
    fun goBack() {
        if (backStack.size > 1) {
            navDirection = NavDirection.Backward
            backStack = backStack.dropLast(1)
        }
    }
    fun playWordAudio(word: String) {
        viewModel.pauseMusic()
        WordAudioPlayer.play(
            context, word,
            customPath = customAudioByWord[word.trim().lowercase()],
            onFinished = { viewModel.resumeMusic() }
        )
    }
    /** 试听尚未写入词库的草稿音频（编辑/创建页选择音频后立即试听） */
    fun playCustomAudio(word: String, customPath: String?) {
        if (customPath == null) {
            playWordAudio(word)
            return
        }
        viewModel.pauseMusic()
        WordAudioPlayer.play(context, word, customPath = customPath, onFinished = { viewModel.resumeMusic() })
    }
    fun playWordAudioAtSpeed(word: String, speed: Float) {
        viewModel.pauseMusic()
        WordAudioPlayer.play(
            context, word,
            speed = speed,
            customPath = customAudioByWord[word.trim().lowercase()],
            onFinished = { viewModel.resumeMusic() }
        )
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationGranted = granted || ReviewNotifier.isNotificationEnabled(context)
    }

    fun openNotificationSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openNotificationSettings()
        }
    }

    fun updatePush(enabled: Boolean) {
        ReviewNotifier.createChannel(context)
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        viewModel.updatePushSettings(viewModel.pushSettings.value.copy(enabled = enabled))
    }

    fun updatePushTime(hour: Int, minute: Int) {
        val isDefault = hour == PushSettings.DEFAULT_HOUR && minute == PushSettings.DEFAULT_MINUTE
        viewModel.updatePushSettings(
            viewModel.pushSettings.value.copy(
                hour = hour,
                minute = minute,
                customTime = !isDefault
            )
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    fun sendTestNotification() {
        coroutineScope.launch {
            val sent = ReviewNotifier.sendDailyNotification(context)
            snackbarHostState.showSnackbar(
                if (sent) "已发送测试通知，请查看系统状态栏" else "通知权限未开启，请先到设置中开启"
            )
        }
    }
    var lastBackPress by remember { mutableLongStateOf(0L) }
    BackHandler {
        when {
            showSplash -> Unit
            showImportDialog -> showImportDialog = false
            deckToDelete != null -> deckToDelete = null
            backStack.size > 1 -> goBack()
            else -> {
                val now = SystemClock.elapsedRealtime()
                if (now - lastBackPress < 2000L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackPress = now
                    coroutineScope.launch { snackbarHostState.showSnackbar("再按一次返回键退出") }
                }
            }
        }
    }
    // 词库或小组被删除后，清理对应的失效路由，避免停留在空白详情页
    LaunchedEffect(viewModel.decks.value, viewModel.groups.value, route) {
        val current = backStack.lastOrNull()
        if (current is AppRoute.DeckDetail &&
            viewModel.decks.value.none { it.id == current.deckId }
        ) goBack()
        if (current is AppRoute.DeckEditor &&
            viewModel.decks.value.none { it.id == current.deckId }
        ) goBack()
        if (current is AppRoute.GroupDetail &&
            viewModel.groups.value.none { it.id == current.groupId }
        ) goBack()
    }
    LaunchedEffect(viewModel.message.value) {
        viewModel.message.value?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }
    // 页面切换动画期间屏蔽底层点击，避免两层页面重叠时误触按钮
    LaunchedEffect(route) {
        routeTransitioning = true
        delay(340L)
        routeTransitioning = false
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            showImportDialog = false
            viewModel.importFile(uri)
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.setBackgroundImage(uri)
    }
    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) viewModel.addBackgroundMusic(uris)
    }
    var exportPayload by remember { mutableStateOf<ExportPayload?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(CreateDocumentWithName()) { uri: Uri? ->
        val payload = exportPayload
        exportPayload = null
        if (uri != null && payload != null) {
            coroutineScope.launch(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.text.toByteArray(Charsets.UTF_8))
                    }
                }
            }
            coroutineScope.launch { snackbarHostState.showSnackbar("已导出「${payload.fileName}」") }
        }
    }
    fun requestExport(deck: Deck, format: DeckExportFormat, embedMedia: Boolean) {
        coroutineScope.launch {
            val text = viewModel.exportDeckText(deck, format, embedMedia)
            exportPayload = ExportPayload(text, "${deck.name}.${format.extension}", format.mime)
            exportLauncher.launch(deck.name to format.mime)
        }
    }

    val poolByDeckId = remember(allLearnDecks) {
        allLearnDecks.associate { it.id to it.words }
    }
    val todayKey = remember { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) }
    val dailyWords by produceState(emptyList<Word>(), viewModel.decks.value, todayKey) {
        val decksSnapshot = viewModel.decks.value
        value = withContext(Dispatchers.Default) {
            val seen = HashSet<String>()
            val pool = ArrayList<Word>()
            // 重点单词排在前面：首页单词板优先展示重点词，不足 5 个再补普通词
            listOf(true, false).forEach { onlyImportant ->
                decksSnapshot.forEach { deck ->
                    deck.words.forEach { word ->
                        if (word.isImportant == onlyImportant) {
                            val key = word.word.trim().lowercase()
                            if (key.isNotEmpty() && seen.add(key)) pool.add(word)
                        }
                    }
                }
            }
            if (pool.isEmpty()) {
                emptyList()
            } else {
                val random = kotlin.random.Random(todayKey.toIntOrNull()?.toLong() ?: 0L)
                val importantCount = pool.count { it.isImportant }
                (pool.subList(0, importantCount).shuffled(random) +
                    pool.subList(importantCount, pool.size).shuffled(random)).take(5)
            }
        }
    }
    val dueWords by produceState(emptyList<DueWord>(), allLearnDecks, viewModel.progress.value) {
        value = withContext(Dispatchers.Default) {
            EbbinghausScheduler.dueWords(allLearnDecks, viewModel.progress.value)
        }
    }
    val upcomingDue by produceState(emptyList<DueWord>(), allLearnDecks, viewModel.progress.value) {
        value = withContext(Dispatchers.Default) {
            EbbinghausScheduler.upcomingWords(allLearnDecks, viewModel.progress.value)
        }
    }
    val testedCount = remember(viewModel.progress.value) {
        viewModel.progress.value.values.count { it.effectiveLevel() != null }
    }
    val learningStats by produceState(
        LearningStats(),
        allLearnDecks,
        viewModel.progress.value,
        viewModel.studyLog.value
    ) {
        value = withContext(Dispatchers.Default) {
            StatsCalculator.compute(
                decks = allLearnDecks,
                progress = viewModel.progress.value,
                studyLog = viewModel.studyLog.value
            )
        }
    }
    val levelInfo = remember(viewModel.studyLog.value) {
        LevelSystem.fromStudyLog(viewModel.studyLog.value)
    }

    fun startReview(due: List<DueWord>) {
        if (due.isEmpty()) return
        navigateTo(
            AppRoute.Quiz(
                QuizConfig(
                    deck = due.first().deck,
                    mode = reviewMode,
                    items = due.map { QuizItem(it.deck.id, it.word) },
                    poolByDeckId = poolByDeckId
                )
            )
        )
    }

    val darkTheme = when (viewModel.appSettings.value.themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    LaunchedEffect(viewModel.appSettings.value.defaultQuizMode) {
        runCatching { studyMode = StudyMode.valueOf(viewModel.appSettings.value.defaultQuizMode) }
    }
    LaunchedEffect(darkTheme) {
        val window = (context as? Activity)?.window
        if (window != null) {
            window.statusBarColor = android.graphics.Color.parseColor(if (darkTheme) "#0E101A" else "#EDF1FF")
            window.navigationBarColor = android.graphics.Color.parseColor(if (darkTheme) "#0E101A" else "#EDF1FF")
            androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                .isAppearanceLightStatusBars = !darkTheme
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                    .isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    VocabTheme(fontScale = viewModel.appSettings.value.fontScale, darkTheme = darkTheme) {
        AppBackdrop(backgroundPath = viewModel.appSettings.value.backgroundImagePath) {
        AnimatedContent(
            targetState = route,
            transitionSpec = { pageTransition(activeNavDirection) },
            label = "routeTransition"
        ) { currentRoute ->
        when (currentRoute) {
            is AppRoute.Quiz -> key(currentRoute.config) {
                QuizScreen(
                    config = currentRoute.config,
                    progress = viewModel.progress.value,
                    onSaveProgress = viewModel::saveProgress,
                    onPlayAudio = ::playWordAudio,
                    onExit = ::goBack,
                    autoPlayAudio = viewModel.appSettings.value.autoPlayWordAudio
                )
            }

            is AppRoute.Recite -> key(currentRoute.config) {
                val config = currentRoute.config
                ReciteScreen(
                    config = config,
                    reciteProgress = viewModel.reciteProgress.value,
                    onUpdateReciteCount = viewModel::setReciteCount,
                    onPlayAudio = ::playWordAudio,
                    onExit = ::goBack,
                    onComplete = {
                        backStack = listOf(
                            AppRoute.Home,
                            AppRoute.Quiz(
                                QuizConfig(
                                    deck = config.deck,
                                    mode = config.quizMode,
                                    items = config.words.map { QuizItem(config.deck.id, it) },
                                    poolByDeckId = poolByDeckId,
                                    resetProficiency = false
                                )
                            )
                        )
                    },
                    autoPlayAudio = viewModel.appSettings.value.autoPlayWordAudio
                )
            }

            AppRoute.Pronunciation -> PronunciationScreen(
                decks = viewModel.decks.value,
                groups = viewModel.groups.value,
                onPlayAudio = { word, speed -> playWordAudioAtSpeed(word, speed) },
                onBack = ::goBack
            )

            AppRoute.FreeBrowseSetup -> FreeBrowseSetupScreen(
                decks = viewModel.decks.value,
                groups = viewModel.groups.value,
                initialDeck = studyDeck,
                onStart = { navigateTo(AppRoute.FreeBrowse(it)) },
                onBack = ::goBack
            )

            is AppRoute.FreeBrowse -> key(currentRoute.deck.id) {
                FreeBrowseScreen(
                    deck = currentRoute.deck,
                    onPlayAudio = ::playWordAudio,
                    onBack = ::goBack,
                    autoPlayAudio = viewModel.appSettings.value.autoPlayWordAudio
                )
            }

            AppRoute.ReciteSetup -> ReciteSetupScreen(
                decks = viewModel.decks.value,
                initialDeck = studyDeck,
                initialMode = studyMode,
                defaultCount = viewModel.appSettings.value.defaultReciteCount,
                reciteProgress = viewModel.reciteProgress.value,
                onResetRecite = viewModel::resetReciteForDeck,
                onPlayAudio = ::playWordAudio,
                onStart = { navigateTo(AppRoute.Recite(it)) },
                onBack = ::goBack
            )

            AppRoute.Pk -> PkScreen(
                manager = viewModel.pkManager,
                levelInfo = levelInfo,
                decks = viewModel.decks.value,
                groups = viewModel.groups.value,
                onBack = ::goBack
            )

            AppRoute.Check -> CheckScreen(
                manager = viewModel.checkManager,
                history = viewModel.checkHistory.value,
                onClearHistory = viewModel::clearCheckHistory,
                levelInfo = levelInfo,
                decks = viewModel.decks.value,
                groups = viewModel.groups.value,
                onPlayAudio = ::playWordAudio,
                onBack = ::goBack
            )

            is AppRoute.GroupDetail -> {
                val group = viewModel.groups.value.firstOrNull { it.id == currentRoute.groupId }
                if (group != null) {
                    val groupDeck = group.asDeck()
                    GroupDetailScreen(
                        decks = viewModel.decks.value,
                        group = group,
                        progress = viewModel.progress.value,
                        studyMode = studyMode,
                        onStudyModeChange = { studyMode = it },
                        onAddWords = { viewModel.addWordsToGroup(group.id, it) },
                        onRemoveWord = { viewModel.removeWordFromGroup(group.id, it) },
                        onStartRecite = {
                            val required = com.example.vocabapp.data.ProficiencyCalculator.RECITE_REQUIRED_REMEMBERS
                            val remaining = group.words.filter {
                                (viewModel.reciteProgress.value[progressKeyForDeck(groupDeck.id, it.word)] ?: 0) < required
                            }
                            navigateTo(
                                AppRoute.Recite(
                                    ReciteConfig(groupDeck, remaining.ifEmpty { group.words }, studyMode)
                                )
                            )
                        },
                        onStartQuiz = {
                            navigateTo(
                                AppRoute.Quiz(
                                    QuizConfig(
                                        deck = groupDeck,
                                        mode = studyMode,
                                        items = group.words.map { QuizItem(groupDeck.id, it) },
                                        poolByDeckId = mapOf(groupDeck.id to group.words),
                                        resetProficiency = true
                                    )
                                )
                            )
                        },
                        onStartFreeBrowse = { navigateTo(AppRoute.FreeBrowse(groupDeck)) },
                        onPlayAudio = ::playWordAudio,
                        onBack = ::goBack
                    )
                }
            }

            AppRoute.GroupList -> GroupListScreen(
                groups = viewModel.groups.value,
                progress = viewModel.progress.value,
                onCreate = viewModel::createGroup,
                onRename = { group, name -> viewModel.renameGroup(group.id, name) },
                onDelete = { viewModel.deleteGroup(it.id) },
                onOpen = { navigateTo(AppRoute.GroupDetail(it.id)) },
                onBack = ::goBack
            )

            AppRoute.DueList -> DueListScreen(
                due = dueWords,
                testedCount = testedCount,
                reviewMode = reviewMode,
                onReviewModeChange = { reviewMode = it },
                onStartReview = { startReview(it) },
                onPlayAudio = ::playWordAudio,
                onBack = ::goBack,
                onGoToStudy = { navigateTo(AppRoute.Study) }
            )

            is AppRoute.DeckEditor -> {
                val deck = viewModel.decks.value.firstOrNull { it.id == currentRoute.deckId }
                if (deck != null && !deck.isBuiltIn) {
                    DeckEditorScreen(
                        deck = deck,
                        onSaveDeck = { viewModel.saveDeck(it) },
                        onRenameDeck = { viewModel.renameDeck(deck.id, it) },
                        onExport = { format, embed -> requestExport(deck, format, embed) },
                        onPlayAudio = { word, path -> playCustomAudio(word, path) },
                        onSaveImage = { uri -> viewModel.saveWordImage(uri) },
                        onSaveAudio = { uri -> viewModel.saveWordAudio(uri) },
                        onBack = ::goBack
                    )
                }
            }

            AppRoute.DeckCreate -> DeckCreateScreen(
                onSaveDeck = { name, words -> viewModel.createDeck(name, words) },
                onSaveAudio = { uri -> viewModel.saveWordAudio(uri) },
                onPlayAudio = { word, path -> playCustomAudio(word, path) },
                onBack = ::goBack
            )

            is AppRoute.DeckDetail -> {
                val deck = viewModel.decks.value.firstOrNull { it.id == currentRoute.deckId }
                if (deck != null) {
                    DeckDetailScreen(
                        deck = deck,
                        progress = viewModel.progress.value,
                        onPlayAudio = ::playWordAudio,
                        onEdit = if (deck.isBuiltIn) null else { { navigateTo(AppRoute.DeckEditor(deck.id)) } },
                        onExport = if (deck.isBuiltIn) null else ({ format: DeckExportFormat, embed: Boolean ->
                            requestExport(deck, format, embed)
                        }),
                        onBack = ::goBack
                    )
                }
            }

            AppRoute.Home -> HomeScreen(
                dailyWords = dailyWords,
                dueCount = dueWords.size,
                levelInfo = levelInfo,
                snackbarHostState = snackbarHostState,
                onPlayAudio = ::playWordAudio,
                onOpenRecite = { navigateTo(AppRoute.Study) },
                onOpenReview = { navigateTo(AppRoute.Review) },
                onOpenDecks = { navigateTo(AppRoute.Decks) },
                onOpenStats = { navigateTo(AppRoute.Stats) },
                onOpenSettings = { navigateTo(AppRoute.Settings) },
                onOpenGroups = { navigateTo(AppRoute.GroupList) },
                onOpenFreeBrowse = { navigateTo(AppRoute.FreeBrowseSetup) },
                onOpenPronunciation = { navigateTo(AppRoute.Pronunciation) },
                onOpenPk = { navigateTo(AppRoute.Pk) },
                onOpenCheck = { navigateTo(AppRoute.Check) }
            )

            AppRoute.Decks -> MainScaffold(
                title = "词库",
                onBack = ::goBack,
                snackbarHostState = snackbarHostState,
                actions = {
                    TextButton(onClick = { navigateTo(AppRoute.DeckCreate) }) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("创建词库")
                    }
                    TextButton(onClick = { showImportDialog = true }) {
                        Icon(
                            Icons.Default.FileUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("上传词库")
                    }
                }
            ) { padding ->
                DeckListScreen(
                    decks = viewModel.decks.value,
                    padding = padding,
                    onDeckClick = { navigateTo(AppRoute.DeckDetail(it.id)) },
                    onEditClick = { navigateTo(AppRoute.DeckEditor(it.id)) },
                    onDeleteClick = { deckToDelete = it }
                )
            }

            AppRoute.Study -> MainScaffold(
                title = "背诵",
                onBack = ::goBack,
                snackbarHostState = snackbarHostState
            ) { padding ->
                StudyScreen(
                    decks = viewModel.decks.value,
                    selectedDeck = studyDeck,
                    onSelectDeck = { studyDeckId = it.id },
                    mode = studyMode,
                    onSelectMode = { studyMode = it },
                    progress = viewModel.progress.value,
                    selfTestEnabled = selfTestEnabled,
                    onSelfTestChange = { selfTestEnabled = it },
                    onStartQuiz = {
                        studyDeck?.let {
                            navigateTo(
                                AppRoute.Quiz(
                                    QuizConfig(
                                        deck = it,
                                        mode = studyMode,
                                        poolByDeckId = poolByDeckId,
                                        resetProficiency = true
                                    )
                                )
                            )
                        }
                    },
                    onStartRecite = { navigateTo(AppRoute.ReciteSetup) },
                    groupCount = viewModel.groups.value.size,
                    onOpenGroups = { navigateTo(AppRoute.GroupList) },
                    onGoToDecks = { navigateTo(AppRoute.Decks) },
                    padding = padding
                )
            }

            AppRoute.Review -> MainScaffold(
                title = "复习",
                onBack = ::goBack,
                snackbarHostState = snackbarHostState
            ) { padding ->
                DailyReviewScreen(
                    due = dueWords,
                    upcoming = upcomingDue,
                    testedCount = learningStats.testedCount,
                    averageLevel = learningStats.averageLevel,
                    todayLearned = learningStats.todayLearned,
                    pushSettings = viewModel.pushSettings.value,
                    notificationGranted = notificationGranted,
                    onStartReview = ::startReview,
                    onOpenDueList = { navigateTo(AppRoute.DueList) },
                    onGoToStudy = { navigateTo(AppRoute.Study) },
                    onGoToSettings = { navigateTo(AppRoute.Settings) },
                    padding = padding
                )
            }

            AppRoute.Stats -> MainScaffold(
                title = "学习统计",
                onBack = ::goBack,
                snackbarHostState = snackbarHostState
            ) { padding ->
                StatsScreen(
                    stats = learningStats,
                    levelInfo = levelInfo,
                    padding = padding
                )
            }

            AppRoute.Settings -> MainScaffold(
                title = "设置",
                onBack = ::goBack,
                snackbarHostState = snackbarHostState
            ) { padding ->
                SettingsScreen(
                    settings = viewModel.appSettings.value,
                    onThemeModeChange = viewModel::setThemeMode,
                    onFontScaleChange = viewModel::updateFontScale,
                    onPickImage = { imagePicker.launch(arrayOf("image/*")) },
                    onClearImage = viewModel::clearBackgroundImage,
                    onAddMusic = { musicPicker.launch(arrayOf("audio/*")) },
                    onSelectTrack = viewModel::selectMusic,
                    onRenameTrack = viewModel::renameBackgroundMusic,
                    onRemoveTrack = { index ->
                        viewModel.appSettings.value.musicTracks.getOrNull(index)
                            ?.let { viewModel.removeBackgroundMusic(it.id) }
                    },
                    onMusicEnabledChange = viewModel::setMusicEnabled,
                    onMusicPlayModeChange = viewModel::setMusicPlayMode,
                    onClearAllMusic = viewModel::clearBackgroundMusic,
                    onAutoPlayAudioChange = viewModel::setAutoPlayWordAudio,
                    defaultReciteCount = viewModel.appSettings.value.defaultReciteCount,
                    defaultQuizMode = runCatching {
                        StudyMode.valueOf(viewModel.appSettings.value.defaultQuizMode)
                    }.getOrDefault(StudyMode.RECOGNIZE),
                    onDefaultReciteCountChange = viewModel::setDefaultReciteCount,
                    onDefaultQuizModeChange = viewModel::setDefaultQuizMode,
                    pushSettings = viewModel.pushSettings.value,
                    notificationGranted = notificationGranted,
                    onTogglePush = ::updatePush,
                    onPushTimeChange = ::updatePushTime,
                    onRequestNotificationPermission = ::requestNotificationPermission,
                    onTestNotification = ::sendTestNotification,
                    padding = padding
                )
            }
        }
        }
        if (routeTransitioning) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            )
        }
        AnimatedVisibility(
            visible = viewModel.decks.value.isEmpty(),
            enter = fadeIn(tween(160, easing = EaseOutExpo)),
            exit = fadeOut(tween(260, easing = EaseInCubic))
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        "正在准备词库…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (showSplash) {
            LaunchSplash(darkTheme = darkTheme, onDismiss = { showSplash = false })
        }
        }

        if (showImportDialog) {
            ImportDeckDialog(
                isBusy = viewModel.isBusy.value,
                onDismiss = { showImportDialog = false },
                onPickFile = { filePicker.launch(arrayOf("*/*")) },
                onImportText = { name, text ->
                    viewModel.importText(name, text)
                    showImportDialog = false
                }
            )
        }

        deckToDelete?.let { deck ->
            AlertDialog(
                onDismissRequest = { deckToDelete = null },
                title = { Text("删除词库") },
                text = { Text("确定删除「${deck.name}」吗？其中 ${deck.words.size} 个单词将被移除。") },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.deleteDeck(deck.id)
                        deckToDelete = null
                    }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { deckToDelete = null }) { Text("取消") } }
            )
        }
    }
}

@Composable
private fun MainScaffold(
    title: String,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { AppTopBar(title = title, onBack = onBack, actions = actions) }
    ) { padding -> content(padding) }
}

@Composable
private fun DeckListScreen(
    decks: List<Deck>,
    padding: PaddingValues,
    onDeckClick: (Deck) -> Unit,
    onEditClick: (Deck) -> Unit,
    onDeleteClick: (Deck) -> Unit
) {
    val builtIn = remember(decks) { decks.filter { it.isBuiltIn } }
    val imported = remember(decks) { decks.filterNot { it.isBuiltIn } }
    val window = LocalAdaptiveWindow.current
    if (builtIn.isEmpty() && imported.isEmpty()) {
        EmptyDecksState(padding)
        return
    }
    val cardGap = 12.dp
    if (window.useSplitLayout) {
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(minSize = 340.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(cardGap),
            horizontalArrangement = Arrangement.spacedBy(cardGap)
        ) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                DeckGroupHeader("内置词库", builtIn.size, "软件自带词书 · 只读")
            }
            gridItemsIndexed(builtIn, key = { _, deck -> deck.id }) { idx, deck ->
                DeckCard(deck, idx, onDeckClick, onEdit = {}, onDelete = {})
            }
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Spacer(Modifier.height(8.dp))
                DeckGroupHeader("我的词库", imported.size, "上传或自建 · 可编辑、导出与删除")
            }
            if (imported.isEmpty()) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Text(
                        "还没有自建或上传词库 · 点右上角「创建词库」可使用图片识别单词，或「上传词库」导入",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp)
                    )
                }
            } else {
                gridItemsIndexed(imported, key = { _, deck -> deck.id }) { idx, deck ->
                    DeckCard(deck, idx + builtIn.size, onDeckClick, onEditClick, onDeleteClick)
                }
            }
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Spacer(Modifier.height(8.dp))
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            DeckGroupHeader("内置词库", builtIn.size, "软件自带词书 · 只读")
        }
        itemsIndexed(builtIn, key = { _, deck -> deck.id }) { idx, deck ->
            DeckCard(deck, idx, onDeckClick, onEdit = {}, onDelete = {})
        }
        item {
            Spacer(Modifier.height(8.dp))
            DeckGroupHeader("我的词库", imported.size, "上传或自建 · 可编辑、导出与删除")
        }
        if (imported.isEmpty()) {
            item {
                Text(
                    "还没有自建或上传词库 · 点右上角「创建词库」可使用图片识别单词，或「上传词库」导入",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp)
                )
            }
        } else {
            itemsIndexed(imported, key = { _, deck -> deck.id }) { idx, deck ->
                DeckCard(deck, idx + builtIn.size, onDeckClick, onEditClick, onDeleteClick)
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun DeckGroupHeader(title: String, count: Int, subtitle: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "$title · $count",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(
            modifier = Modifier.width(36.dp),
            thickness = 2.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        )
    }
}

@Composable
private fun DeckCard(
    deck: Deck,
    order: Int = 0,
    onClick: (Deck) -> Unit,
    onEdit: (Deck) -> Unit,
    onDelete: (Deck) -> Unit
) {
    val timeLabel = remember(deck.createdAt) { formatTime(deck.createdAt) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable { onClick(deck) }
            .glassEdge()
            .then(if (order < 6) Modifier.appear(order) else Modifier),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(deck.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (deck.isBuiltIn) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "内置",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        append("${deck.words.size} 个单词")
                        if (deck.subtitle != null) append(" · ${deck.subtitle}")
                        else append(" · $timeLabel")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!deck.isBuiltIn) {
                IconButton(onClick = { onEdit(deck) }) {
                    Icon(Icons.Default.Edit, contentDescription = "编辑词库")
                }
                IconButton(onClick = { onDelete(deck) }) {
                    Icon(Icons.Default.Delete, contentDescription = "删除词库")
                }
            }
        }
    }
}

@Composable
private fun EmptyDecksState(padding: PaddingValues) {
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text("还没有词库", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "支持 CSV / TSV / TXT / JSON / Markdown / HTML / XML / Excel(.xlsx) 导入，也可点右上角「创建词库」用图片识别单词或手动录入。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportDeckDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onPickFile: () -> Unit,
    onImportText: (name: String, text: String) -> Unit
) {
    var deckName by remember { mutableStateOf("") }
    var pastedText by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("上传单词库") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "支持 .csv / .tsv / .txt / .json / .jsonl / .md / .html / .xml / .xlsx，" +
                        "自动识别 UTF-8 / GBK 编码、跳过表头并按单词去重。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                FilledTonalButton(
                    onClick = onPickFile,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("从手机选择文件")
                }
                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))
                Text("或直接粘贴内容", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = deckName,
                    onValueChange = { deckName = it },
                    label = { Text("词库名称") },
                    placeholder = { Text("如：四级核心词") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pastedText,
                    onValueChange = { pastedText = it },
                    label = { Text("单词内容") },
                    placeholder = { Text("apple,苹果\nbook,书") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { clipboard.setText(AnnotatedString(EXAMPLE_CSV)) }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("复制示例")
                    }
                    Spacer(Modifier.weight(1f))
                    if (isBusy) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Button(
                        onClick = { onImportText(deckName, pastedText) },
                        enabled = pastedText.isNotBlank() && !isBusy
                    ) { Text("导入") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
private fun DeckDetailScreen(
    deck: Deck,
    progress: Map<String, ProgressRecord>,
    onPlayAudio: (String) -> Unit,
    onEdit: (() -> Unit)?,
    onExport: ((DeckExportFormat, Boolean) -> Unit)?,
    onBack: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showExportDialog by remember { mutableStateOf(false) }
    val filtered = remember(deck, query) {
        if (query.isBlank()) {
            deck.words
        } else {
            deck.words.filter { it.word.contains(query, true) || it.meaning.contains(query, true) }
        }
    }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = deck.name,
                subtitle = if (deck.isBuiltIn) "${deck.words.size} 个单词 · 内置只读" else "${deck.words.size} 个单词 · 点击单词可发音",
                onBack = onBack,
                actions = {
                    if (onEdit != null) {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Default.Edit, contentDescription = "编辑词库")
                        }
                    }
                    if (onExport != null) {
                        IconButton(onClick = { showExportDialog = true }) {
                            Icon(Icons.Default.FileDownload, contentDescription = "导出词库")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .glassEdge()
                    .appear(0),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索单词或释义") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "清空")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(8.dp)
                )
            }
            if (query.isNotBlank()) {
                Text(
                    "匹配 ${filtered.size} / ${deck.words.size} 个单词",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(filtered, key = { idx, word -> "${word.word.trim().lowercase()}_$idx" }) { index, word ->
                    WordRow(
                        index = index + 1,
                        word = word,
                        level = progress[progressKeyForDeck(deck.id, word.word)]?.effectiveLevel(),
                        onPlayAudio = onPlayAudio
                    )
                }
            }
        }
    }
    if (showExportDialog && onExport != null) {
        ExportDeckDialog(
            deckName = deck.name,
            onDismiss = { showExportDialog = false },
            onExport = { format, embed ->
                showExportDialog = false
                onExport(format, embed)
            }
        )
    }
}

@Composable
private fun WordRow(
    index: Int,
    word: Word,
    level: Int?,
    onPlayAudio: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable(enabled = word.hasAudio) { onPlayAudio(word.word) }
            .glassEdge(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.width(36.dp)
            ) {
                Text(
                    "$index",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 3.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        word.word,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (word.isImportant) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.Star,
                            contentDescription = "重点单词",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    if (word.audioPath != null) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.AudioFile,
                            contentDescription = "自定义音频",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    PhoneticRow(word, onPlayAudio)
                    Spacer(Modifier.width(6.dp))
                    LevelBadge(level)
                }
                Spacer(Modifier.height(2.dp))
                Text(word.fullMeaning ?: word.meaning, style = MaterialTheme.typography.bodyMedium)
                if (word.example != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        word.example,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (word.imagePath != null) {
                Spacer(Modifier.width(8.dp))
                WordImageThumb(word.imagePath, size = 48.dp)
            }
        }
    }
}

private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

private data class ExportPayload(val text: String, val fileName: String, val mime: String)

/** 导出词库文件，允许用户指定保存位置与文件名 */
private class CreateDocumentWithName : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = input.second
            putExtra(Intent.EXTRA_TITLE, input.first)
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}
