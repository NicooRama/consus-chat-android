package com.consus.chat.wear.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

/**
 * Speaks the assistant's answer through the watch speaker.
 *
 * Text is enqueued sentence by sentence as it streams in, so the watch starts talking
 * while the backend is still writing instead of waiting for the full response.
 */
class Speaker(context: Context) {

    var onIdle: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var tts: TextToSpeech? = null
    private var ready = false
    private var broken = false
    private val pending = ArrayDeque<String>()

    private var enqueued = 0
    private var completed = 0
    private var focusRequest: AudioFocusRequest? = null

    /** True while there is still queued or in-flight speech. */
    val isBusy: Boolean
        get() = !broken && completed < enqueued

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status != TextToSpeech.SUCCESS) {
                broken = true
                report("No hay motor de voz disponible")
                return@TextToSpeech
            }
            val engine = tts
            if (engine == null) {
                broken = true
                return@TextToSpeech
            }
            if (!applySpanishVoice(engine)) {
                // Not fatal: the engine still speaks, just with the default locale.
                report("Falta la voz en español; instalala desde Ajustes del reloj")
            }
            engine.setOnUtteranceProgressListener(progressListener)
            ready = true
            while (pending.isNotEmpty()) enqueue(pending.removeFirst())
        }
    }

    /** Queues [text] to be spoken after whatever is already queued. */
    fun speak(text: String) {
        val clean = forSpeech(text)
        if (clean.isBlank() || broken) return
        if (!ready) {
            pending.addLast(clean)
            return
        }
        enqueue(clean)
    }

    /** Cuts the current utterance and drops anything queued behind it. */
    fun stop() {
        pending.clear()
        completed = enqueued
        try {
            tts?.stop()
        } catch (t: Throwable) {
            Log.w(TAG, "stop failed", t)
        }
        abandonFocus()
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (t: Throwable) {
            Log.w(TAG, "shutdown failed", t)
        }
        tts = null
        ready = false
    }

    private fun enqueue(text: String) {
        val engine = tts ?: return
        val id = (++enqueued).toString()
        requestFocus()
        val result = engine.speak(text, TextToSpeech.QUEUE_ADD, null, id)
        if (result != TextToSpeech.SUCCESS) {
            completed++
            report("No se pudo reproducir la respuesta")
        }
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) = finish()

        @Deprecated("Kept for API levels that still call the untyped overload")
        override fun onError(utteranceId: String?) = finish()

        override fun onError(utteranceId: String?, errorCode: Int) {
            Log.w(TAG, "utterance error code=$errorCode")
            finish()
        }

        private fun finish() {
            completed++
            if (completed >= enqueued) {
                abandonFocus()
                main.post { onIdle?.invoke() }
            }
        }
    }

    private fun applySpanishVoice(engine: TextToSpeech): Boolean {
        val candidates = listOf(
            Locale.forLanguageTag("es-AR"),
            Locale.forLanguageTag("es-US"),
            Locale.forLanguageTag("es-ES"),
            Locale.forLanguageTag("es"),
        )
        for (locale in candidates) {
            val status = engine.setLanguage(locale)
            if (status == TextToSpeech.LANG_AVAILABLE ||
                status == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
                status == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
            ) {
                return true
            }
        }
        return false
    }

    private fun requestFocus() {
        if (focusRequest != null) return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .build()
        focusRequest = request
        audioManager.requestAudioFocus(request)
    }

    private fun abandonFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    private fun report(message: String) {
        main.post { onError?.invoke(message) }
    }

    private companion object {
        const val TAG = "Speaker"

        private val LINK = Regex("""\[([^]]+)]\([^)]*\)""")
        private val EMPHASIS = Regex("""[*_`#>]+""")
        private val BULLET = Regex("""(?m)^\s*[-•]\s+""")
        private val SPACES = Regex("""\s+""")

        /** Strips the markdown the backend writes so the watch doesn't read out asterisks. */
        fun forSpeech(raw: String): String = raw
            .replace(LINK, "$1")
            .replace(BULLET, "")
            .replace(EMPHASIS, "")
            .replace(SPACES, " ")
            .trim()
    }
}
