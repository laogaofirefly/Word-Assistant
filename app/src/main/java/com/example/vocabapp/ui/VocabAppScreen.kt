package com.example.vocabapp.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vocabapp.MainViewModel
import com.example.vocabapp.data.AppSettings
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.DueWord
import com.example.vocabapp.data.EbbinghausScheduler
import com.example.vocabapp.data.LevelSystem
import com.example.vocabapp.data.LearningStats
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.StatsCalculator
import com.example.vocabapp.data.StudyMode
import com.example.vocabapp.data.Word
import com.example.vocabapp.data.deckProgressKey
import com.example.vocabapp.notification.ReviewNotifier
import com.example.vocabapp.notification.WordAudioPlayer
import com.example.vocabapp.ui.theme.AppBackdrop
import com.example.vocabapp.ui.theme.VocabTheme
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.navBarContainerColor
import com.example.vocabapp.ui.theme.navBarItemColors
import com.example.vocabapp.ui.theme.pressClickable
import com.example.vocabapp.ui.theme.screenTransition
import com.example.vocabapp.ui.theme.tabTransition
import kotlinx.coroutines.Dispatchers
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
    data class DeckDetail(val deckId: String) : AppRoute
    data object GroupList : AppRoute
    data class GroupDetail(val groupId: String) : AppRoute
    data object DueList : AppRoute
    data object ReciteSetup : AppRoute
    data class Recite(val config: ReciteConfig) : AppRoute
    data class Quiz(val config: QuizConfig) : AppRoute
    data object Pk : AppRoute
    data object Check : AppRoute
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabApp(viewModel: MainViewModel, initialTab: String? = null) {
    var backStack by remember {
        mutableStateOf(
            if (initialTab == ReviewNotifier.TAB_DUE_LIST) {
                listOf(AppRoute.Home, AppRoute.DueList)
            } else {
                listOf(AppRoute.Home)
            }
        )
    }
    val route = backStack.last()
    var showImportDialog by remember { mutableStateOf(false) }
    var deckToDelete by remember { mutableStateOf<Deck?>(null) }
    var currentTab by remember {
        mutableStateOf(
            if (initialTab == ReviewNotifier.TAB_DAILY_REVIEW ||
                initialTab == ReviewNotifier.TAB_DUE_LIST
            ) 2 else 0
        )
    }
    var studyDeckId by remember { mutableStateOf<String?>(null) }
    var studyMode by remember { mutableStateOf(StudyMode.RECOGNIZE) }
    var selfTestEnabled by remember { mutableStateOf(true) }
    var reviewMode by remember { mutableStateOf(StudyMode.RECOGNIZE) }
    val selectedDeck = (route as? AppRoute.DeckDetail)?.deckId?.let { id ->
        viewModel.decks.value.firstOrNull { it.id == id }
    }
    val selectedGroup = (route as? AppRoute.GroupDetail)?.groupId?.let { id ->
        viewModel.groups.value.firstOrNull { it.id == id }
    }
    val studyDeck = viewModel.decks.value.firstOrNull { it.id == studyDeckId }
        ?: viewModel.decks.value.firstOrNull()
    val allLearnDecks = remember(viewModel.decks.value, viewModel.groups.value) {
        viewModel.decks.value + viewModel.groups.value.map { it.asDeck() }
    }
    val context = LocalContext.current
    DisposableEffect(Unit) { onDispose { WordAudioPlayer.stop() } }

    fun navigateTo(target: AppRoute) {
        backStack = backStack + target
    }
    fun goBack() {
        if (backStack.size > 1) backStack = backStack.dropLast(1)
    }
    fun playWordAudio(word: String) {
        viewModel.pauseMusic()
        WordAudioPlayer.play(context, word, onFinished = { viewModel.resumeMusic() })
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* 无论是否授权都按用户选择保存开关 */ }

    fun updatePush(enabled: Boolean) {
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        viewModel.updatePushSettings(viewModel.pushSettings.value.copy(enabled = enabled))
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var lastBackPress by remember { mutableLongStateOf(0L) }
    BackHandler {
        when {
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

    val dueWords by produceState(emptyList<DueWord>(), allLearnDecks, viewModel.progress.value) {
        value = withContext(Dispatchers.Default) {
            EbbinghausScheduler.dueWords(allLearnDecks, viewModel.progress.value)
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
                    poolByDeckId = allLearnDecks.associate { it.id to it.words }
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
            transitionSpec = { screenTransition() },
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
                                    poolByDeckId = allLearnDecks.associate { it.id to it.words }
                                )
                            )
                        )
                    },
                    autoPlayAudio = viewModel.appSettings.value.autoPlayWordAudio
                )
            }

            AppRoute.ReciteSetup -> ReciteSetupScreen(
                decks = viewModel.decks.value,
                initialDeck = studyDeck,
                initialMode = studyMode,
                defaultCount = viewModel.appSettings.value.defaultReciteCount,
                onPlayAudio = ::playWordAudio,
                onStart = { navigateTo(AppRoute.Recite(it)) },
                onBack = ::goBack
            )

            AppRoute.Pk -> PkScreen(
                manager = viewModel.pkManager,
                levelInfo = levelInfo,
                decks = allLearnDecks,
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
                val group = selectedGroup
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
                            navigateTo(AppRoute.Recite(ReciteConfig(groupDeck, group.words, studyMode)))
                        },
                        onStartQuiz = {
                            navigateTo(
                                AppRoute.Quiz(
                                    QuizConfig(
                                        deck = groupDeck,
                                        mode = studyMode,
                                        items = group.words.map { QuizItem(groupDeck.id, it) },
                                        poolByDeckId = mapOf(groupDeck.id to group.words)
                                    )
                                )
                            )
                        },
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
                onGoToStudy = {
                    goBack()
                    currentTab = 1
                }
            )

            is AppRoute.DeckDetail -> {
                val deck = selectedDeck
                if (deck != null) {
                    DeckDetailScreen(
                        deck = deck,
                        progress = viewModel.progress.value,
                        onPlayAudio = ::playWordAudio,
                        onBack = ::goBack
                    )
                }
            }

            else -> Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                        title = {
                            Text(
                                when (currentTab) {
                                    0 -> "我的词库"
                                    1 -> "背单词"
                                    2 -> "今日巩固"
                                    3 -> "学习统计"
                                    else -> "设置"
                                }
                            )
                        },
                        actions = {
                            if (currentTab == 0) {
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
                        }
                    )
                },
                bottomBar = {
                    val barShape = RoundedCornerShape(24.dp)
                    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        NavigationBar(
                            modifier = Modifier.clip(barShape).glassEdge(barShape, emphasized = true),
                            containerColor = navBarContainerColor(),
                            contentColor = if (darkTheme) Color(0xFFDCE3FF) else MaterialTheme.colorScheme.onSurface,
                            tonalElevation = 0.dp
                        ) {
                            NavigationBarItem(
                                selected = currentTab == 0,
                                onClick = { currentTab = 0 },
                                icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
                                label = { Text("词库") },
                                colors = navBarItemColors()
                            )
                            NavigationBarItem(
                                selected = currentTab == 1,
                                onClick = { currentTab = 1 },
                                icon = { Icon(Icons.Default.School, contentDescription = null) },
                                label = { Text("背单词") },
                                colors = navBarItemColors()
                            )
                            NavigationBarItem(
                                selected = currentTab == 2,
                                onClick = { currentTab = 2 },
                                icon = { Icon(Icons.Default.NotificationsActive, contentDescription = null) },
                                label = { Text("今日巩固") },
                                colors = navBarItemColors()
                            )
                            NavigationBarItem(
                                selected = currentTab == 3,
                                onClick = { currentTab = 3 },
                                icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                                label = { Text("统计") },
                                colors = navBarItemColors()
                            )
                            NavigationBarItem(
                                selected = currentTab == 4,
                                onClick = { currentTab = 4 },
                                icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                label = { Text("设置") },
                                colors = navBarItemColors()
                            )
                        }
                    }
                }
            ) { padding ->
                AnimatedContent(
                    targetState = currentTab,
                    transitionSpec = { tabTransition() },
                    label = "tabTransition"
                ) { tab ->
                when (tab) {
                    0 -> DeckListScreen(
                        decks = viewModel.decks.value,
                        padding = padding,
                        onUploadClick = { showImportDialog = true },
                        onDeckClick = { navigateTo(AppRoute.DeckDetail(it.id)) },
                        onDeleteClick = { deckToDelete = it }
                    )

                    1 -> StudyScreen(
                        decks = viewModel.decks.value,
                        selectedDeck = studyDeck,
                        onSelectDeck = { studyDeckId = it.id },
                        mode = studyMode,
                        onSelectMode = { studyMode = it },
                        progress = viewModel.progress.value,
                        selfTestEnabled = selfTestEnabled,
                        onSelfTestChange = { selfTestEnabled = it },
                        onStartQuiz = { studyDeck?.let { navigateTo(AppRoute.Quiz(QuizConfig(it, studyMode))) } },
                        onStartRecite = { navigateTo(AppRoute.ReciteSetup) },
                        groupCount = viewModel.groups.value.size,
                        onOpenGroups = { navigateTo(AppRoute.GroupList) },
                        levelInfo = levelInfo,
                        onOpenPk = { navigateTo(AppRoute.Pk) },
                        onOpenCheck = { navigateTo(AppRoute.Check) },
                        onGoToDecks = { currentTab = 0 },
                        padding = padding
                    )

                    2 -> DailyReviewScreen(
                        decks = allLearnDecks,
                        progress = viewModel.progress.value,
                        settings = viewModel.pushSettings.value,
                        onTogglePush = { updatePush(it) },
                        onTimeChange = { hour, minute ->
                            viewModel.updatePushSettings(
                                viewModel.pushSettings.value.copy(hour = hour, minute = minute)
                            )
                        },
                        onTestNotification = { viewModel.sendTestNotification() },
                        onOpenDueList = { navigateTo(AppRoute.DueList) },
                        onStartReview = { startReview(it) },
                        onGoToStudy = { currentTab = 1 },
                        padding = padding
                    )

                    3 -> StatsScreen(
                        stats = learningStats,
                        levelInfo = levelInfo,
                        dueCount = dueWords.size,
                        onOpenDueList = { navigateTo(AppRoute.DueList) },
                        onGoToStudy = { currentTab = 1 },
                        padding = padding
                    )

                    else -> SettingsScreen(
                        settings = viewModel.appSettings.value,
                        onThemeModeChange = viewModel::setThemeMode,
                        onFontScaleChange = viewModel::updateFontScale,
                        onPickImage = { imagePicker.launch(arrayOf("image/*")) },
                        onClearImage = viewModel::clearBackgroundImage,
                        onAddMusic = { musicPicker.launch(arrayOf("audio/*")) },
                        onSelectTrack = viewModel::selectMusic,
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
                        padding = padding
                    )
                }
                }
            }
        }
        }
        AnimatedVisibility(
            visible = viewModel.decks.value.isEmpty(),
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(280))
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
private fun DeckListScreen(
    decks: List<Deck>,
    padding: PaddingValues,
    onUploadClick: () -> Unit,
    onDeckClick: (Deck) -> Unit,
    onDeleteClick: (Deck) -> Unit
) {
    if (decks.isEmpty()) {
        EmptyDecksState(padding, onUploadClick)
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(decks, key = { _, deck -> deck.id }) { _, deck ->
            DeckCard(deck, onDeckClick, onDeleteClick)
        }
    }
}

