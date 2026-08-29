package com.consus.chat.data.api

import android.util.Log
import com.consus.chat.data.Settings
import com.consus.chat.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.MediaType.Companion.toMediaType
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

@Serializable
data class ChatResponseDto(val response: String, val session_id: String)

@Serializable
data class SessionSummaryDto(
    val session_id: String,
    val title: String,
    val last_message_at: String,
    val message_count: Int,
)

@Serializable
data class SessionListResponseDto(val sessions: List<SessionSummaryDto>)

@Serializable
data class ChatMessageDto(
    val session_id: String,
    val role: String,
    val content: String,
    val trace_name: String = "",
    val created_at: String,
    val blocks: List<UiBlockDto>? = null,
)

@Serializable
data class SessionDetailResponseDto(
    val session_id: String,
    val title: String,
    val messages: List<ChatMessageDto>,
)

@Serializable
data class SessionDeleteResponseDto(
    val session_id: String,
    val deleted_messages: Int,
    val checkpoint_cleared: Boolean,
)

@Serializable
private data class HealthDto(val status: String = "")

enum class HealthStatus { Unknown, Checking, Ok, Degraded, Unreachable }

sealed class StreamEvent {
    data class Phase(val text: String) : StreamEvent()
    data class Token(val text: String) : StreamEvent()
    data class UiBlocks(val blocks: List<UiBlockDto>) : StreamEvent()
    data class Error(val text: String) : StreamEvent()
    data object Done : StreamEvent()
}

@Serializable
data class UiBlockDto(
    val component: String,
    val props: JsonObject = JsonObject(emptyMap()),
)

@Serializable
private data class UiBlocksPayloadDto(val blocks: List<UiBlockDto> = emptyList())

@Serializable
private data class SsePayload(val text: String = "")

@Serializable
private data class ErrorDetailDto(val detail: String = "")

private const val TAG = "ConsusApi"

