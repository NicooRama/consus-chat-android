package com.consus.chat.ui.chat

import android.media.MediaPlayer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.consus.chat.data.PromptHistoryRepository
import com.consus.chat.data.SettingsRepository
import com.consus.chat.data.api.ChatMessageDto
import com.consus.chat.data.api.ConsusApi
import com.consus.chat.data.api.HealthStatus
import com.consus.chat.data.api.StreamEvent
import com.consus.chat.data.api.UiBlockDto
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class Role { User, Assistant }

data class Message(
    val id: String = UUID.randomUUID().toString(),
    val role: Role,
    val content: String,
    val streaming: Boolean = false,
    /** Latest narrative progress phrase shown in place of "Thinking…" until the first token arrives. */
    val phase: String? = null,
    /** Absolute path of the user's recorded audio file (kept in cacheDir until app process dies). */
    val audioPath: String? = null,
    /** Duration of the recorded audio in milliseconds, captured at send time. */
    val audioDurationMs: Int = 0,
    /** Structured UI blocks streamed alongside the answer (e.g. cards). */
    val uiBlocks: List<UiBlockDto> = emptyList(),
)

data class AudioPlaybackState(
    val playingMessageId: String? = null,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val isPlaying: Boolean = false,
)

data class ChatUiState(
    val messages: List<Message> = emptyList(),
    val sending: Boolean = false,
    val error: String? = null,
    val sessionId: String = UUID.randomUUID().toString(),
    val health: HealthStatus = HealthStatus.Unknown,
    val audio: AudioPlaybackState = AudioPlaybackState(),
    val recentPrompts: List<String> = emptyList(),
)

