package com.omnassist.app

import android.app.Application
import com.omnassist.app.data.SettingsStore

class OmniAssistApp : Application() {
    lateinit var settings: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
    }
}
