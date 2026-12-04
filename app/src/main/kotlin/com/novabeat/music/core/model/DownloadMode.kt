package com.novabeat.music.core.model

/** 下载内容形态。B站曲目支持选择只存声音，或连画面一起存。 */
enum class DownloadMode(val label: String) {
    AUDIO("音频"),
    VIDEO("视频（含画面）"),
}
