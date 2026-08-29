package com.consus.chat.wear

import android.app.Application
import com.consus.chat.data.SettingsRepository
import com.consus.chat.data.api.ConsusApi
import com.consus.chat.wear.data.WearPrefs

class WearApp : Application() {
    lateinit var settings: SettingsRepository
        private set
    lateinit var api: ConsusApi
        private set
    lateinit var prefs: WearPrefs
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(applicationContext)
        api = ConsusApi(settings)
        prefs = WearPrefs(applicationContext)
        // Recordings only matter for the request they were made for. Drop anything a
        // previous process left behind so they never pile up on a 4 GB watch.
        cacheDir.listFiles { f ->
            f.isFile && f.name.startsWith("consus_") && f.name.endsWith(".m4a")
        }?.forEach { it.delete() }
    }
}
