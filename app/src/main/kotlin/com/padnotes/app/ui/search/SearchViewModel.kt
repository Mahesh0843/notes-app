package com.padnotes.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.padnotes.app.data.SettingsRepository
import com.padnotes.app.recognition.HandwritingIndex
import com.padnotes.app.recognition.IndexState
import com.padnotes.app.recognition.LANGUAGES
import com.padnotes.app.recognition.Search
import com.padnotes.app.recognition.SearchResults
import com.padnotes.app.recognition.wordsOf
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val search: Search,
    private val index: HandwritingIndex,
    settings: SettingsRepository,
) : ViewModel() {
    val query = MutableStateFlow("")

    /** Null while nothing was asked for, or the answer is not there yet. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val results: StateFlow<SearchResults?> = query.map { it.trim() }.distinctUntilChanged()
        .flatMapLatest { if (wordsOf(it).isEmpty()) flowOf(null) else search.find(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val reading: StateFlow<IndexState> = index.state

    /** The language that is or would be used. */
    val language: StateFlow<String> = settings.settings.map { it.handwriting ?: suggested() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, settings.settings.value.handwriting ?: suggested())

    /** Continues reading where it was interrupted, if it is turned on. */
    fun start() = index.start()

    fun turnOn(language: String) = index.setLanguage(language)

    fun turnOff() = index.setLanguage(null)

    fun tryAgain() = index.tryAgain()

    private fun suggested(): String {
        val here = Locale.getDefault()
        return LANGUAGES.find { it == here.toLanguageTag() } ?: LANGUAGES.find { it.substringBefore('-') == here.language } ?: LANGUAGES.first()
    }
}
