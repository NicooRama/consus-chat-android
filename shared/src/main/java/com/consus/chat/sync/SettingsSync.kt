package com.consus.chat.sync

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Carries the backend credentials from the phone app to the watch app over the
 * Wearable Data Layer, so nobody has to type an API key on a 1.4" screen.
 *
 * Both apps ship the same `applicationId` and are signed with the same key, which
 * is what makes the Data Layer route items between them.
 */
object SettingsSync {

    const val PATH = "/consus/settings"

    private const val KEY_BASE_URL = "base_url"
    private const val KEY_API_KEY = "api_key"
    private const val KEY_UPDATED_AT = "updated_at"

    private const val TAG = "SettingsSync"

    data class Payload(val baseUrl: String, val apiKey: String)

    /** Result of a push, so the phone UI can say something better than "done". */
    sealed class PushResult {
        data class Sent(val nodes: List<String>) : PushResult()
        data object NoWatch : PushResult()
        data class Failed(val message: String) : PushResult()
    }

    /** Phone side: publish the current credentials for the watch to pick up. */
    suspend fun push(context: Context, baseUrl: String, apiKey: String): PushResult =
        withContext(Dispatchers.IO) {
            try {
                val nodes = Tasks.await(Wearable.getNodeClient(context).connectedNodes)
                    .map { it.displayName }
                val request = PutDataMapRequest.create(PATH).apply {
                    dataMap.putString(KEY_BASE_URL, baseUrl.trim().trimEnd('/'))
                    dataMap.putString(KEY_API_KEY, apiKey.trim())
                    // Forces a data change event even when the values are unchanged.
                    dataMap.putLong(KEY_UPDATED_AT, System.currentTimeMillis())
                }.asPutDataRequest().setUrgent()

                Tasks.await(Wearable.getDataClient(context).putDataItem(request))
                if (nodes.isEmpty()) PushResult.NoWatch else PushResult.Sent(nodes)
            } catch (t: Throwable) {
                Log.w(TAG, "push failed", t)
                PushResult.Failed(t.message ?: t.javaClass.simpleName)
            }
        }

    /**
     * Watch side: read whatever the phone published last. Data items persist on the
     * node, so this also covers the case where the listener service missed the event
     * (app not installed yet, watch rebooting, …).
     */
    suspend fun pull(context: Context): Payload? = withContext(Dispatchers.IO) {
        try {
            // Asking for every item and filtering by path is more reliable than building
            // a wear:// URI by hand, which needs the publishing node's id to match.
            val buffer = Tasks.await(Wearable.getDataClient(context).dataItems)
            try {
                buffer.asSequence()
                    .filter { it.uri.path == PATH }
                    .map { DataMapItem.fromDataItem(it).dataMap }
                    .mapNotNull(::payloadOf)
                    .lastOrNull()
            } finally {
                buffer.release()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "pull failed", t)
            null
        }
    }

    /** Reads a payload out of a received [DataMap]; null when it carries no usable URL. */
    fun payloadOf(map: DataMap): Payload? {
        val baseUrl = map.getString(KEY_BASE_URL).orEmpty().trim().trimEnd('/')
        val apiKey = map.getString(KEY_API_KEY).orEmpty().trim()
        if (baseUrl.isBlank()) return null
        return Payload(baseUrl, apiKey)
    }
}
