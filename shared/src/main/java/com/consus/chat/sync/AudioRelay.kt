package com.consus.chat.sync

import android.content.Context
import android.util.Log
import com.consus.chat.data.api.ConsusApi
import com.consus.chat.data.api.StreamEvent
import com.consus.chat.data.api.UiBlockDto
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit

/**
 * Runs a backend-transcription turn through the phone instead of the watch's own
 * connection.
 *
 * The watch reaches the internet over the Bluetooth proxy whenever the phone is nearby,
 * which is fine for text but slow for a multipart audio upload. This hands the recording
 * to the phone over a Wearable channel -- a direct Bluetooth link, no proxy -- and the
 * phone makes the HTTP call and pipes the SSE events straight back.
 *
 * On-device transcription never comes through here: that path only ever sends text.
 *
 * ## Wire protocol
 *
 * One channel per turn, at [PATH]. Watch to phone, once:
 *
 *     UTF   session id
 *     long  audio length in bytes
 *     ...   the audio itself
 *
 * Phone to watch, streaming: one JSON [RelayEvent] per line, terminated by a `done`
 * event, after which the phone closes the channel.
 *
 * Lengths are framed explicitly rather than relying on end-of-stream, because closing
 * one direction of a Wearable channel is not reliably a half-close.
 */
object AudioRelay {

    const val PATH = "/consus/audio-turn"

    /** Declared by the phone app in `res/values/wear.xml`. */
    const val CAPABILITY = "consus_audio_relay"

    private const val TAG = "AudioRelay"

    /** Generous for AAC at the recorder's 30 s cap; only here to bound a bad frame. */
    private const val MAX_AUDIO_BYTES = 8L * 1024 * 1024

    private const val HANDSHAKE_TIMEOUT_MS = 15_000L
    private const val CAPABILITY_TIMEOUT_MS = 5_000L

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class RelayEvent(
        val type: String,
        val text: String = "",
        val blocks: List<UiBlockDto> = emptyList(),
    )

    // ---- watch side ------------------------------------------------------

    /**
     * Whether a phone that can run [serve] is currently within direct reach.
     *
     * Deliberately limited to nearby nodes: a phone reachable only through the cloud is
     * no faster than the watch's own connection, and a channel needs the direct link
     * anyway. When this is false the watch is on Wi-Fi or LTE, where uploading itself is
     * the better option regardless.
     */
    suspend fun hasRelay(context: Context): Boolean = withContext(Dispatchers.IO) {
        relayNodeId(context) != null
    }

    private fun relayNodeId(context: Context): String? = runCatching {
        val info = await(
            Wearable.getCapabilityClient(context)
                .getCapability(CAPABILITY, CapabilityClient.FILTER_REACHABLE),
            CAPABILITY_TIMEOUT_MS,
        )
        info.nodes.firstOrNull { it.isNearby }?.id
    }.onFailure { Log.w(TAG, "capability lookup failed", it) }.getOrNull()

    /**
     * Sends [file] to the phone and re-emits the events it streams back.
     *
     * Fails before emitting anything when no phone is reachable, so the caller can fall
     * back to uploading from the watch. Once the first event is through, a failure is a
     * real turn failure and must not be retried elsewhere.
     */
    fun stream(context: Context, file: File, sessionId: String): Flow<StreamEvent> = flow {
        val nodeId = relayNodeId(context) ?: error("No hay telefono al alcance")
        val client = Wearable.getChannelClient(context)
        val channel = await(client.openChannel(nodeId, PATH), HANDSHAKE_TIMEOUT_MS)
        try {
            sendAudio(client, channel, file, sessionId)
            readEvents(client, channel)
        } finally {
            runCatching { Tasks.await(client.close(channel)) }
        }
    }.flowOn(Dispatchers.IO)

    private fun sendAudio(
        client: ChannelClient,
        channel: ChannelClient.Channel,
        file: File,
        sessionId: String,
    ) {
        val out = await(client.getOutputStream(channel), HANDSHAKE_TIMEOUT_MS)
        // Never closed: the same channel carries the reply, and closing this half tears
        // the whole channel down rather than signalling end-of-input.
        val sink = DataOutputStream(BufferedOutputStream(out))
        sink.writeUTF(sessionId)
        sink.writeLong(file.length())
        file.inputStream().use { it.copyTo(sink) }
        sink.flush()
    }

