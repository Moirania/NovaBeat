package com.novabeat.podcast.core.model

/** 第一阶段原型数据：全部为抽象示意，不来自任何真实节目。 */
object SampleData {

    val podcasts: List<Podcast> = listOf(
        Podcast("p1", "夜航电台", "林澈", "每周三更新", "在城市入睡之前，留一段安静的谈话。", 0xFF2F5D50L, "故事", 12840, 86, 2, true),
        Podcast("p2", "慢速科技", "周序", "每周一更新", "把技术新闻拆开，慢慢讲清楚。", 0xFF3A4E86L, "科技", 41320, 142, 1, true),
        Podcast("p3", "街角商业", "许惟", "双周更新", "小店、供应链与一门生意的日常。", 0xFF8B5A32L, "商业", 9610, 58, 0, true),
        Podcast("p4", "笑话备用箱", "阿更", "不定期", "一些不保证好笑的现场段子。", 0xFF7A3F6BL, "喜剧", 22300, 210, 3, false),
        Podcast("p5", "晨间简报", "编辑部", "每日更新", "十分钟，把昨夜发生的事讲完。", 0xFF2F6F8FL, "新闻", 58700, 420, 0, true),
        Podcast("p6", "旧书新读", "沈砚", "每月更新", "重读一本被时间盖住的书。", 0xFF6B4A2FL, "文化", 7300, 34, 1, false),
    )

    val episodes: List<Episode> = listOf(
        Episode("e1", "p1", "第 12 集 · 城市漫游", "12 月 1 日", 42 * 60_000L,
            "从末班公交到凌晨的便利店，聊聊一个人走路的时刻。", 16 * 60_000L,
            chapters = listOf(Chapter(0, "开场"), Chapter(6 * 60_000L, "末班公交"), Chapter(22 * 60_000L, "便利店的灯")),
            transcript = listOf(
                TranscriptLine(0, 4000, "晚上好，这里是夜航电台。"),
                TranscriptLine(4000, 9000, "今天我们从一条夜班线路说起。"),
                TranscriptLine(9000, 14000, "城市在十一点之后会换一种呼吸。"),
                TranscriptLine(14000, 19000, "路灯把影子拉得很长，也很轻。"),
            )),
        Episode("e2", "p2", "第 88 集 · 端侧模型的一年", "11 月 30 日", 56 * 60_000L,
            "一年里设备上的小模型究竟改变了什么。", 0L, downloaded = true),
        Episode("e3", "p5", "12 月 2 日 · 晨间简报", "12 月 2 日", 11 * 60_000L,
            "昨夜三条值得知道的消息。", 0L),
        Episode("e4", "p4", "第 203 集 · 关于等待", "11 月 28 日", 37 * 60_000L,
            "在排队时想到的十件小事。", 0L),
        Episode("e5", "p1", "第 11 集 · 雨声与旧磁带", "11 月 24 日", 45 * 60_000L,
            "一盘没有标签的磁带，和一场下了整夜的雨。", 45 * 60_000L, played = true, downloaded = true),
        Episode("e6", "p3", "第 24 集 · 一家开了十年的店", "11 月 20 日", 51 * 60_000L,
            "账本、熟客与一台总在响的收银机。", 12 * 60_000L),
        Episode("e7", "p6", "第 9 集 · 重读《夜航西飞》", "11 月 12 日", 63 * 60_000L,
            "关于飞行、非洲与一个人的自由。", 0L),
        Episode("e8", "p2", "第 87 集 · 电池的边界", "11 月 23 日", 48 * 60_000L,
            "为什么续航总比参数表短一点。", 0L, downloaded = true),
    )

    val history: List<String> = listOf("城市民谣", "慢速科技", "助眠")

    fun podcastOf(id: String): Podcast = podcasts.first { it.id == id }

    fun episodesOf(podcastId: String): List<Episode> = episodes.filter { it.podcastId == podcastId }

    val current: Episode = episodes.first()
}
