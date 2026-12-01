package com.novabeat.music.ui.compose

/** 进度条外观预设 */
enum class ProgressStyle(val label: String, val desc: String) {
    LINEAR("经典细线", "M3 原生细线 + 圆点滑块"),
    GRADIENT("流光渐变", "渐变轨道 + 流动高光"),
    WAVE("声波", "正弦波形随进度起伏"),
    BARS("频谱柱", "柱状跳动，播放时律动"),
    RING("圆环", "环形进度，居中显示时间"),
    NEON("霓虹光晕", "发光轨道 + 呼吸光斑")
}

/** 进度条动画预设（可与任意外观组合） */
enum class ProgressAnimation(val label: String) {
    NONE("静态"),
    FLOW("流动"),
    PULSE("呼吸"),
    BOUNCE("跳动"),
    SPARKLE("闪烁")
}

/** 歌词动画预设 */
enum class LyricAnimation(val label: String) {
    FADE("淡入淡出"),
    SLIDE("滑动"),
    SCALE("弹性缩放"),
    KARAOKE("逐字高亮"),
    TYPEWRITER("打字机"),
    BLUR("模糊聚焦")
}

val progressStyles = ProgressStyle.entries.toList()
val progressAnimations = ProgressAnimation.entries.toList()
val lyricAnimations = LyricAnimation.entries.toList()
