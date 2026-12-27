package com.ricebaby.video.player

import com.ricebaby.video.data.db.HistoryDao
import com.ricebaby.video.data.db.HistoryEntity
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryFailoverTest {
    private val old = HistoryEntity(
        source = "a", vodId = "10", name = "海", episodeIndex = 2,
        positionMs = 15_000, durationMs = 60_000, updatedAt = 1,
    )
    private val playing = old.copy(source = "b", vodId = "20", updatedAt = 2)
    private val rows = mutableMapOf((old.source to old.vodId) to old)
    private val dao = object : HistoryDao {
        override suspend fun find(source: String, vodId: String) = rows[source to vodId]
        override suspend fun upsert(entry: HistoryEntity) { rows[entry.source to entry.vodId] = entry }
        override suspend fun remove(source: String, vodId: String) { rows.remove(source to vodId) }
        override fun observeRecord(source: String, vodId: String) = flowOf(rows[source to vodId])
        override fun observeTypes() = flowOf(rows.values.mapNotNull { it.typeName })
        override fun observeAll() = flowOf(rows.values.toList())
        override suspend fun clearAll() = rows.clear()
        override suspend fun upsertAll(entries: List<HistoryEntity>) = entries.forEach { upsert(it) }
    }

    @Test fun confirmedAlternativeReplacesOnlyTheResumedRecord() = runBlocking {
        val separate = old.copy(vodId = "11")
        dao.upsert(separate)
        dao.saveProgress(playing, old)
        assertNull(dao.find("a", "10"))
        assertEquals(separate, dao.find("a", "11"))
        val resumed = dao.find("b", "20")
        assertEquals(playing, resumed)
        assertEquals(PlaybackStart(2, 15_000), playbackStart(3, null, resumed))
    }

    @Test fun changedRecordIsNotRemovedByDelayedFailover() = runBlocking {
        val newer = old.copy(updatedAt = 5, episodeIndex = 4)
        dao.upsert(newer)
        dao.saveProgress(playing, old)
        assertEquals(newer, dao.find("a", "10"))
        assertEquals(playing, dao.find("b", "20"))
    }

    @Test fun progressOnTheSameLineRetainsTheRow() = runBlocking {
        val next = old.copy(positionMs = 16_000, updatedAt = 2)
        dao.saveProgress(next, old)
        assertEquals(listOf(next), rows.values.toList())
    }
}
