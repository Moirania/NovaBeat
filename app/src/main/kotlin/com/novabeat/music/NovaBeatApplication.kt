package com.novabeat.music

import android.app.Application
import com.novabeat.music.di.AppGraph

class NovaBeatApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.get(this)
    }
}
