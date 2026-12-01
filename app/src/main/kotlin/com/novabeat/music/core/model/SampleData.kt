package com.novabeat.music.core.model

import androidx.compose.ui.graphics.Color

/**
 * 只提供界面骨架所需的常量，不伪造歌曲。
 * 歌曲全部来自真实来源：本地扫描、四个音源搜索结果、播放队列与下载记录。
 */
object SampleData {

    val categories: List<MusicCategory> = listOf(
        MusicCategory("华语流行", Color(0xFF1ED760), Color(0xFF121212), "华语流行"),
        MusicCategory("电子", Color(0xFF5B3FBF), Color(0xFFFFFFFF), "电子音乐"),
        MusicCategory("轻音乐", Color(0xFFE8863C), Color(0xFF121212), "轻音乐"),
        MusicCategory("摇滚", Color(0xFF2F6FD0), Color(0xFFFFFFFF), "摇滚"),
        MusicCategory("说唱", Color(0xFFC43D6F), Color(0xFFFFFFFF), "说唱"),
        MusicCategory("爵士", Color(0xFF8A5A3C), Color(0xFFFFFFFF), "爵士"),
    )

    /** 搜索历史初始为空；用户输入或点击分类后才产生记录。 */
    val emptyHistory: List<String> = emptyList()
}
