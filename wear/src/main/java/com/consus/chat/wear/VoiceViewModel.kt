package com.consus.chat.wear

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.consus.chat.audio.AudioRecorder
import com.consus.chat.audio.SpeechTranscriber
import com.consus.chat.data.SettingsRepository
import com.consus.chat.data.api.ConsusApi
import com.consus.chat.data.api.StreamEvent
import com.consus.chat.data.api.UiBlockDto
import com.consus.chat.sync.SettingsSync
import com.consus.chat.wear.data.SttMode
import com.consus.chat.wear.data.WearPrefs
import com.consus.chat.wear.speech.Speaker
import com.consus.chat.wear.sync.AudioTurnSender
import com.consus.chat.wear.sync.TurnRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class Stage { Idle, Listening, Thinking, Speaking }

data class VoiceUiState(
    val stage: Stage = Stage.Idle,
    val transcript: String = "",
    val progress: String = "",
    val answer: String = "",
    val error: String? = null,
    val blocks: List<UiBlockDto> = emptyList(),
    val sttMode: SttMode = SttMode.OnDevice,
    val activeMode: SttMode = SttMode.OnDevice,
    /** Set once per backend-transcription turn, as soon as the route is settled. */
    val route: TurnRoute? = null,
    val autoStopOnSilence: Boolean = true,
    val baseUrl: String = "",
    val configured: Boolean = false,
    val micGranted: Boolean = false,
    val syncing: Boolean = false,
    val syncMessage: String? = null,
)

/**
 * Drives the single interaction the watch supports: tap, talk, the backend answers, and
 * the watch reads that answer out loud.
 */