@Composable
private fun DeckCard(deck: Deck, onClick: (Deck) -> Unit, onDelete: (Deck) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().pressClickable { onClick(deck) }.glassEdge(),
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
                        else append(" · ${formatTime(deck.createdAt)}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!deck.isBuiltIn) {
                IconButton(onClick = { onDelete(deck) }) {
                    Icon(Icons.Default.Delete, contentDescription = "删除词库")
                }
            }
        }
    }
}

@Composable
private fun EmptyDecksState(padding: PaddingValues, onUploadClick: () -> Unit) {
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
            "支持 CSV / TSV / TXT / JSON / Markdown / HTML / XML / Excel(.xlsx)，导入后自动保存在本机。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUploadClick) {
            Icon(Icons.Default.FileUpload, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("上传单词库")
        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeckDetailScreen(
    deck: Deck,
    progress: Map<String, ProgressRecord>,
    onPlayAudio: (String) -> Unit,
    onBack: () -> Unit
) {
    var query by remember { mutableStateOf("") }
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
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(deck.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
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
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )
            Text(
                "共 ${deck.words.size} 个单词${if (query.isNotBlank()) " · 匹配 ${filtered.size} 个" else ""}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filtered) { index, word ->
                    WordRow(
                        index = index + 1,
                        word = word,
                        level = progress[deckProgressKey(deck.id, word.word)]?.effectiveLevel(),
                        onPlayAudio = onPlayAudio
                    )
                }
            }
        }
    }
}

@Composable
private fun WordRow(index: Int, word: Word, level: Int?, onPlayAudio: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                "$index.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(34.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        word.word,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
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
        }
    }
}

private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
