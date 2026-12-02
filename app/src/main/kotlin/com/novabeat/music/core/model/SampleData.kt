package com.novabeat.music.core.model

import androidx.compose.ui.graphics.Color
import com.novabeat.music.ui.theme.AccentBlue
import com.novabeat.music.ui.theme.AccentLavender
import com.novabeat.music.ui.theme.AccentPink

/**
 * 本地示例数据。所有条目的 sample=true，界面统一显示「示例」标记。
 * 没有真实接口时不用虚构网络结果冒充在线内容。
 */
object SampleData {
    val categories = listOf(
        MusicCategory("华语流行", "华语流行", AccentLavender, Color(0xFF21005D)),
        MusicCategory("电子", "电子音乐", AccentPink, Color(0xFF31111D)),
        MusicCategory("轻音乐", "轻音乐", AccentBlue, Color(0xFF1B2A44)),
        MusicCategory("摇滚", "摇滚", Color(0xFFFFD8E4), Color(0xFF31111D)),
        MusicCategory("爵士", "爵士", Color(0xFFD3E4FD), Color(0xFF1B2A44)),
        MusicCategory("播客精选", "播客", AccentLavender, Color(0xFF21005D)),
    )

    val featuredTracks = listOf(
        Track("sample_t1", "夜航以西", "示例乐团", "示例专辑", sample = true),
        Track("sample_t2", "玻璃海", "示例乐团", "示例专辑", sample = true),
        Track("sample_t3", "午后慢行", "示例乐团", "示例专辑", sample = true),
        Track("sample_t4", "紫色回声", "示例乐团", "示例专辑", sample = true),
        Track("sample_t5", "城市漫游", "示例乐团", "示例专辑", sample = true),
        Track("sample_t6", "雨夜电台", "示例乐团", "示例专辑", sample = true),
    )

    val featuredPodcasts = listOf(
        Podcast("sample_p1", "深夜谈话", "示例主播", "关于城市、睡眠与一段路的自述。", category = "故事", updated = "每周三更新", sample = true),
        Podcast("sample_p2", "声音标本", "示例主播", "收集被忽略的环境声。", category = "文化", updated = "双周更新", sample = true),
        Podcast("sample_p3", "技术之外", "示例主播", "聊技术背后的人。", category = "科技", updated = "每周五更新", sample = true),
    )

    val sampleEpisodes = listOf(
        Episode("sample_e1", "sample_p1", "第 12 集 · 城市漫游", "深夜谈话", "示例主播", "示例单集简介：这一集沿着河岸走了一段路。", published = "示例日期", sample = true),
        Episode("sample_e2", "sample_p1", "第 11 集 · 雨夜", "深夜谈话", "示例主播", "示例单集简介。", published = "示例日期", sample = true),
        Episode("sample_e3", "sample_p2", "第 4 集 · 清晨的站台", "声音标本", "示例主播", "示例单集简介。", published = "示例日期", sample = true),
    )

    val hotSearches = listOf("示例热搜一", "示例热搜二", "示例热搜三", "示例热搜四")
}
