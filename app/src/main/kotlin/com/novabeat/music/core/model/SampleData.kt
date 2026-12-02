package com.novabeat.music.core.model

import androidx.compose.ui.graphics.Color
import com.novabeat.music.ui.theme.AccentBlue
import com.novabeat.music.ui.theme.AccentLavender
import com.novabeat.music.ui.theme.AccentPink

/**
 * 27.1.0 起不再内置任何示例曲目、示例节目或示例单集。
 * 分类是导航入口，点击直接发起真实检索；hotSearches 是真实可用的搜索建议词，
 * 不是伪造的在线内容。空列表界面统一给空状态与引导动作。
 */
object SampleData {
    val categories = listOf(
        MusicCategory("华语流行", "华语流行", AccentLavender, Color(0xFF21005D)),
        MusicCategory("电子", "电子音乐", AccentPink, Color(0xFF31111D)),
        MusicCategory("轻音乐", "轻音乐", AccentBlue, Color(0xFF1B2A44)),
        MusicCategory("摇滚", "摇滚", Color(0xFFFFD8E4), Color(0xFF31111D)),
        MusicCategory("爵士", "爵士", Color(0xFFD3E4FD), Color(0xFF1B2A44)),
        MusicCategory("播客", "播客", AccentLavender, Color(0xFF21005D)),
    )

    val featuredTracks: List<Track> = emptyList()
    val featuredPodcasts: List<Podcast> = emptyList()
    val sampleEpisodes: List<Episode> = emptyList()

    /** 真实可搜的关键词，点击即发起检索，不带任何「示例」标记。 */
    val hotSearches = listOf("华语流行", "轻音乐", "电子音乐", "周杰伦", "播客")
}
