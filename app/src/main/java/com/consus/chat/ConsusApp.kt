package com.consus.chat

import android.app.Application
import com.consus.chat.data.SettingsRepository
import com.consus.chat.data.api.ConsusApi

class ConsusApp : Application() {
    lateinit var settings: SettingsRepository
        private set
    lateinit var api: ConsusApi
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(applicationContext)
        api = ConsusApi(settings)
    }
}
