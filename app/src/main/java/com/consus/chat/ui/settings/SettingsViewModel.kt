package com.consus.chat.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.consus.chat.data.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SettingsUiState(
    val baseUrl: String = "",
    val apiKey: String = "",
    val loaded: Boolean = false,
)

class SettingsViewModel(private val repo: SettingsRepository) : ViewModel() {
    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val s = repo.current()
            _state.value = SettingsUiState(s.baseUrl, s.apiKey, loaded = true)
        }
    }

    fun update(baseUrl: String, apiKey: String) {
        _state.value = _state.value.copy(baseUrl = baseUrl, apiKey = apiKey)
    }

    fun save(onDone: () -> Unit) {
        viewModelScope.launch {
            val cur = _state.value
            repo.save(cur.baseUrl, cur.apiKey)
            onDone()
        }
    }
}
