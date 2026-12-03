package com.novabeat.music.data.lyrics

/**
 * 按曲名去网易云补歌词时的「防错配」层。
 *
 * 旧实现把 B站/备用/插件曲目的整串标题（常带【tag】❄《歌名》❄【原创PV付】）
 * 直接拿去搜，再无脑取 firstOrNull()。标题以【开头时清洗结果甚至是空串，
 * 只剩艺人名，于是随机匹配到一首完全不相干的歌，把它的 LRC 显示出来。
 *
 * 原则是「宁缺毋滥」：先抽出真正的歌名，再对搜索结果逐条打分，
 * 低于阈值就不返回歌词，绝不硬塞一首错歌。
 */
object LyricMatcher {

    /** 低于此分数视为错配，返回空歌词。 */
    const val ACCEPT = 0.45

    /**
     * B站 / 备用 / 插件视频标题里常见的「标签词」。这类词不是歌名，
     * 拿去搜会命中一堆不相干的歌，再被「包含关系」的高分捷径误判为匹配。
     * 命中后整条检索式作废，宁可空歌词。
     */
    private val NOISE_WORDS = setOf(
        "mv", "pv", "amv", "mad", "4k", "8k", "1080p", "720p", "60fps", "120fps",
        "完整版", "现场版", "现场", "live", "翻唱", "cover", "官方", "字幕", "合集", "全集",
        "纯享", "无歌词", "op", "ed", "ost", "预告", "花絮", "直播", "录播", "搬运",
        "修复", "高清", "试听", "片段", "伴奏", "instrumental", "无损", "hires", "hi-res",
        "主题曲", "片头曲", "片尾曲", "插曲", "remix", "鬼畜", "vlog", "reaction",
        "上", "中", "下", "p1", "p2", "p3", "part1", "part2", "bd", "dvd", "tv",
        "official", "audio", "lyrics", "lyric", "video", "mv版", "完整", "饭制", "剪辑",
    )

    /** 一段文本是否像「真歌名」：至少 2 个中日韩文字，或至少 4 个拉丁字母。 */
    fun isCredibleTarget(target: String): Boolean {
        val n = normalize(target)
        if (n.length < 2) return false
        if (n.all { it.isDigit() }) return false
        if (NOISE_WORDS.contains(n)) return false
        // 把噪声词全部剥掉后还有内容，才算有歌名（如「4K 完整版」剥完为空）。
        val stripped = NOISE_WORDS.fold(n) { acc, w -> acc.replace(w, "") }
        if (stripped.length < 2) return false
        val cjk = stripped.count { c ->
            c in '\u4e00'..'\u9fff' || c in '\u3040'..'\u30ff' || c in '\uac00'..'\ud7af'
        }
        val latin = stripped.count { it in 'a'..'z' || it in 'A'..'Z' }
        return cjk >= 2 || latin >= 4
    }

    /** 供 Repository 前置判断：标题里到底有没有能拿去搜的歌名。 */
    fun hasUsableSongName(title: String, artist: String = ""): Boolean =
        queries(title, artist).isNotEmpty()

    data class Query(val search: String, val target: String)

    private val BRACKET_BLOCK = Regex("""[【〖\[（(][^】〗\]）)]*[】〗\]）)]""")
    private val BOOK_TITLE = Regex("""[《〈＜<]([^》〉＞>]{1,40})[》〉＞>]""")
    private val DECORATION = Regex("""[❄✦★☆♪♫·•~～_=+\-—|｜/\\\[\]{}()（）【】〖〗《》〈＞＜>♡❤※▁▂▃■□▲△▼▽◆◇◎●○]+""")

    /** 只留中日韩文字、字母与数字，小写化，用于比对。 */
    private fun normalize(s: String): String = buildString {
        s.lowercase().forEach { c ->
            if (c.isLetterOrDigit()) append(c)
        }
    }

    /** 抽取《》〈〉内的文本：B站标题里这通常才是真歌名。 */
    private fun bookTitles(title: String): List<String> =
        BOOK_TITLE.findAll(title).map { it.groupValues[1].trim() }
            .filter { normalize(it).length >= 2 }.distinct().toList()

    /** 去掉装饰块、方括号块、副标题，得到主标题。 */
    private fun mainTitle(title: String): String {
        var s = BRACKET_BLOCK.replace(title, " ")
        // 副标题常见分隔：中文逗号、竖线、破折号、连字符、冒号后的补充说明
        s = s.split(Regex("""[，,｜|—–:：\-]""")).firstOrNull().orEmpty()
        s = DECORATION.replace(s, " ")
        return s.trim()
    }

    /**
     * 生成最多 3 条检索式。target 是评分用的「真歌名」，search 是发给接口的完整 query。
     */
    fun queries(title: String, artist: String): List<Query> {
        val out = LinkedHashMap<String, Query>()
        fun add(target: String, search: String = target) {
            val t = target.trim()
            if (!isCredibleTarget(t)) return
            val q = search.trim().ifBlank { t }
            out.putIfAbsent(q, Query(q, t))
        }
        // 1) 书名号内歌名优先级最高
        bookTitles(title).take(2).forEach { add(it) }
        // 2) 去掉装饰块后的主标题
        val main = mainTitle(title)
        if (normalize(main).length >= 2) {
            add(main)
            if (artist.isNotBlank() && normalize(artist).length >= 2) add(main, "$main $artist")
        }
        return out.values.take(3).toList()
    }

    private fun bigrams(s: String): Set<String> {
        if (s.length < 2) return setOf(s)
        return (0 until s.length - 1).map { s.substring(it, it + 2) }.toHashSet()
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.intersect(b).size.toDouble()
        return inter / (a.size + b.size - inter)
    }

    /**
     * 目标歌名与候选曲目的相似度 0~1。
     * 完全一致 / 互相包含给高分；否则用字符 bigram 的 Jaccard；艺人命中额外加权。
     */
    fun score(target: String, candidateTitle: String, artist: String, candidateArtist: String): Double {
        val a = normalize(target)
        val b = normalize(candidateTitle)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var s = when {
            // 短词（如「4K」「现场」）不享受完全一致 / 包含关系的高分捷径，
            // 否则一个两字符标签就能 1.0 命中同名短曲，把错歌词显示出来。
            a.length < 4 || b.length < 4 -> jaccard(bigrams(a), bigrams(b))
            a == b -> 1.0
            a.contains(b) || b.contains(a) -> 0.86 + 0.14 * minOf(a.length, b.length) / maxOf(a.length, b.length)
            else -> jaccard(bigrams(a), bigrams(b))
        }
        val ar = normalize(artist)
        val br = normalize(candidateArtist)
        if (ar.length >= 2 && br.length >= 2 && (ar.contains(br) || br.contains(ar))) {
            s += 0.08
        }
        return s.coerceIn(0.0, 1.0)
    }
}
