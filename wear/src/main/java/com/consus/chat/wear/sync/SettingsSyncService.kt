package com.consus.chat.wear.sync

import android.util.Log
import com.consus.chat.data.SettingsRepository
import com.consus.chat.sync.SettingsSync
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking

/**
 * Receives the backend URL + API key pushed by the phone app and persists them into the
 * shared settings store, so the watch never has to prompt for them.
 */
class SettingsSyncService : WearableListenerService() {

    override fun onDataChanged(events: DataEventBuffer) {
        val repo = SettingsRepository(applicationContext)
        events.forEach { event ->
            if (event.type != DataEvent.TYPE_CHANGED) return@forEach
            if (event.dataItem.uri.path != SettingsSync.PATH) return@forEach
            val map = DataMapItem.fromDataItem(event.dataItem).dataMap
            val payload = SettingsSync.payloadOf(map) ?: return@forEach
            // WearableListenerService callbacks already run off the main thread.
            runBlocking { repo.save(payload.baseUrl, payload.apiKey) }
            Log.i(TAG, "settings synced from phone: baseUrl=${payload.baseUrl}")
        }
    }

    private companion object {
        const val TAG = "SettingsSyncService"
    }
}
