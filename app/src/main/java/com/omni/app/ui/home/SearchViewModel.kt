package com.omni.app.ui.home

import android.app.Application
import android.util.LruCache
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.omni.app.data.prefs.dataStore
import com.omni.app.data.ytdlp.YtDlpManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray

class SearchViewModel(private val app: Application) : AndroidViewModel(app) {
    private val historyKey = stringPreferencesKey("search_history")
    private val mutableResults = MutableStateFlow<List<YtDlpManager.SearchResult>>(emptyList())
    val searchResults = mutableResults.asStateFlow()
    private val mutableSearching = MutableStateFlow(false)
    val isSearching = mutableSearching.asStateFlow()
    private val mutableError = MutableStateFlow<String?>(null)
    val error = mutableError.asStateFlow()
    private val cache = LruCache<String, Pair<Long, List<YtDlpManager.SearchResult>>>(20)
    val history =
        app.dataStore.data
            .map { prefs ->
                runCatching {
                        val array = JSONArray(prefs[historyKey] ?: "[]")
                        (0 until array.length()).map { array.getString(it) }
                    }
                    .getOrElse { emptyList() }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private var searchJob: Job? = null

    fun search(query: String) {
        searchJob?.cancel()
        val term = query.trim()
        mutableError.value = null
        if (term.isBlank()) {
            clearResults()
            return
        }
        val key = term.lowercase()
        val cached = cache.get(key)?.takeIf { System.currentTimeMillis() - it.first < 5 * 60_000L }
        if (cached != null) {
            mutableResults.value = cached.second
            mutableSearching.value = false
            return
        }
        mutableResults.value = emptyList()
        searchJob =
            viewModelScope.launch {
                mutableSearching.value = true
                try {
                    delay(450)
                    val results = YtDlpManager.searchVideos(term, app)
                    mutableResults.value = results
                    if (results.isNotEmpty()) {
                        cache.put(key, System.currentTimeMillis() to results)
                        app.dataStore.edit { prefs ->
                            val old =
                                runCatching { JSONArray(prefs[historyKey] ?: "[]") }
                                    .getOrElse { JSONArray() }
                            val previous = (0 until old.length()).map { old.optString(it) }
                            val recent =
                                (listOf(term) +
                                        previous.filterNot { it.equals(term, ignoreCase = true) })
                                    .take(12)
                            prefs[historyKey] = JSONArray(recent).toString()
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    mutableError.value =
                        "Search could not finish. Check your connection and try again."
                } finally {
                    if (isActive) mutableSearching.value = false
                }
            }
    }

    fun clearHistory() {
        viewModelScope.launch { app.dataStore.edit { it.remove(historyKey) } }
    }

    fun clearResults() {
        searchJob?.cancel()
        mutableResults.value = emptyList()
        mutableSearching.value = false
        mutableError.value = null
    }
}
