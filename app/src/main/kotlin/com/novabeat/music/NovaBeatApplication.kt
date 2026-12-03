package com.novabeat.music

import android.app.Application
import com.novabeat.music.core.log.AppLog
import com.novabeat.music.di.AppGraph

class NovaBeatApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        AppLog.i("App", "NovaBeat ${runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrDefault("未知版本")} 启动")
        AppGraph.get(this)
    }
}
