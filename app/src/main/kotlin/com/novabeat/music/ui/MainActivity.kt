package com.novabeat.music.ui

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.novabeat.music.ui.compose.NovaBeatApp

/**
 * 主界面完全由 Jetpack Compose + Material 3 接管。
 * 主题（明暗 / 配色 / 纯黑 / 动态取色）在 NovaBeatApp 内按用户偏好应用。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 系统栏透明，彻底去掉旧 XML 主题的紫色状态栏；图标颜色由主题按明暗反转
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        setContent {
            NovaBeatApp()
        }
    }
}
