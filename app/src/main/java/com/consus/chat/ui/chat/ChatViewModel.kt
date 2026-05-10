package com.consus.chat.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.consus.chat.data.api.ConsusApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class Role { User, Assistant }

data class Message(
    val id: String = UUID.randomUUID().toString(),
    val role: Role,
    val content: String,
    val streaming: Boolean = false,
)

data class ChatUiState(
    val messages: List<Message> = emptyList(),
    val sending: Boolean = false,
    val error: String? = null,
    val sessionId: String = UUID.randomUUID().toString(),
)

class ChatViewModel(private val api: ConsusApi) : ViewModel() {

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var streamJob: Job? = null

    fun newChat() {
        streamJob?.cancel()
        _state.value = ChatUiState()
    }

    fun dismissError() {
        _state.value = _state.value.copy(error = null)
    }

    fun sendText(text: String) {
        if (text.isBlank() || _state.value.sending) return
        val userMsg = Message(role = Role.User, content = text.trim())
        appendMessage(userMsg)
        runStream { api.streamText(text.trim(), _state.value.sessionId) }
    }

    fun sendAudio(file: File) {
        if (_state.value.sending) return
        // Show a placeholder user message; the backend transcribes and streams the answer.
        appendMessage(Message(role = Role.User, content = "🎤 (audio message)"))
        runStream {
            api.streamAudio(file, _state.value.sessionId)
        }
    }

    private fun runStream(producer: () -> kotlinx.coroutines.flow.Flow<String>) {
        val placeholder = Message(role = Role.Assistant, content = "", streaming = true)
        appendMessage(placeholder)
        _state.value = _state.value.copy(sending = true, error = null)

        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            producer()
                .catch { e ->
                    updateMessage(placeholder.id) {
                        it.copy(content = "_Error: ${e.message}_", streaming = false)
                    }
                    _state.value = _state.value.copy(error = e.message)
                }
                .onCompletion { cause ->
                    updateMessage(placeholder.id) { it.copy(streaming = false) }
                    _state.value = _state.value.copy(sending = false)
                    if (cause != null && cause !is kotlinx.coroutines.CancellationException) {
                        _state.value = _state.value.copy(error = cause.message)
                    }
                }
                .collect { chunk ->
                    updateMessage(placeholder.id) { it.copy(content = it.content + chunk) }
                }
        }
    }

    private fun appendMessage(msg: Message) {
        _state.value = _state.value.copy(messages = _state.value.messages + msg)
    }

    private fun updateMessage(id: String, transform: (Message) -> Message) {
        _state.value = _state.value.copy(
            messages = _state.value.messages.map { if (it.id == id) transform(it) else it }
        )
    }
}
