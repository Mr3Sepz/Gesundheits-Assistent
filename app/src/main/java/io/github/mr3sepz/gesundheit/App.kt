package io.github.mr3sepz.gesundheit

import android.app.Application
import io.github.mr3sepz.gesundheit.data.*
import kotlinx.coroutines.launch

class App : Application() {
    override fun onCreate() { super.onCreate(); Reminders.channels(this); Store.init(this); Store.scope.launch { Store.ready(); Reminders.schedule(this@App); Backup.auto(this@App) } }
}
