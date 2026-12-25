package com.consus.chat.sync

import android.util.Log
import com.consus.chat.ConsusApp
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking

/**
 * Answers the watch when it hands over a recording instead of uploading it itself.
 *
 * The work is done inline rather than handed to a coroutine scope on purpose: Play
 * services keeps this service bound for exactly as long as the callback runs, so
 * blocking here is what keeps the process alive for the whole turn.
 */
class AudioRelayService : WearableListenerService() {

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (channel.path != AudioRelay.PATH) return
        val api = (application as ConsusApp).api
        Log.i(TAG, "watch opened an audio relay channel")
        // WearableListenerService callbacks already run off the main thread.
        runBlocking { AudioRelay.serve(applicationContext, channel, api) }
    }

    private companion object {
        const val TAG = "AudioRelayService"
    }
}
