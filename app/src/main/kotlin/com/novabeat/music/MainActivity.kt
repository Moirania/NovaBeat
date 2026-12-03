package com.novabeat.music

import android.os.Bundle
import com.novabeat.music.core.log.AppLog
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.novabeat.music.ui.NovaBeatApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AppLog.i(AppLog.Tag.LIFE, "MainActivity.onCreate")
        setContent { NovaBeatApp() }
    }
    override fun onResume() { super.onResume(); AppLog.i(AppLog.Tag.LIFE, "MainActivity.onResume") }
    override fun onPause() { super.onPause(); AppLog.i(AppLog.Tag.LIFE, "MainActivity.onPause") }
    override fun onStop() { super.onStop(); AppLog.i(AppLog.Tag.LIFE, "MainActivity.onStop") }
    override fun onDestroy() { super.onDestroy(); AppLog.i(AppLog.Tag.LIFE, "MainActivity.onDestroy") }
}
