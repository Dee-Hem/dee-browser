package com.deehem.browser

import android.app.Application
import com.deehem.browser.core.SettingsStore
import com.deehem.browser.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class DeeApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var settings: SettingsStore
        private set

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = SettingsStore(this)
        database = AppDatabase.get(this)
    }

    companion object {
        lateinit var instance: DeeApp
            private set
    }
}
