package com.consus.chat.data.api

import com.consus.chat.data.Settings
import com.consus.chat.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.util.concurrent.TimeUnit

@Serializable
data class ChatResponseDto(val response: String, val session_id: String)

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
     * POST /chat/stream — emits markdown chunks as they arrive.
     * The cold flow stays open until the server closes the connection.
     */
    fun streamText(text: String, sessionId: String): Flow<String> = flow {
        val s = requireSettings()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("text", text)
            .addFormDataPart("session_id", sessionId)
            .build()
        emitStream(s, body)
    }.flowOn(Dispatchers.IO)

    /** POST /chat/stream with an audio file; backend transcribes via Whisper. */
    fun streamAudio(file: File, sessionId: String): Flow<String> = flow {
        val s = requireSettings()
        val mediaType = "audio/mp4".toMediaType()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("audio", file.name, file.asRequestBody(mediaType))
            .addFormDataPart("session_id", sessionId)
            .build()
        emitStream(s, body)
    }.flowOn(Dispatchers.IO)

    private suspend fun FlowCollector<String>.emitStream(s: Settings, body: RequestBody) {
        val req = Request.Builder()
            .url("${s.baseUrl}/chat/stream")
            .header("X-API-Key", s.apiKey)
            .header("Accept", "text/markdown")
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                error("HTTP ${resp.code}: $errBody")
            }
            val stream = resp.body?.byteStream() ?: error("Empty response body")
            val decoder = Charsets.UTF_8.newDecoder()
            val raw = ByteArray(4096)
            val byteBuf = ByteBuffer.allocate(8192)
            val charBuf = CharBuffer.allocate(8192)
            while (true) {
                val n = stream.read(raw)
                if (n < 0) break
                byteBuf.put(raw, 0, n)
                byteBuf.flip()
                decoder.decode(byteBuf, charBuf, false)
                charBuf.flip()
                if (charBuf.hasRemaining()) emit(charBuf.toString())
                charBuf.clear()
                byteBuf.compact()
            }
            byteBuf.flip()
            decoder.decode(byteBuf, charBuf, true)
            decoder.flush(charBuf)
            charBuf.flip()
            if (charBuf.hasRemaining()) emit(charBuf.toString())
        }
    }
}
