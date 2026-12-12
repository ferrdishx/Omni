package com.omni.app.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive

import com.omni.app.data.ytdlp.YtDlpManager

class SearchViewModel(private val app: Application) : AndroidViewModel(app) {
    private val _searchResults = MutableStateFlow<List<YtDlpManager.SearchResult>>(emptyList())
    val searchResults = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching = _isSearching.asStateFlow()

    private var searchJob: Job? = null

    fun search(query: String) {
        searchJob?.cancel()

        if (query.isBlank()) {
            clearResults()
            return
        }

        searchJob = viewModelScope.launch {
            _isSearching.value = true
            try {
                delay(500)

                _searchResults.value = YtDlpManager.searchVideos(query, app)
            } finally {
                if (isActive) _isSearching.value = false
            }
        }
    }

    fun clearResults() {
        searchJob?.cancel()
        _searchResults.value = emptyList()
        _isSearching.value = false
    }
}