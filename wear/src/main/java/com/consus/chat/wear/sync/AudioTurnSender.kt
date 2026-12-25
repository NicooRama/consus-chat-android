package com.consus.chat.wear.sync

import android.content.Context
import android.util.Log
import com.consus.chat.data.api.ConsusApi
import com.consus.chat.data.api.StreamEvent
import com.consus.chat.sync.AudioRelay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.File

/** How a recorded turn reached the backend. Shown on the watch, mostly to make the
 *  Bluetooth path visible when something feels slow. */
enum class TurnRoute { Phone, Direct }

/**
 * Sends one recorded turn, preferring the phone over the watch's own connection.
 *
 * Only ever used for backend transcription. On-device transcription sends plain text,
 * which is small enough that the Bluetooth internet proxy handles it fine.
 */
class AudioTurnSender(
    private val appContext: Context,
    private val api: ConsusApi,
) {

    /**
     * Streams the answer for [file], relaying through the phone when one is in reach and
     * uploading from the watch otherwise. [onRoute] fires as soon as the route is known,
     * before any event, and again if a broken relay forces a retry from the watch.
     */
    fun stream(
        file: File,
        sessionId: String,
        onRoute: (TurnRoute) -> Unit,
    ): Flow<StreamEvent> = flow {
        if (AudioRelay.hasRelay(appContext)) {
            onRoute(TurnRoute.Phone)
            var started = false
            try {
                AudioRelay.stream(appContext, file, sessionId).collect { event ->
                    started = true
                    emit(event)
                }
                return@flow
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                // Once the phone has answered even once, the turn is its turn: retrying
                // from the watch would duplicate the question and the session history.
                if (started) throw t
                Log.w(TAG, "relay failed before answering, uploading from the watch", t)
            }
        }
        onRoute(TurnRoute.Direct)
        api.streamAudio(file, sessionId).collect { emit(it) }
    }

    private companion object {
        const val TAG = "AudioTurnSender"
    }
}
