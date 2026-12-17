package com.example.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.DecoderPreference
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import com.example.data.repository.VideoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repository: VideoRepository
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = repository.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserPreferences()
    )

    private val _isScanningDevice = MutableStateFlow(false)
    val isScanningDevice: StateFlow<Boolean> = _isScanningDevice

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setDefaultSpeed(speed: Float) {
        viewModelScope.launch { repository.setDefaultSpeed(speed) }
    }

    fun setSkipSeconds(seconds: Int) {
        viewModelScope.launch { repository.setSkipSeconds(seconds) }
    }

    fun setSubtitleSizeSp(sizeSp: Float) {
        viewModelScope.launch { repository.setSubtitleSizeSp(sizeSp) }
    }

    fun setSubtitleBgOpacity(opacity: Float) {
        viewModelScope.launch { repository.setSubtitleBgOpacity(opacity) }
    }

    fun setDecoderPreference(preference: DecoderPreference) {
        viewModelScope.launch { repository.setDecoderPreference(preference) }
    }

    fun setPipEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setPipEnabled(enabled) }
    }

    fun setBackgroundPlayEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setBackgroundPlayEnabled(enabled) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearPlaybackHistory()
            _feedbackMessage.value = "Playback history cleared"
        }
    }

    fun scanDeviceVideos() {
        viewModelScope.launch {
            _isScanningDevice.value = true
            runCatching { repository.scanDeviceVideos() }
                .onSuccess { count ->
                    _feedbackMessage.value = "Scanned $count video${if (count == 1) "" else "s"} on device"
                }
                .onFailure {
                    _feedbackMessage.value = "Could not scan device videos"
                }
            _isScanningDevice.value = false
        }
    }

    fun showMessage(msg: String) {
        _feedbackMessage.value = msg
    }

    fun clearMessage() {
        _feedbackMessage.value = null
    }
}
