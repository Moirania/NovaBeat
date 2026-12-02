package com.novabeat.music.data.repository

import com.google.gson.Gson
import com.novabeat.music.core.model.CustomSource
import com.novabeat.music.core.model.Episode
import com.novabeat.music.core.model.Playlist
import com.novabeat.music.core.model.Podcast
import com.novabeat.music.core.model.Track
import com.novabeat.music.data.local.LocalRecordDao
import com.novabeat.music.data.local.LocalRecordEntity
import com.novabeat.music.data.local.RecordKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Room 之上的领域读写层。所有本地数据经此进出，UI 不直接碰 DAO。 */
class LibraryRepository(private val dao: LocalRecordDao, private val gson: Gson) {

    private suspend fun put(kind: String, key: String, payload: Any) = withContext(Dispatchers.IO) {
        dao.put(LocalRecordEntity(key, kind, gson.toJson(payload), System.currentTimeMillis()))
    }

    private suspend fun raw(kind: String): List<LocalRecordEntity> = withContext(Dispatchers.IO) { dao.byKind(kind) }

    suspend fun favorites(): List<Track> = raw(RecordKind.FAVORITE).mapNotNull {
        runCatching { gson.fromJson(it.payload, Track::class.java) }.getOrNull()
    }
    suspend fun addFavorite(track: Track) = put(RecordKind.FAVORITE, track.id, track)
    suspend fun removeFavorite(id: String) = withContext(Dispatchers.IO) { dao.deleteOfKind(id, RecordKind.FAVORITE) }

    suspend fun playlists(): List<Playlist> = raw(RecordKind.PLAYLIST).mapNotNull {
        runCatching { gson.fromJson(it.payload, Playlist::class.java) }.getOrNull()
    }
    suspend fun savePlaylist(playlist: Playlist) = put(RecordKind.PLAYLIST, playlist.id, playlist)
    suspend fun removePlaylist(id: String) = withContext(Dispatchers.IO) { dao.deleteOfKind(id, RecordKind.PLAYLIST) }
    suspend fun playlist(id: String): Playlist? = withContext(Dispatchers.IO) {
        dao.byKey(id)?.let { runCatching { gson.fromJson(it.payload, Playlist::class.java) }.getOrNull() }
    }
    suspend fun addTrackToPlaylist(id: String, track: Track) {
        val pl = playlist(id) ?: return
        if (pl.trackIds.contains(track.id)) return
        savePlaylist(pl.copy(trackIds = pl.trackIds + track.id))
    }
    suspend fun playlistTracks(id: String): List<Track> {
        val pl = playlist(id) ?: return emptyList()
        val all = (favorites() + recent() + downloadedTracks()).associateBy { it.id }
        return pl.trackIds.mapNotNull { all[it] }
    }

    suspend fun subscriptions(): List<Podcast> = raw(RecordKind.SUBSCRIPTION).mapNotNull {
        runCatching { gson.fromJson(it.payload, Podcast::class.java) }.getOrNull()
    }
    suspend fun subscribe(podcast: Podcast) = put(RecordKind.SUBSCRIPTION, podcast.id, podcast.copy(subscribed = true))
    suspend fun unsubscribe(id: String) = withContext(Dispatchers.IO) { dao.deleteOfKind(id, RecordKind.SUBSCRIPTION) }

    suspend fun downloads(): List<Episode> = raw(RecordKind.DOWNLOAD).mapNotNull {
        runCatching { gson.fromJson(it.payload, Episode::class.java) }.getOrNull()
    }
    suspend fun addDownload(episode: Episode) = put(RecordKind.DOWNLOAD, episode.id, episode)
    suspend fun removeDownload(id: String) = withContext(Dispatchers.IO) { dao.deleteOfKind(id, RecordKind.DOWNLOAD) }

    /** 歌曲离线下载：Track.url 指向应用私有文件，播放时 resolveUrls 直接返回。 */
    suspend fun downloadedTracks(): List<Track> = raw(RecordKind.TRACK_DOWNLOAD).mapNotNull {
        runCatching { gson.fromJson(it.payload, Track::class.java) }.getOrNull()
    }
    suspend fun addTrackDownload(track: Track) = put(RecordKind.TRACK_DOWNLOAD, track.id, track)
    suspend fun removeTrackDownload(id: String) = withContext(Dispatchers.IO) { dao.deleteOfKind(id, RecordKind.TRACK_DOWNLOAD) }