class VoiceViewModel(
    private val api: ConsusApi,
    private val audioTurns: AudioTurnSender,
    private val settings: SettingsRepository,
    private val prefs: WearPrefs,
    private val recorder: AudioRecorder,
    private val transcriber: SpeechTranscriber,
    private val speaker: Speaker,
    private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private var sessionId: String = ""
    private var streamJob: Job? = null
    private val speechBuffer = StringBuilder()
    private var streamFinished = true

    /**
     * How the turn in flight is being transcribed. Not always the configured mode: an
     * on-device turn falls back to the backend when the watch has no recognizer.
     */
    private var activeMode: SttMode = SttMode.OnDevice

    /** Watches the mic level while recording. Always on: it both cuts on silence and
     *  decides whether the take carried any speech worth uploading. */
    private var silenceJob: Job? = null
    private var voicedMs = 0L
    private var recordingMs = 0L
    private var peakAmplitude = 0

    /**
     * Set when the app comes to the foreground. Consumed as soon as the mic permission
     * and the backend settings are both known — at a cold start the resume callback
     * usually wins the race against DataStore.
     */
    private var pendingAutoListen = false

    init {
        viewModelScope.launch {
            settings.flow.collect { s ->
                _state.value = _state.value.copy(
                    baseUrl = s.baseUrl,
                    configured = s.baseUrl.isNotBlank() && s.apiKey.isNotBlank(),
                )
                tryAutoListen()
            }
        }
        viewModelScope.launch {
            prefs.flow.collect { p ->
                _state.value = _state.value.copy(
                    sttMode = p.sttMode,
                    autoStopOnSilence = p.autoStopOnSilence,
                )
            }
        }
        viewModelScope.launch { sessionId = prefs.ensureSessionId() }
        // The listener service only fires while the data item changes. Pulling on start
        // covers the watch app being installed after the phone already pushed.
        viewModelScope.launch { pullFromPhone(announce = false) }

        speaker.onIdle = {
            if (streamFinished && _state.value.stage == Stage.Speaking) {
                _state.value = _state.value.copy(stage = Stage.Idle)
            }
        }
        speaker.onError = { message ->
            _state.value = _state.value.copy(error = message)
        }
    }

    fun onMicPermission(granted: Boolean) {
        _state.value = _state.value.copy(micGranted = granted)
        tryAutoListen()
    }

    /**
     * Called on every ON_RESUME: opening the app — or just raising your wrist — should
     * start a turn, without a tap the watch makes awkward anyway.
     */
    fun onAppForegrounded() {
        pendingAutoListen = true
        tryAutoListen()
    }

    private fun tryAutoListen() {
        if (!pendingAutoListen) return
        val s = _state.value
        if (s.stage != Stage.Idle) {
            // A turn is already running — coming back to it is not a request to start a
            // new one. Drop the intent instead of letting it fire at some later moment.
            pendingAutoListen = false
            return
        }
        // Not ready yet: keep the intent pending. At a cold start onResume() usually beats
        // both the permission check and the first DataStore emission.
        if (!s.micGranted || !s.configured) return
        pendingAutoListen = false
        beginListening()
    }

    /** One button, four meanings: whatever makes sense for the current stage. */
    fun onMicTap() {
        when (_state.value.stage) {
            Stage.Idle -> beginListening()
            Stage.Listening -> finishListening()
            Stage.Thinking, Stage.Speaking -> cancel()
        }
    }

    fun cancel() {
        streamJob?.cancel()
        streamJob = null
        stopSilenceWatch()
        // An explicit cancel means "not now": do not let a queued auto-listen fire.
        pendingAutoListen = false
        speaker.stop()
        runCatching { transcriber.stop() }
        runCatching { recorder.cancel() }
        speechBuffer.setLength(0)
        streamFinished = true
        _state.value = _state.value.copy(stage = Stage.Idle, progress = "")
    }

    fun setSttMode(mode: SttMode) {
        viewModelScope.launch { prefs.setSttMode(mode) }
    }

    fun setAutoStopOnSilence(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoStopOnSilence(enabled) }
    }

    fun newSession() {
        cancel()
        viewModelScope.launch {
            sessionId = prefs.newSession()
            _state.value = _state.value.copy(
                transcript = "",
                answer = "",
                blocks = emptyList(),
                progress = "",
                error = null,
            )
        }
    }

    /** Re-reads whatever the phone last published on the Data Layer. */
    fun resyncFromPhone() {
        if (_state.value.syncing) return
        _state.value = _state.value.copy(syncing = true, syncMessage = null)
        viewModelScope.launch { pullFromPhone(announce = true) }
    }

    private suspend fun pullFromPhone(announce: Boolean) {
        val payload = SettingsSync.pull(appContext)
        if (payload != null) {
            settings.save(payload.baseUrl, payload.apiKey)
        }
        if (announce) {
            _state.value = _state.value.copy(
                syncing = false,
                syncMessage = if (payload != null) {
                    "Sincronizado"
                } else {
                    "El teléfono no envió nada todavía"
                },
            )
        }
    }

    // ---- listening -------------------------------------------------------

    private fun beginListening() {
        val current = _state.value
        if (!current.micGranted) {
            _state.value = current.copy(error = "Falta el permiso de micrófono")
            return
        }
        if (!current.configured) {
            _state.value = current.copy(
                error = "Configurá el reloj desde Consus Chat en el teléfono",
            )
            return
        }
        speaker.stop()
        // Not every Wear OS build ships a RecognitionService. Rather than dead-ending,
        // this turn records audio and lets Whisper transcribe it instead.
        activeMode = if (current.sttMode == SttMode.OnDevice && !transcriber.isAvailable) {
            SttMode.Backend
        } else {
            current.sttMode
        }
        _state.value = current.copy(
            stage = Stage.Listening,
            activeMode = activeMode,
            route = null,
            transcript = "",
            answer = "",
            blocks = emptyList(),
            progress = "",
            error = if (activeMode != current.sttMode) {
                "Sin dictado en el reloj: se envía el audio"
            } else {
                null
            },
        )
        when (activeMode) {
            SttMode.OnDevice -> startOnDeviceStt()
            SttMode.Backend -> startRecording()
        }
    }

    private fun startOnDeviceStt() {
        transcriber.start(
            language = "es-AR",
            onPartial = { text -> _state.value = _state.value.copy(transcript = text) },
            onFinal = { text ->
                _state.value = _state.value.copy(transcript = text)
                sendText(text)
            },
            onError = { message ->
                _state.value = _state.value.copy(stage = Stage.Idle, error = message)
            },
            onEnd = {
                // Reached without a final result (no speech, or an error already shown).
                if (_state.value.stage == Stage.Listening) {
                    _state.value = _state.value.copy(stage = Stage.Idle)
                }
            },
        )
    }

    private fun startRecording() {
        try {
            recorder.start()
        } catch (t: Throwable) {
            Log.w(TAG, "recorder failed to start", t)
            _state.value = _state.value.copy(
                stage = Stage.Idle,
                error = "No se pudo abrir el micrófono",
            )
            return
        }
        startMicWatch()
    }

    /**
     * Polls the mic level for as long as we are recording.
     *
     * MediaRecorder has no VAD, so this is a plain peak-amplitude gate. It does two jobs:
     * it ends the take once you stop talking (when that setting is on), and it measures
     * how much of the take was actually voiced — silence must never reach Whisper, which
     * answers silence by inventing subtitles.
     */
    private fun startMicWatch() {
        silenceJob?.cancel()
        voicedMs = 0L
        recordingMs = 0L
        peakAmplitude = 0
        silenceJob = viewModelScope.launch {
            var silentFor = 0L
            while (isActive) {
                delay(POLL_MS)
                recordingMs += POLL_MS
                val amplitude = recorder.maxAmplitude()
                if (amplitude > peakAmplitude) peakAmplitude = amplitude

                if (amplitude >= SPEECH_LEVEL) {
                    voicedMs += POLL_MS
                    silentFor = 0L
                } else if (voicedMs > 0L && amplitude < SILENCE_LEVEL) {
                    silentFor += POLL_MS
                }

                val autoStop = _state.value.autoStopOnSilence
                if (autoStop && voicedMs > 0L && silentFor >= SILENCE_HOLD_MS) {
                    finishListening()
                    return@launch
                }
                if (autoStop && voicedMs == 0L && recordingMs >= NO_SPEECH_TIMEOUT_MS) {
                    discardTake()
                    return@launch
                }
                // Applies even with auto-stop off, so a forgotten recording cannot run
                // until the mic or the battery gives up.
                if (recordingMs >= MAX_RECORDING_MS) {
                    finishListening()
                    return@launch
                }
            }
        }
    }

    /** True when the take holds enough real speech to be worth transcribing. */
    private fun hasUsableSpeech(): Boolean =
        voicedMs >= MIN_VOICED_MS && peakAmplitude >= SPEECH_LEVEL

    /** Drops the current recording without sending it anywhere. */
    private fun discardTake() {
        stopSilenceWatch()
        runCatching { recorder.stop() }.getOrNull()?.delete()
        _state.value = _state.value.copy(stage = Stage.Idle, error = "No te escuché")
    }

    private fun stopSilenceWatch() {
        silenceJob?.cancel()
        silenceJob = null
    }

    private fun finishListening() {
        stopSilenceWatch()
        when (activeMode) {
            // The final result arrives through the recognizer callback.
            SttMode.OnDevice -> transcriber.stop()
            SttMode.Backend -> {
                val file = recorder.stop()
                when {
                    file == null -> _state.value = _state.value.copy(
                        stage = Stage.Idle,
                        error = "No se grabó audio",
                    )
                    // Uploading silence is worse than uploading nothing: Whisper answers
                    // it with invented subtitle lines and the agent replies to those.
                    !hasUsableSpeech() -> {
                        file.delete()
                        _state.value = _state.value.copy(
                            stage = Stage.Idle,
                            error = "No te escuché",
                        )
                    }
                    else -> {
                        _state.value = _state.value.copy(transcript = "Audio enviado")
                        sendAudio(file)
                    }
                }
            }
        }
    }

    // ---- talking to the backend -----------------------------------------

    private fun sendText(text: String) {
        if (text.isBlank()) {
            _state.value = _state.value.copy(stage = Stage.Idle)
            return
        }
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            collectStream(api.streamText(text, sessionId))
        }
    }

    private fun sendAudio(file: File) {
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            val events = audioTurns.stream(file, sessionId) { route ->
                _state.value = _state.value.copy(route = route)
            }
            collectStream(events) { file.delete() }
        }
    }

    private suspend fun collectStream(
        events: Flow<StreamEvent>,
        cleanup: () -> Unit = {},
    ) {
        speechBuffer.setLength(0)
        streamFinished = false
        _state.value = _state.value.copy(stage = Stage.Thinking, progress = "")
        try {
            events.collect { event ->
                when (event) {
                    is StreamEvent.Phase ->
                        _state.value = _state.value.copy(progress = event.text)

                    is StreamEvent.Token -> {
                        val s = _state.value
                        _state.value = s.copy(
                            stage = Stage.Speaking,
                            progress = "",
                            answer = s.answer + event.text,
                        )
                        feedSpeech(event.text)
                    }

                    // Cards are rendered but never spoken: feedSpeech() is reachable
                    // only from Token above, so the narration stays the LLM's prose.
                    is StreamEvent.UiBlocks ->
                        _state.value = _state.value.copy(blocks = event.blocks)

                    is StreamEvent.Error ->
                        _state.value = _state.value.copy(error = event.text)

                    StreamEvent.Done -> Unit
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "stream failed", t)
            _state.value = _state.value.copy(error = t.message ?: "Error de red")
        } finally {
            cleanup()
        }
        finishStream()
    }

    private fun finishStream() {
        flushSpeech()
        streamFinished = true
        _state.value = _state.value.copy(
            stage = if (speaker.isBusy) Stage.Speaking else Stage.Idle,
            progress = "",
        )
    }

    // ---- speech chunking -------------------------------------------------

    /** Hands whole sentences to the TTS engine as soon as they are complete. */
    private fun feedSpeech(token: String) {
        speechBuffer.append(token)
        while (true) {
            val cut = sentenceCut(speechBuffer) ?: break
            val chunk = speechBuffer.substring(0, cut)
            speechBuffer.delete(0, cut)
            speaker.speak(chunk)
        }
    }

    private fun flushSpeech() {
        if (speechBuffer.isNotEmpty()) {
            speaker.speak(speechBuffer.toString())
            speechBuffer.setLength(0)
        }
    }

    private fun sentenceCut(buffer: StringBuilder): Int? {
        for (i in buffer.indices) {
            if (buffer[i] !in SENTENCE_ENDINGS) continue
            // Decimals like 3.5 must not split: only cut where a sentence really ends.
            val next = buffer.getOrNull(i + 1) ?: return i + 1
            if (next.isWhitespace()) return i + 1
        }
        if (buffer.length < MAX_CHUNK) return null
        // No punctuation in a long while: cut on the last word boundary so the engine
        // does not sit silent waiting for a period that never comes.
        val fallback = buffer.lastIndexOf(" ", MAX_CHUNK)
        return if (fallback > 0) fallback + 1 else null
    }

    override fun onCleared() {
        streamJob?.cancel()
        silenceJob?.cancel()
        speaker.shutdown()
        transcriber.destroy()
        recorder.cancel()
        super.onCleared()
    }

    private companion object {
        const val TAG = "VoiceViewModel"
        const val MAX_CHUNK = 220
        val SENTENCE_ENDINGS = charArrayOf('.', '!', '?', '\n', ';', ':')

        // Silence gate. MediaRecorder amplitudes run 0..32767; these are starting points
        // tuned for a watch mic held at arm's length and may need adjusting per device.
        const val POLL_MS = 100L
        const val SPEECH_LEVEL = 1_500
        const val SILENCE_LEVEL = 900
        const val SILENCE_HOLD_MS = 1_500L
        const val NO_SPEECH_TIMEOUT_MS = 5_000L
        const val MAX_RECORDING_MS = 30_000L

        /** Below this much voiced audio the take is treated as silence and never sent. */
        const val MIN_VOICED_MS = 300L
    }
}
