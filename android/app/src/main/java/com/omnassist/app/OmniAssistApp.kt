package com.omnassist.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.omnassist.app.data.SettingsStore

class OmniAssistApp : Application() {
    lateinit var settings: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        val locale = settings.read().uiLocale
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(locale.tag))
    }
}
