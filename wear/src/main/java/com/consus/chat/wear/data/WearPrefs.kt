package com.consus.chat.wear.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Where the speech-to-text happens.
 *
 * - [OnDevice]: Android's [android.speech.SpeechRecognizer] turns speech into text on
 *   the watch and only the text is uploaded. Fast, cheap, works with a flaky link.
 * - [Backend]: the watch records audio and uploads it; the backend transcribes it with
 *   Whisper. Slower and heavier, but usually better with names and Spanish accents.
 */
enum class SttMode {
    OnDevice,
    Backend;

    companion object {
        fun parse(raw: String?): SttMode =
            entries.firstOrNull { it.name == raw } ?: OnDevice
    }
}

data class WearPrefsState(
    val sttMode: SttMode = SttMode.OnDevice,
    val sessionId: String = "",
    val autoStopOnSilence: Boolean = true,
)

private val Context.wearDataStore by preferencesDataStore(name = "consus_wear")

/**
 * Watch-local preferences. The backend URL and API key do NOT live here — those arrive
 * from the phone over the Data Layer and land in the shared `SettingsRepository`.
 */
class WearPrefs(private val context: Context) {

    private val sttModeKey = stringPreferencesKey("stt_mode")
    private val sessionIdKey = stringPreferencesKey("session_id")
    private val autoStopKey = booleanPreferencesKey("auto_stop_on_silence")

    val flow: Flow<WearPrefsState> = context.wearDataStore.data.map { prefs ->
        WearPrefsState(
            sttMode = SttMode.parse(prefs[sttModeKey]),
            sessionId = prefs[sessionIdKey].orEmpty(),
            autoStopOnSilence = prefs[autoStopKey] ?: true,
        )
    }

    suspend fun current(): WearPrefsState = flow.first()

    suspend fun setSttMode(mode: SttMode) {
        context.wearDataStore.edit { it[sttModeKey] = mode.name }
    }

    suspend fun setAutoStopOnSilence(enabled: Boolean) {
        context.wearDataStore.edit { it[autoStopKey] = enabled }
    }

    /** Returns the persisted session id, creating one on first use. */
    suspend fun ensureSessionId(): String {
        val existing = current().sessionId
        if (existing.isNotBlank()) return existing
        return newSession()
    }

    /** Rotates the session id, which drops the agent's memory for this thread. */
    suspend fun newSession(): String {
        val id = "watch-${UUID.randomUUID()}"
        context.wearDataStore.edit { it[sessionIdKey] = id }
        return id
    }
}
