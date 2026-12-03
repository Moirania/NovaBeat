package com.novabeat.music

import android.app.Application
import com.novabeat.music.core.log.AppLog
import com.novabeat.music.di.AppGraph

class NovaBeatApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        AppLog.i("App", "NovaBeat Fix-26.5.20-Alpha.20261203.0 启动")
        AppGraph.get(this)
    }
}
