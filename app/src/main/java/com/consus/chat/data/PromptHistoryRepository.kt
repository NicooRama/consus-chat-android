package com.consus.chat.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.promptHistoryDataStore by preferencesDataStore(name = "consus_prompt_history")

private const val MAX_HISTORY = 10

class PromptHistoryRepository(private val context: Context) {

    private val key = stringPreferencesKey("recent_prompts")
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(String.serializer())

    val flow: Flow<List<String>> = context.promptHistoryDataStore.data.map { prefs ->
        prefs[key]?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }
            ?: emptyList()
    }

    /** Push [prompt] to the top of the list; drop duplicates; cap at [MAX_HISTORY]. */
    suspend fun add(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return
        context.promptHistoryDataStore.edit { prefs ->
            val current = prefs[key]
                ?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }
                ?: emptyList()
            val updated = (listOf(trimmed) + current.filter { it != trimmed }).take(MAX_HISTORY)
            prefs[key] = json.encodeToString(serializer, updated)
        }
    }
}