    suspend fun recent(): List<Track> = raw(RecordKind.RECENT).mapNotNull {
        runCatching { gson.fromJson(it.payload, Track::class.java) }.getOrNull()
    }
    suspend fun addRecent(track: Track) = put(RecordKind.RECENT, track.id, track)

    suspend fun history(): List<Episode> = raw(RecordKind.HISTORY).mapNotNull {
        runCatching { gson.fromJson(it.payload, Episode::class.java) }.getOrNull()
    }
    suspend fun addHistory(episode: Episode) = put(RecordKind.HISTORY, episode.id, episode)

    suspend fun searchHistory(): List<String> = raw(RecordKind.SEARCH).mapNotNull {
        runCatching { gson.fromJson(it.payload, String::class.java) }.getOrNull()
    }
    suspend fun addSearch(word: String) = put(RecordKind.SEARCH, word, word)
    suspend fun clearSearch() = withContext(Dispatchers.IO) { dao.clearKind(RecordKind.SEARCH) }
    suspend fun removeSearch(word: String) = withContext(Dispatchers.IO) { dao.deleteOfKind(word, RecordKind.SEARCH) }

    suspend fun progress(episodeId: String): Long = withContext(Dispatchers.IO) {
        dao.byKey("progress_$episodeId")?.payload?.toLongOrNull() ?: 0L
    }
    suspend fun saveProgress(episodeId: String, positionMs: Long) = withContext(Dispatchers.IO) {
        dao.put(LocalRecordEntity("progress_$episodeId", RecordKind.PROGRESS, positionMs.toString(), System.currentTimeMillis()))
    }

    /** 用户手动标注的歌词（可含振假名标记），按曲目 id 覆盖在线歌词。 */
    suspend fun lyricOverride(trackId: String): String = withContext(Dispatchers.IO) {
        dao.byKey("lyric_$trackId")?.payload.orEmpty()
    }
    suspend fun saveLyricOverride(trackId: String, text: String) = withContext(Dispatchers.IO) {
        if (text.isBlank()) dao.deleteOfKind("lyric_$trackId", RecordKind.LYRIC_OVERRIDE)
        else dao.put(LocalRecordEntity("lyric_$trackId", RecordKind.LYRIC_OVERRIDE, text, System.currentTimeMillis()))
    }

    /** 用户为本机曲目导入的封面：存应用私有路径，避免依赖网络封面。 */
    suspend fun coverOverride(trackId: String): String = withContext(Dispatchers.IO) {
        dao.byKey("cover_$trackId")?.payload.orEmpty()
    }
    suspend fun allCoverOverrides(): Map<String, String> = withContext(Dispatchers.IO) {
        raw(RecordKind.COVER_OVERRIDE).associate { it.key.removePrefix("cover_") to it.payload }
    }
    suspend fun saveCoverOverride(trackId: String, path: String) = withContext(Dispatchers.IO) {
        if (path.isBlank()) dao.deleteOfKind("cover_$trackId", RecordKind.COVER_OVERRIDE)
        else dao.put(LocalRecordEntity("cover_$trackId", RecordKind.COVER_OVERRIDE, path, System.currentTimeMillis()))
    }

    // ---- 用户导入的公开音源配置（payload 是配置 JSON 原文，不走 Gson 二次序列化） ----
    suspend fun customSources(): List<CustomSource> = withContext(Dispatchers.IO) {
        raw(RecordKind.CUSTOM_SOURCE).mapNotNull { CustomSource.fromJson(it.payload) }
    }
    suspend fun saveCustomSource(src: CustomSource) = withContext(Dispatchers.IO) {
        dao.put(LocalRecordEntity(src.id, RecordKind.CUSTOM_SOURCE, src.toJson(), System.currentTimeMillis()))
    }
    suspend fun removeCustomSource(id: String) = withContext(Dispatchers.IO) {
        dao.deleteOfKind(id, RecordKind.CUSTOM_SOURCE)
    }

    // ---- 用户导入的本机音频文件 ----
    suspend fun importedTracks(): List<Track> = raw(RecordKind.IMPORT_TRACK).mapNotNull {
        runCatching { gson.fromJson(it.payload, Track::class.java) }.getOrNull()
    }
    suspend fun addImportedTrack(track: Track) = put(RecordKind.IMPORT_TRACK, track.id, track)
    suspend fun removeImportedTrack(id: String) = withContext(Dispatchers.IO) {
        dao.deleteOfKind(id, RecordKind.IMPORT_TRACK)
    }
}
