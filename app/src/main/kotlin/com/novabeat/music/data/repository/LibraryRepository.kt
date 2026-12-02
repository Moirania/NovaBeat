package com.novabeat.music.data.repository

import com.google.gson.Gson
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
    suspend fun removeFavorite(id: String) = withContext(Dispatchers.IO) { dao.delete(id) }

    suspend fun playlists(): List<Playlist> = raw(RecordKind.PLAYLIST).mapNotNull {
        runCatching { gson.fromJson(it.payload, Playlist::class.java) }.getOrNull()
    }
    suspend fun savePlaylist(playlist: Playlist) = put(RecordKind.PLAYLIST, playlist.id, playlist)
    suspend fun removePlaylist(id: String) = withContext(Dispatchers.IO) { dao.delete(id) }

    suspend fun subscriptions(): List<Podcast> = raw(RecordKind.SUBSCRIPTION).mapNotNull {
        runCatching { gson.fromJson(it.payload, Podcast::class.java) }.getOrNull()
    }
    suspend fun subscribe(podcast: Podcast) = put(RecordKind.SUBSCRIPTION, podcast.id, podcast.copy(subscribed = true))
    suspend fun unsubscribe(id: String) = withContext(Dispatchers.IO) { dao.delete(id) }

    suspend fun downloads(): List<Episode> = raw(RecordKind.DOWNLOAD).mapNotNull {
        runCatching { gson.fromJson(it.payload, Episode::class.java) }.getOrNull()
    }
    suspend fun addDownload(episode: Episode) = put(RecordKind.DOWNLOAD, episode.id, episode)
    suspend fun removeDownload(id: String) = withContext(Dispatchers.IO) { dao.delete(id) }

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
    suspend fun removeSearch(word: String) = withContext(Dispatchers.IO) { dao.delete(word) }

    suspend fun progress(episodeId: String): Long = withContext(Dispatchers.IO) {
        dao.byKey("progress_$episodeId")?.payload?.toLongOrNull() ?: 0L
    }
    suspend fun saveProgress(episodeId: String, positionMs: Long) = withContext(Dispatchers.IO) {
        dao.put(LocalRecordEntity("progress_$episodeId", RecordKind.PROGRESS, positionMs.toString(), System.currentTimeMillis()))
    }
}
