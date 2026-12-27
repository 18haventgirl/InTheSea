package com.ricebaby.video.player

import android.database.sqlite.SQLiteException
import android.util.Log
import com.ricebaby.video.data.db.HistoryDao
import com.ricebaby.video.data.db.HistoryEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 进度写入由应用持有，返回导航栈时不会随 ViewModel 取消。Room 自行调度数据库线程。 */
@Singleton
class PlaybackHistory @Inject constructor(private val dao: HistoryDao) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()

    fun save(snapshot: HistoryEntity, previous: HistoryEntity? = null) {
        scope.launch {
            try {
                mutex.withLock {
                    if (previous == null) dao.upsert(snapshot) else dao.saveProgress(snapshot, previous)
                }
            } catch (e: SQLiteException) {
                Log.w("PlaybackHistory", "未能保存观看进度", e)
            }
        }
    }

    fun observeRecord(source: String, vodId: String) = dao.observeRecord(source, vodId)

    suspend fun find(source: String, vodId: String): HistoryEntity? =
        mutex.withLock { dao.find(source, vodId) }
}