class ConsusApi(private val settingsRepo: SettingsRepository) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // streaming: no read timeout
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun requireSettings(): Settings {
        val s = settingsRepo.current()
        require(s.baseUrl.isNotBlank() && s.apiKey.isNotBlank()) {
            "Missing base URL or API key. Configure them in Settings."
        }
        return s
    }

    /** Per-call client with a real read timeout so /health fails fast instead of hanging. */
    private val healthClient: OkHttpClient by lazy {
        client.newBuilder()
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    /** GET /health — unauthenticated reachability + status probe. */
    suspend fun checkHealth(): HealthStatus = withContext(Dispatchers.IO) {
        // baseUrl is required, but apiKey is optional (the /health endpoint is unauthenticated).
        val s = settingsRepo.current()
        if (s.baseUrl.isBlank()) {
            Log.w(TAG, "checkHealth: baseUrl is blank")
            return@withContext HealthStatus.Unknown
        }
        val url = "${s.baseUrl}/health"
        val reqBuilder = Request.Builder().url(url).get()
        if (s.apiKey.isNotBlank()) reqBuilder.header("X-API-Key", s.apiKey)
        val req = reqBuilder.build()
        try {
            healthClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    Log.w(TAG, "checkHealth: HTTP ${resp.code} body=$raw")
                    return@use HealthStatus.Unreachable
                }
                val dto = try {
                    json.decodeFromString(HealthDto.serializer(), raw)
                } catch (e: Throwable) {
                    Log.w(TAG, "checkHealth: parse failed body=$raw", e)
                    null
                }
                when (dto?.status) {
                    "ok" -> HealthStatus.Ok
                    "degraded" -> HealthStatus.Degraded
                    else -> {
                        Log.w(TAG, "checkHealth: unexpected status='${dto?.status}' body=$raw")
                        HealthStatus.Unreachable
                    }
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "checkHealth: request failed url=$url", e)
            HealthStatus.Unreachable
        }
    }

    /** POST /chat — blocking call returning the full response. */
    suspend fun sendText(text: String, sessionId: String): String {
        val s = requireSettings()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("text", text)
            .addFormDataPart("session_id", sessionId)
            .build()
        val req = Request.Builder()
            .url("${s.baseUrl}/chat")
            .header("X-API-Key", s.apiKey)
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("HTTP ${resp.code}: $raw")
            return json.decodeFromString(ChatResponseDto.serializer(), raw).response
        }
    }

    /**
     * POST /chat/stream — emits typed SSE events as they arrive.
     * The cold flow stays open until the server sends `event: done` or closes the connection.
     */
    fun streamText(text: String, sessionId: String): Flow<StreamEvent> = flow {
        val s = requireSettings()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("text", text)
            .addFormDataPart("session_id", sessionId)
            .build()
        emitStream(s, body)
    }.flowOn(Dispatchers.IO)

    /** POST /chat/stream with an audio file; backend transcribes via Whisper. */
    fun streamAudio(file: File, sessionId: String): Flow<StreamEvent> = flow {
        val s = requireSettings()
        val mediaType = "audio/mp4".toMediaType()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("audio", file.name, file.asRequestBody(mediaType))
            .addFormDataPart("session_id", sessionId)
            .build()
        emitStream(s, body)
    }.flowOn(Dispatchers.IO)

    private suspend fun FlowCollector<StreamEvent>.emitStream(s: Settings, body: RequestBody) {
        val req = Request.Builder()
            .url("${s.baseUrl}/chat/stream")
            .header("X-API-Key", s.apiKey)
            .header("Accept", "text/event-stream")
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                error(errorMessage(resp.code, errBody))
            }
            val stream = resp.body?.byteStream() ?: error("Empty response body")
            val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))

            var eventType: String? = null
            val dataBuf = StringBuilder()

            while (true) {
                val line = reader.readLine() ?: break
                when {
                    line.isEmpty() -> {
                        // Dispatch the buffered event.
                        if (eventType != null) {
                            val ev = parseEvent(eventType!!, dataBuf.toString())
                            if (ev != null) emit(ev)
                            if (ev is StreamEvent.Done) return
                        }
                        eventType = null
                        dataBuf.setLength(0)
                    }
                    line.startsWith(":") -> Unit // SSE comment, ignore
                    line.startsWith("event:") -> {
                        eventType = line.substring(6).trim()
                    }
                    line.startsWith("data:") -> {
                        if (dataBuf.isNotEmpty()) dataBuf.append('\n')
                        dataBuf.append(line.substring(5).trimStart())
                    }
                }
            }
            // Flush any pending event without trailing blank line.
            if (eventType != null) {
                parseEvent(eventType!!, dataBuf.toString())?.let { emit(it) }
            }
        }
    }

    /** GET /chat/sessions — list every recorded session, newest first. */
    suspend fun listSessions(): List<SessionSummaryDto> = withContext(Dispatchers.IO) {
        val s = requireSettings()
        val req = Request.Builder()
            .url("${s.baseUrl}/chat/sessions")
            .header("X-API-Key", s.apiKey)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("HTTP ${resp.code}: $raw")
            json.decodeFromString(SessionListResponseDto.serializer(), raw).sessions
        }
    }

    /** GET /chat/sessions/{id} — full message log for a single session. */
    suspend fun getSession(sessionId: String): SessionDetailResponseDto = withContext(Dispatchers.IO) {
        val s = requireSettings()
        val req = Request.Builder()
            .url("${s.baseUrl}/chat/sessions/${encodePathSegment(sessionId)}")
            .header("X-API-Key", s.apiKey)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("HTTP ${resp.code}: $raw")
            json.decodeFromString(SessionDetailResponseDto.serializer(), raw)
        }
    }

    /** DELETE /chat/sessions/{id} — remove all messages and clear the LangGraph checkpoint. */
    suspend fun deleteSession(sessionId: String): SessionDeleteResponseDto = withContext(Dispatchers.IO) {
        val s = requireSettings()
        val req = Request.Builder()
            .url("${s.baseUrl}/chat/sessions/${encodePathSegment(sessionId)}")
            .header("X-API-Key", s.apiKey)
            .delete()
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("HTTP ${resp.code}: $raw")
            json.decodeFromString(SessionDeleteResponseDto.serializer(), raw)
        }
    }

    /**
     * FastAPI reports refusals as `{"detail": "..."}`. Surfacing that sentence instead of
     * the raw body is what lets the watch show "No se detectó voz en el audio" rather
     * than a wall of JSON.
     */
    private fun errorMessage(code: Int, body: String): String {
        val detail = runCatching {
            json.decodeFromString(ErrorDetailDto.serializer(), body).detail
        }.getOrDefault("")
        return if (detail.isNotBlank()) detail else "HTTP $code: $body"
    }

    private fun encodePathSegment(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun parseEvent(type: String, data: String): StreamEvent? = when (type) {
        "phase" -> StreamEvent.Phase(decodeText(data))
        "token" -> StreamEvent.Token(decodeText(data))
        "ui_blocks" -> decodeUiBlocks(data)?.let { StreamEvent.UiBlocks(it) }
        "error" -> StreamEvent.Error(decodeText(data).ifBlank { "Stream error" })
        "done" -> StreamEvent.Done
        else -> null
    }

    private fun decodeUiBlocks(data: String): List<UiBlockDto>? {
        if (data.isBlank()) return null
        return runCatching {
            json.decodeFromString(UiBlocksPayloadDto.serializer(), data).blocks
        }.onFailure { Log.w(TAG, "ui_blocks parse failed: $data", it) }.getOrNull()
    }

    private fun decodeText(data: String): String {
        if (data.isBlank()) return ""
        return runCatching {
            json.decodeFromString(SsePayload.serializer(), data).text
        }.getOrDefault("")
    }
}
