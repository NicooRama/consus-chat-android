package com.consus.chat

import android.app.Application
import com.consus.chat.data.PromptHistoryRepository
import com.consus.chat.data.SettingsRepository
import com.consus.chat.data.api.ConsusApi

class ConsusApp : Application() {
    lateinit var settings: SettingsRepository
        private set
    lateinit var api: ConsusApi
        private set
    lateinit var promptHistory: PromptHistoryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(applicationContext)
        api = ConsusApi(settings)
        promptHistory = PromptHistoryRepository(applicationContext)
        // Audio recordings live only for the lifetime of an app process. Wipe leftovers
        // from previous launches so the chat never replays audio the user can't see.
        cacheDir.listFiles { f ->
            f.isFile && f.name.startsWith("consus_") && f.name.endsWith(".m4a")
        }?.forEach { it.delete() }
    }
}
