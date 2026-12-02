package com.novabeat.music.data.remote

import com.novabeat.music.core.model.Episode
import com.novabeat.music.core.model.Podcast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

/**
 * RSS 2.0 / Atom 订阅源解析。只访问用户自行填写的公开 feed 地址，
 * 不内置任何节目目录或第三方聚合接口。
 */
class RssFeedParser {
    data class Feed(val podcast: Podcast, val episodes: List<Episode>)

    suspend fun parse(feedUrl: String, subscribed: Boolean = false): Result<Feed> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = Http.get(feedUrl, mapOf("Accept" to "application/rss+xml, application/atom+xml, application/xml, text/xml, */*"))
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(StringReader(raw))

            var title = ""
            var author = ""
            var description = ""
            var cover = ""
            val episodes = mutableListOf<Episode>()
            var inItem = false
            var itemTitle = ""
            var itemDesc = ""
            var itemAudio = ""
            var itemDate = ""
            var itemCover = ""
            var tag = ""

            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> {
                        tag = parser.name
                        when (tag.lowercase()) {
                            "item", "entry" -> {
                                inItem = true
                                itemTitle = ""; itemDesc = ""; itemAudio = ""; itemDate = ""; itemCover = ""
                            }
                            "enclosure", "media:content", "content" -> if (inItem) {
                                val u = parser.getAttributeValue(null, "url").orEmpty()
                                    .ifBlank { parser.getAttributeValue(null, "src").orEmpty() }
                                val type = parser.getAttributeValue(null, "type").orEmpty()
                                val looksAudio = type.startsWith("audio") || type.isBlank() ||
                                        u.substringBefore("?").lowercase().let { it.endsWith(".mp3") || it.endsWith(".m4a") || it.endsWith(".aac") || it.endsWith(".ogg") }
                                if (u.isNotBlank() && looksAudio && itemAudio.isBlank()) itemAudio = u
                            }
                            "link" -> if (inItem) {
                                val rel = parser.getAttributeValue(null, "rel").orEmpty()
                                val href = parser.getAttributeValue(null, "href").orEmpty()
                                if (rel == "enclosure" && href.startsWith("http")) itemAudio = href
                            }
                            "image", "itunes:image" -> {
                                val href = parser.getAttributeValue(null, "href").orEmpty()
                                if (inItem && href.startsWith("http")) itemCover = href
                                else if (!inItem && href.startsWith("http")) cover = href
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotBlank()) when (tag.lowercase()) {
                            "title" -> if (inItem) itemTitle += text else title += text
                            "author", "itunes:author", "name" -> if (inItem) itemDesc += "" else author += text
                            "description", "summary", "itunes:summary", "content" ->
                                if (inItem) itemDesc += text else description += text
                            "pubdate", "published", "updated", "dc:date" -> if (inItem) itemDate += text
                            "url" -> if (!inItem && cover.isBlank() && text.startsWith("http")) cover = text
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val end = parser.name.lowercase()
                        if (end == "item" || end == "entry") {
                            if (itemAudio.isNotBlank()) {
                                episodes += Episode(
                                    id = itemAudio,
                                    podcastId = feedUrl,
                                    title = itemTitle.ifBlank { "未命名单集" },
                                    podcastTitle = title,
                                    author = author,
                                    description = itemDesc.take(500),
                                    coverUrl = itemCover.ifBlank { cover },
                                    audioUrl = itemAudio,
                                    published = itemDate,
                                )
                            }
                            inItem = false
                        }
                        tag = ""
                    }
                }
                parser.next()
            }

            if (title.isBlank()) title = "未命名节目"
            val podcast = Podcast(
                id = feedUrl,
                title = title,
                author = author.ifBlank { "未知主播" },
                description = description.take(500),
                coverUrl = cover,
                feedUrl = feedUrl,
                subscribed = subscribed,
            )
            Feed(podcast, episodes)
        }
    }
}
