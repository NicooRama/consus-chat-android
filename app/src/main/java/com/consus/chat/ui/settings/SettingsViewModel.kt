package com.consus.chat.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.consus.chat.data.SettingsRepository
import com.consus.chat.sync.SettingsSync
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SettingsUiState(
    val baseUrl: String = "",
    val apiKey: String = "",
    val loaded: Boolean = false,
    val watchSync: String? = null,
    val syncing: Boolean = false,
)

class SettingsViewModel(
    private val repo: SettingsRepository,
    private val appContext: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val s = repo.current()
            _state.value = SettingsUiState(s.baseUrl, s.apiKey, loaded = true)
        }
    }

    fun update(baseUrl: String, apiKey: String) {
        _state.value = _state.value.copy(baseUrl = baseUrl, apiKey = apiKey, watchSync = null)
    }

    fun save(onDone: () -> Unit) {
        viewModelScope.launch {
            val cur = _state.value
            repo.save(cur.baseUrl, cur.apiKey)
            // Best effort: keep the watch app in sync without a second tap. It has no
            // usable way to type these in, so every save republishes them.
            SettingsSync.push(appContext, cur.baseUrl, cur.apiKey)
            onDone()
        }
    }

    /** Explicit "send to watch", for when the watch app is installed after the fact. */
    fun syncToWatch() {
        val cur = _state.value
        if (cur.syncing) return
        _state.value = cur.copy(syncing = true, watchSync = null)
        viewModelScope.launch {
            repo.save(cur.baseUrl, cur.apiKey)
            val message = when (val result = SettingsSync.push(appContext, cur.baseUrl, cur.apiKey)) {
                is SettingsSync.PushResult.Sent ->
                    "Sent to ${result.nodes.joinToString()}"
                SettingsSync.PushResult.NoWatch ->
                    "No watch connected — settings will sync when it reconnects"
                is SettingsSync.PushResult.Failed ->
                    "Sync failed: ${result.message}"
            }
            _state.value = _state.value.copy(syncing = false, watchSync = message)
        }
    }
}
