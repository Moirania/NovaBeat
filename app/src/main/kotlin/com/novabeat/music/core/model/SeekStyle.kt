package com.novabeat.music.core.model

/**
 * 播放进度条外观预设。CAPSULE 是 Material 3 默认 Slider，其余三种为自绘形状，
 * 属于产品自定义表达（非 M3 规范数值），因此明确标注为设计决策。
 */
enum class SeekStyle(val label: String) {
    CAPSULE("胶囊"), WAVE("波浪"), THIN("细线"), BARS("波形柱"),
}
