package com.example.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.SortOption
import com.example.data.model.UserPreferences
import com.example.data.model.VideoRecord
import com.example.data.model.WatchedFolder
import com.example.data.repository.VideoRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryUiState(
    val continueWatching: List<VideoRecord> = emptyList(),
    val recentlyPlayed: List<VideoRecord> = emptyList(),
    val allVideos: List<VideoRecord> = emptyList(),
    val folders: List<WatchedFolder> = emptyList(),
    val folderVideoCounts: Map<String, Int> = emptyMap(),
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val sortOption: SortOption = SortOption.NAME,
    val isScanning: Boolean = false,
    val statusMessage: String? = null
)

class LibraryViewModel(
    private val repository: VideoRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val isSearchActive = MutableStateFlow(false)
    private val isScanning = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    var hasAttemptedStartupScan: Boolean = false
        private set

    fun markStartupScanAttempted() {
        hasAttemptedStartupScan = true
    }

    private val baseDataFlow = combine(
        repository.continueWatching,
        repository.recentlyPlayed,
        repository.allVideos,
        repository.watchedFolders,
        repository.preferences
    ) { continueList, recentList, allList, folders, prefs ->
        BaseData(continueList, recentList, allList, folders, prefs)
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        baseDataFlow,
        searchQuery,
        isSearchActive,
        isScanning,
        statusMessage
    ) { base, query, searchOpen, scanning, message ->
        val sortedAll = sortVideos(base.allVideos, base.prefs.sortOption)
        val filteredAll = if (query.isBlank()) {
            sortedAll
        } else {
            sortedAll.filter { it.displayName.contains(query.trim(), ignoreCase = true) }
        }
        val filteredContinue = if (query.isBlank()) {
            base.continueWatching
        } else {
            base.continueWatching.filter { it.displayName.contains(query.trim(), ignoreCase = true) }
        }
        val filteredRecent = if (query.isBlank()) {
            base.recentlyPlayed
        } else {
            base.recentlyPlayed.filter { it.displayName.contains(query.trim(), ignoreCase = true) }
        }
        val counts = base.allVideos.groupingBy { it.folderUri }.eachCount()

        LibraryUiState(
            continueWatching = filteredContinue,
            recentlyPlayed = filteredRecent,
            allVideos = filteredAll,
            folders = base.folders,
            folderVideoCounts = counts,
            searchQuery = query,
            isSearchActive = searchOpen,
            sortOption = base.prefs.sortOption,
            isScanning = scanning,
            statusMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState()
    )

    fun observeFolderVideos(folderUri: String): Flow<List<VideoRecord>> {
        return combine(
            repository.videosForFolder(folderUri),
            repository.preferences,
            searchQuery
        ) { videos, prefs, query ->
            val sorted = sortVideos(videos, prefs.sortOption)
            if (query.isBlank()) sorted
            else sorted.filter { it.displayName.contains(query.trim(), ignoreCase = true) }
        }
    }

    fun setSearchActive(active: Boolean) {
        isSearchActive.value = active
        if (!active) searchQuery.value = ""
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setSortOption(option: SortOption) {
        viewModelScope.launch {
            repository.setSortOption(option)
        }
    }

    fun addSafFolder(treeUri: Uri) {
        viewModelScope.launch {
            isScanning.value = true
            runCatching {
                repository.addSafFolder(treeUri)
            }.onSuccess { count ->
                statusMessage.value = if (count == 0) {
                    "No supported videos found in folder"
                } else {
                    "Added $count video${if (count == 1) "" else "s"}"
                }
            }.onFailure {
                statusMessage.value = "Could not access selected folder"
            }
            isScanning.value = false
        }
    }

    fun openDirectVideo(uri: Uri, onReady: (VideoRecord) -> Unit) {
        viewModelScope.launch {
            val record = repository.openDirectVideo(uri)
            if (record != null) {
                onReady(record)
            } else {
                statusMessage.value = "Unable to open selected video file"
            }
        }
    }

    fun scanDeviceVideos() {
        viewModelScope.launch {
            isScanning.value = true
            runCatching {
                repository.scanDeviceVideos()
            }.onSuccess { count ->
                statusMessage.value = "Found $count video${if (count == 1) "" else "s"} on device"
            }.onFailure {
                statusMessage.value = "Failed to scan device videos"
            }
            isScanning.value = false
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            isScanning.value = true
            runCatching { repository.refreshAllFolders() }
            isScanning.value = false
        }
    }

    fun removeVideoFromLibrary(uriString: String) {
        viewModelScope.launch {
            repository.removeVideoFromLibrary(uriString)
        }
    }

    fun removeFolder(treeUri: String) {
        viewModelScope.launch {
            repository.removeFolder(treeUri)
        }
    }

    fun resetProgress(uriString: String) {
        viewModelScope.launch {
            repository.resetVideoProgress(uriString)
        }
    }

    fun showStatus(message: String) {
        statusMessage.value = message
    }

    fun clearStatus() {
        statusMessage.value = null
    }

    private fun sortVideos(list: List<VideoRecord>, sortOption: SortOption): List<VideoRecord> {
        return when (sortOption) {
            SortOption.NAME -> list.sortedBy { it.displayName.lowercase() }
            SortOption.DATE -> list.sortedByDescending { it.dateAddedMs }
            SortOption.SIZE -> list.sortedByDescending { it.sizeBytes }
        }
    }

    private data class BaseData(
        val continueWatching: List<VideoRecord>,
        val recentlyPlayed: List<VideoRecord>,
        val allVideos: List<VideoRecord>,
        val folders: List<WatchedFolder>,
        val prefs: UserPreferences
    )
}
