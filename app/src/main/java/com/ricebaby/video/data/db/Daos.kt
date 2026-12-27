package com.ricebaby.video.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SourceDao {
    @Query("SELECT * FROM video_sources WHERE enabled = 1 ORDER BY priority ASC, name ASC")
    fun observeEnabled(): Flow<List<VideoSourceEntity>>

    @Query("SELECT * FROM video_sources WHERE enabled = 1")
    suspend fun enabledOnce(): List<VideoSourceEntity>

    @Query("SELECT * FROM video_sources WHERE id = :id AND enabled = 1")
    suspend fun enabledById(id: String): VideoSourceEntity?

    @Query("SELECT COUNT(*) FROM video_sources WHERE enabled = 1")
    suspend fun enabledCount(): Int

    @Query("SELECT COUNT(*) FROM video_sources")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM video_sources")
    suspend fun allOnce(): List<VideoSourceEntity>

    @Query("SELECT MAX(updatedAt) FROM video_sources")
    suspend fun lastSyncedAt(): Long?

    @Query("DELETE FROM video_sources WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Upsert
    suspend fun upsertAll(sources: List<VideoSourceEntity>)

    @Query("DELETE FROM video_sources WHERE subscriptionUrl = :url")
    suspend fun deleteBySubscription(url: String)

    @androidx.room.Transaction
    suspend fun replaceSubscription(url: String, sources: List<VideoSourceEntity>) {
        deleteBySubscription(url)
        upsertAll(sources)
    }

    @Query("DELETE FROM video_sources")
    suspend fun clearAll()
}

@Dao
interface FavoriteDao {
    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE source = :source AND vodId = :vodId)")
    fun observeFavorite(source: String, vodId: String): Flow<Boolean>

    @Query("SELECT source || ':' || vodId FROM favorites")
    fun observeKeys(): Flow<List<String>>

    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Upsert
    suspend fun upsert(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE source = :source AND vodId = :vodId")
    suspend fun remove(source: String, vodId: String)

    @Query("DELETE FROM favorites")
    suspend fun clearAll()

    @Upsert
    suspend fun upsertAll(favorites: List<FavoriteEntity>)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history WHERE source = :source AND vodId = :vodId")
    suspend fun find(source: String, vodId: String): HistoryEntity?

    @Query("SELECT * FROM history WHERE source = :source AND vodId = :vodId")
    fun observeRecord(source: String, vodId: String): Flow<HistoryEntity?>

    @Query("SELECT typeName FROM history WHERE typeName IS NOT NULL AND typeName != '' ORDER BY updatedAt DESC")
    fun observeTypes(): Flow<List<String>>

    @Query("SELECT * FROM history ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Upsert
    suspend fun upsert(entry: HistoryEntity)

    // 自动换线后把本次播放的进度移到真正播通的线路。不能覆盖其他会话对旧记录的修改。
    @androidx.room.Transaction
    suspend fun saveProgress(entry: HistoryEntity, previous: HistoryEntity?) {
        upsert(entry)
        if (previous != null && (previous.source != entry.source || previous.vodId != entry.vodId) &&
            find(previous.source, previous.vodId) == previous
        ) {
            remove(previous.source, previous.vodId)
        }
    }

    @Query("DELETE FROM history WHERE source = :source AND vodId = :vodId")
    suspend fun remove(source: String, vodId: String)

    @Query("DELETE FROM history")
    suspend fun clearAll()

    @Upsert
    suspend fun upsertAll(entries: List<HistoryEntity>)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY updatedAt DESC LIMIT 12")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Upsert
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun remove(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()

    @Upsert
    suspend fun upsertAll(entries: List<SearchHistoryEntity>)
}