class ChatViewModel(
    private val api: ConsusApi,
    settingsRepo: SettingsRepository,
    private val promptHistory: PromptHistoryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var streamJob: Job? = null
    private var healthJob: Job? = null

    init {
        // Re-probe health whenever the configured endpoint/key changes.
        settingsRepo.flow
            .distinctUntilChanged()
            .onEach { refreshHealth() }
            .launchIn(viewModelScope)
        // Mirror prompt history into UI state.
        promptHistory.flow
            .onEach { history ->
                _state.value = _state.value.copy(recentPrompts = history)
            }
            .launchIn(viewModelScope)
    }

    fun refreshHealth() {
        healthJob?.cancel()
        healthJob = viewModelScope.launch {
            _state.value = _state.value.copy(health = HealthStatus.Checking)
            val result = api.checkHealth()
            _state.value = _state.value.copy(health = result)
        }
    }

    fun newChat() {
        streamJob?.cancel()
        releasePlayer()
        _state.value = ChatUiState(
            health = _state.value.health,
            recentPrompts = _state.value.recentPrompts,
        )
    }

    /**
     * Replace the current conversation with the messages from a previous session.
     * The backend reconstructs full graph context from its checkpointer keyed by
     * [sessionId], so any new message sent afterwards continues that thread.
     */
    fun resumeSession(sessionId: String, messages: List<ChatMessageDto>) {
        streamJob?.cancel()
        releasePlayer()
        val mapped = messages.map { dto ->
            Message(
                role = if (dto.role.equals("user", ignoreCase = true)) Role.User else Role.Assistant,
                content = dto.content,
                uiBlocks = dto.blocks.orEmpty(),
            )
        }
        _state.value = _state.value.copy(
            messages = mapped,
            sessionId = sessionId,
            sending = false,
            error = null,
            audio = AudioPlaybackState(),
        )
    }

    fun dismissError() {
        _state.value = _state.value.copy(error = null)
    }

    fun sendText(text: String) {
        if (text.isBlank() || _state.value.sending) return
        val trimmed = text.trim()
        val userMsg = Message(role = Role.User, content = trimmed)
        appendMessage(userMsg)
        viewModelScope.launch { promptHistory.add(trimmed) }
        runStream { api.streamText(trimmed, _state.value.sessionId) }
    }

    fun sendAudio(file: File) {
        if (_state.value.sending) return
        val durationMs = readAudioDurationMs(file)
        // Show a placeholder user message; the backend transcribes and streams the answer.
        appendMessage(
            Message(
                role = Role.User,
                content = "",
                audioPath = file.absolutePath,
                audioDurationMs = durationMs,
            )
        )
        runStream {
            api.streamAudio(file, _state.value.sessionId)
        }
    }

    private fun readAudioDurationMs(file: File): Int = try {
        val mp = MediaPlayer().apply { setDataSource(file.absolutePath); prepare() }
        val d = mp.duration
        mp.release()
        d.coerceAtLeast(0)
    } catch (_: Throwable) {
        0
    }

    // ---- Audio playback ------------------------------------------------------------------

    private var player: MediaPlayer? = null
    private var playerJob: Job? = null

    fun togglePlayback(message: Message) {
        val path = message.audioPath ?: return
        val current = _state.value.audio
        if (current.playingMessageId == message.id && current.isPlaying) {
            pausePlayback()
        } else if (current.playingMessageId == message.id && !current.isPlaying) {
            resumePlayback()
        } else {
            startPlayback(message.id, path)
        }
    }

    fun seekTo(messageId: String, positionMs: Int) {
        val current = _state.value.audio
        if (current.playingMessageId != messageId) return
        player?.seekTo(positionMs)
        _state.value = _state.value.copy(audio = current.copy(positionMs = positionMs))
    }

    private fun startPlayback(messageId: String, path: String) {
        releasePlayer()
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setDataSource(path)
            mp.prepare()
            mp.setOnCompletionListener {
                playerJob?.cancel()
                _state.value = _state.value.copy(
                    audio = _state.value.audio.copy(
                        isPlaying = false,
                        positionMs = 0,
                    ),
                )
            }
            mp.start()
            _state.value = _state.value.copy(
                audio = AudioPlaybackState(
                    playingMessageId = messageId,
                    positionMs = 0,
                    durationMs = mp.duration.coerceAtLeast(0),
                    isPlaying = true,
                ),
            )
            startProgressTicker()
        } catch (_: Throwable) {
            releasePlayer()
            _state.value = _state.value.copy(audio = AudioPlaybackState(), error = "Could not play audio")
        }
    }

    private fun pausePlayback() {
        player?.takeIf { it.isPlaying }?.pause()
        playerJob?.cancel()
        _state.value = _state.value.copy(audio = _state.value.audio.copy(isPlaying = false))
    }

    private fun resumePlayback() {
        player?.start() ?: return
        _state.value = _state.value.copy(audio = _state.value.audio.copy(isPlaying = true))
        startProgressTicker()
    }

    private fun startProgressTicker() {
        playerJob?.cancel()
        playerJob = viewModelScope.launch {
            while (true) {
                val mp = player ?: break
                if (!mp.isPlaying) break
                _state.value = _state.value.copy(
                    audio = _state.value.audio.copy(positionMs = mp.currentPosition),
                )
                delay(100)
            }
        }
    }

    private fun releasePlayer() {
        playerJob?.cancel()
        playerJob = null
        try { player?.release() } catch (_: Throwable) {}
        player = null
    }

    override fun onCleared() {
        super.onCleared()
        releasePlayer()
    }

    private fun runStream(producer: () -> kotlinx.coroutines.flow.Flow<StreamEvent>) {
        val placeholder = Message(role = Role.Assistant, content = "", streaming = true)
        appendMessage(placeholder)
        _state.value = _state.value.copy(sending = true, error = null)

        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            producer()
                .catch { e ->
                    updateMessage(placeholder.id) {
                        it.copy(content = "_Error: ${e.message}_", streaming = false, phase = null)
                    }
                    _state.value = _state.value.copy(error = e.message)
                }
                .onCompletion { cause ->
                    updateMessage(placeholder.id) { it.copy(streaming = false, phase = null) }
                    _state.value = _state.value.copy(sending = false)
                    if (cause != null && cause !is kotlinx.coroutines.CancellationException) {
                        _state.value = _state.value.copy(error = cause.message)
                    }
                }
                .collect { event ->
                    when (event) {
                        is StreamEvent.Phase -> updateMessage(placeholder.id) {
                            // Only show phase text while no answer tokens have arrived yet.
                            if (it.content.isEmpty()) it.copy(phase = event.text) else it
                        }
                        is StreamEvent.Token -> updateMessage(placeholder.id) {
                            it.copy(content = it.content + event.text, phase = null)
                        }
                        is StreamEvent.UiBlocks -> updateMessage(placeholder.id) {
                            it.copy(uiBlocks = it.uiBlocks + event.blocks, phase = null)
                        }
                        is StreamEvent.Error -> {
                            updateMessage(placeholder.id) {
                                it.copy(
                                    content = "_Error: ${event.text}_",
                                    streaming = false,
                                    phase = null,
                                )
                            }
                            _state.value = _state.value.copy(error = event.text)
                        }
                        StreamEvent.Done -> updateMessage(placeholder.id) {
                            it.copy(streaming = false, phase = null)
                        }
                    }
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