    private suspend fun FlowCollector<StreamEvent>.readEvents(
        client: ChannelClient,
        channel: ChannelClient.Channel,
    ) {
        val input = await(client.getInputStream(channel), HANDSHAKE_TIMEOUT_MS)
        val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))
        while (true) {
            val line = reader.readLine() ?: break
            if (line.isBlank()) continue
            val event = decode(line) ?: continue
            emit(event)
            if (event is StreamEvent.Done) break
        }
    }

    // ---- phone side ------------------------------------------------------

    /**
     * Serves one turn opened by the watch: read the recording, run it through [api], and
     * write every event back as it arrives.
     *
     * Meant to be called from a `WearableListenerService.onChannelOpened` callback and
     * awaited there -- the service stays bound for as long as that callback runs, which
     * is what keeps the process alive for the length of the turn.
     */
    suspend fun serve(
        context: Context,
        channel: ChannelClient.Channel,
        api: ConsusApi,
    ) = withContext(Dispatchers.IO) {
        val client = Wearable.getChannelClient(context)
        var audio: File? = null
        try {
            val input = await(client.getInputStream(channel), HANDSHAKE_TIMEOUT_MS)
            val source = DataInputStream(BufferedInputStream(input))
            val sessionId = source.readUTF()
            val size = source.readLong()
            require(size in 1..MAX_AUDIO_BYTES) { "audio length out of range: $size" }

            // Named like the recorder's own takes so the cache sweep both apps run at
            // startup also clears whatever a killed turn left behind.
            val file = File.createTempFile("consus_relay_", ".m4a", context.cacheDir)
            audio = file
            file.outputStream().use { copyExactly(source, it, size) }
            Log.i(TAG, "relaying $size bytes for session=$sessionId")

            val out = await(client.getOutputStream(channel), HANDSHAKE_TIMEOUT_MS)
            val writer = BufferedWriter(OutputStreamWriter(out, Charsets.UTF_8))
            var done = false
            try {
                api.streamAudio(file, sessionId).collect { event ->
                    writer.writeEvent(event)
                    if (event is StreamEvent.Done) done = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "backend call failed", t)
                // The watch is blocked on this channel and has no other way to learn the
                // turn died, so the failure travels back as an ordinary error event.
                writer.writeEvent(StreamEvent.Error(t.message ?: "Error en el telefono"))
            }
            if (!done) writer.writeEvent(StreamEvent.Done)
            writer.flush()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "relay failed", t)
        } finally {
            audio?.delete()
            runCatching { Tasks.await(client.close(channel)) }
        }
    }

    // ---- framing ---------------------------------------------------------

    private fun BufferedWriter.writeEvent(event: StreamEvent) {
        // Line-delimited: the encoder never emits a raw newline, and a newline inside a
        // token comes out escaped, so one line always holds exactly one event.
        write(json.encodeToString(RelayEvent.serializer(), encode(event)))
        newLine()
        // Tokens are only worth relaying while the answer is still being read out loud,
        // so each one goes over the wire immediately instead of filling a buffer.
        flush()
    }

    private fun encode(event: StreamEvent): RelayEvent = when (event) {
        is StreamEvent.Phase -> RelayEvent("phase", text = event.text)
        is StreamEvent.Token -> RelayEvent("token", text = event.text)
        is StreamEvent.UiBlocks -> RelayEvent("ui_blocks", blocks = event.blocks)
        is StreamEvent.Error -> RelayEvent("error", text = event.text)
        StreamEvent.Done -> RelayEvent("done")
    }

    private fun decode(line: String): StreamEvent? {
        val event = runCatching {
            json.decodeFromString(RelayEvent.serializer(), line)
        }.onFailure { Log.w(TAG, "undecodable event: $line", it) }.getOrNull() ?: return null
        return when (event.type) {
            "phase" -> StreamEvent.Phase(event.text)
            "token" -> StreamEvent.Token(event.text)
            "ui_blocks" -> StreamEvent.UiBlocks(event.blocks)
            "error" -> StreamEvent.Error(event.text.ifBlank { "Error en el telefono" })
            "done" -> StreamEvent.Done
            else -> null
        }
    }

    private fun copyExactly(source: InputStream, sink: OutputStream, size: Long) {
        val buffer = ByteArray(16 * 1024)
        var remaining = size
        while (remaining > 0) {
            val read = source.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read < 0) error("channel closed with $remaining bytes still expected")
            sink.write(buffer, 0, read)
            remaining -= read
        }
    }

    /** [Tasks.await] with a bound, so a stalled Bluetooth link fails instead of hanging. */
    private fun <T> await(task: Task<T>, timeoutMs: Long): T =
        Tasks.await(task, timeoutMs, TimeUnit.MILLISECONDS)
}
