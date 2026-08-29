package com.consus.chat.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Thin wrapper around [SpeechRecognizer] that exposes a coroutine-friendly start/stop API
 * with partial-result streaming. Lives on the main thread (SpeechRecognizer requirement).
 */
class SpeechTranscriber(private val context: Context) {

    fun interface OnText {
        fun onText(text: String)
    }

    fun interface OnError {
        fun onError(message: String)
    }

    private var recognizer: SpeechRecognizer? = null
    private var listening = false

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(
        language: String = Locale.getDefault().toLanguageTag(),
        onPartial: OnText,
        onFinal: OnText,
        onError: OnError,
        onEnd: () -> Unit,
    ) {
        if (!isAvailable) {
            onError.onError("Speech recognition is not available on this device")
            return
        }
        if (listening) return
        listening = true

        // SpeechRecognizer must be created on the main thread; the caller is expected to be there.
        val rec = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = rec

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }

        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle) {
                partialResults
                    .getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let(onPartial::onText)
            }

            override fun onResults(results: Bundle) {
                val text = results
                    .getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isNotEmpty()) onFinal.onText(text)
                cleanup()
                onEnd()
            }

            override fun onError(error: Int) {
                onError.onError(errorMessage(error))
                cleanup()
                onEnd()
            }
        })

        try {
            rec.startListening(intent)
        } catch (t: Throwable) {
            onError.onError(t.message ?: "Failed to start speech recognizer")
            cleanup()
            onEnd()
        }
    }

    fun stop() {
        // Asks the recognizer to finalize — final result will arrive via onResults().
        recognizer?.stopListening()
    }

    fun destroy() {
        cleanup()
    }

    private fun cleanup() {
        listening = false
        try { recognizer?.destroy() } catch (_: Throwable) {}
        recognizer = null
    }

    private fun errorMessage(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
        SpeechRecognizer.ERROR_CLIENT -> "Client error"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission denied"
        SpeechRecognizer.ERROR_NETWORK -> "Network error during transcription"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Transcription network timeout"
        SpeechRecognizer.ERROR_NO_MATCH -> "Could not understand audio"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer is busy, try again"
        SpeechRecognizer.ERROR_SERVER -> "Server error during transcription"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
        else -> "Transcription error ($code)"
    }
}
