package com.consus.chat.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.consus.chat.data.api.ChatMessageDto
import com.consus.chat.data.api.ConsusApi
import com.consus.chat.data.api.SessionSummaryDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HistoryListState(
    val loading: Boolean = false,
    val sessions: List<SessionSummaryDto> = emptyList(),
    val error: String? = null,
    val deletingSessionId: String? = null,
    val resumingSessionId: String? = null,
)

/**
 * Backs the chat-history feature: list, resume, and deletion.
 *
 * Scoped to the `history` nav-graph so it survives navigation between the list and any
 * future sub-screens, but is reset whenever the user leaves the history graph.
 */
class ChatHistoryViewModel(
    private val api: ConsusApi,
) : ViewModel() {

    private val _list = MutableStateFlow(HistoryListState())
    val list: StateFlow<HistoryListState> = _list.asStateFlow()

    fun loadSessions() {
        if (_list.value.loading) return
        _list.value = _list.value.copy(loading = true, error = null)
        viewModelScope.launch {
            runCatching { api.listSessions() }
                .onSuccess { sessions ->
                    _list.value = _list.value.copy(loading = false, sessions = sessions)
                }
                .onFailure { e ->
                    _list.value = _list.value.copy(
                        loading = false,
                        error = e.message ?: "Could not load sessions",
                    )
                }
        }
    }

    /** Fetch full message history for [sessionId] and hand it to the chat screen via [onResumed]. */
    fun resumeSession(
        sessionId: String,
        onResumed: (sessionId: String, messages: List<ChatMessageDto>) -> Unit,
    ) {
        if (_list.value.resumingSessionId != null || _list.value.deletingSessionId != null) return
        _list.value = _list.value.copy(resumingSessionId = sessionId, error = null)
        viewModelScope.launch {
            runCatching { api.getSession(sessionId) }
                .onSuccess { detail ->
                    _list.value = _list.value.copy(resumingSessionId = null)
                    onResumed(detail.session_id, detail.messages)
                }
                .onFailure { e ->
                    _list.value = _list.value.copy(
                        resumingSessionId = null,
                        error = e.message ?: "Could not load conversation",
                    )
                }
        }
    }

    fun deleteSession(sessionId: String) {
        if (_list.value.deletingSessionId != null || _list.value.resumingSessionId != null) return
        _list.value = _list.value.copy(deletingSessionId = sessionId, error = null)
        viewModelScope.launch {
            runCatching { api.deleteSession(sessionId) }
                .onSuccess {
                    _list.value = _list.value.copy(
                        deletingSessionId = null,
                        sessions = _list.value.sessions.filterNot { it.session_id == sessionId },
                    )
                }
                .onFailure { e ->
                    _list.value = _list.value.copy(
                        deletingSessionId = null,
                        error = e.message ?: "Could not delete conversation",
                    )
                }
        }
    }

    fun dismissError() {
        _list.value = _list.value.copy(error = null)
    }
}
