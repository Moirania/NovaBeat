package com.novabeat.music.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

/**
 * 本地持久化用一张通用记录表承载：收藏、歌单、订阅、下载、播放进度、搜索历史。
 * 这是设计决策（非 M3 / Room 规范）：用 kind 分区换取单一 Entity 与稳定的 KSP 生成，
 * 避免为每个领域对象写一套 migration。
 */
@Entity(tableName = "local_records")
data class LocalRecordEntity(
    @PrimaryKey val key: String,
    val kind: String,
    val payload: String,
    val updatedAt: Long,
)

object RecordKind {
    const val FAVORITE = "favorite"
    const val PLAYLIST = "playlist"
    const val SUBSCRIPTION = "subscription"
    const val DOWNLOAD = "download"
    const val RECENT = "recent"
    const val HISTORY = "history"
    const val PROGRESS = "progress"
    const val SEARCH = "search"
    const val TRACK_DOWNLOAD = "track_download"
    const val LYRIC_OVERRIDE = "lyric_override"
    const val COVER_OVERRIDE = "cover_override"
    const val CUSTOM_SOURCE = "custom_source"
    const val IMPORT_TRACK = "import_track"
}

@Dao
interface LocalRecordDao {
    @Query("SELECT * FROM local_records WHERE kind = :kind ORDER BY updatedAt DESC")
    suspend fun byKind(kind: String): List<LocalRecordEntity>

    @Query("SELECT * FROM local_records WHERE key = :key LIMIT 1")
    suspend fun byKey(key: String): LocalRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(record: LocalRecordEntity)

    @Query("DELETE FROM local_records WHERE key = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM local_records WHERE key = :key AND kind = :kind")
    suspend fun deleteOfKind(key: String, kind: String)

    @Query("DELETE FROM local_records WHERE kind = :kind")
    suspend fun clearKind(kind: String)

    @Query("DELETE FROM local_records")
    suspend fun clearAll()
}

@Database(entities = [LocalRecordEntity::class], version = 1, exportSchema = false)
abstract class NovaBeatDatabase : RoomDatabase() {
    abstract fun localRecordDao(): LocalRecordDao
}
