package com.example.vocabapp

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.DeckRepository
import com.example.vocabapp.data.ImportOutcome
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.ProgressRepository
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DeckRepository(application)
    private val progressRepository = ProgressRepository(application)

    val decks = mutableStateOf<List<Deck>>(emptyList())
    val progress = mutableStateOf<Map<String, ProgressRecord>>(emptyMap())
    val message = mutableStateOf<String?>(null)
    val isBusy = mutableStateOf(false)

    init {
        refresh()
    }

    fun refresh() = viewModelScope.launch {
        decks.value = repository.loadDecks()
        progress.value = progressRepository.load()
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
        if (outcome.deck != null) decks.value = repository.loadDecks()
        isBusy.value = false
        notifyOutcome(outcome)
    }

    fun importText(name: String, text: String) = viewModelScope.launch {
        isBusy.value = true
        val outcome = repository.importText(name, text)
        if (outcome.deck != null) decks.value = repository.loadDecks()
        isBusy.value = false
        notifyOutcome(outcome)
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
