package com.novabeat.music.data.repository

import com.novabeat.music.core.model.Episode
import com.novabeat.music.core.model.Podcast
import com.novabeat.music.data.remote.RssFeedParser
import com.novabeat.music.download.DownloadManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 播客内容线：用户自行添加的 RSS / Atom 源、单集、下载。 */
class PodcastRepository(
    private val rss: RssFeedParser,
    private val downloads: DownloadManager,
) {
    suspend fun validateFeed(feedUrl: String): Result<Podcast> = withContext(Dispatchers.IO) {
        rss.parse(feedUrl).map { it.podcast }
    }

    suspend fun episodes(podcast: Podcast): List<Episode> = withContext(Dispatchers.IO) {
        rss.parse(podcast.feedUrl).getOrNull()?.episodes.orEmpty()
    }

    suspend fun download(episode: Episode, onProgress: suspend (Float) -> Unit): Result<String> =
        downloads.download(episode.audioUrl, "eps_${episode.id.hashCode()}", onProgress = onProgress)

    fun downloadedPath(episode: Episode): String =
        "file://${downloads.localFile("eps_${episode.id.hashCode()}").absolutePath}"

    fun isDownloaded(episode: Episode): Boolean = downloads.exists("eps_${episode.id.hashCode()}")

    fun deleteDownload(episode: Episode) { downloads.delete("eps_${episode.id.hashCode()}") }
}
