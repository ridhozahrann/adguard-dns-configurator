package dev.ridho.agdnsc

import android.app.Application
import dev.ridho.agdnsc.core.notify.QuotaAlerts
import dev.ridho.agdnsc.di.AppContainer

class App : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        if (container.prefs.quotaAlertsEnabled) {
            QuotaAlerts.schedule(this)
        }
    }
}
