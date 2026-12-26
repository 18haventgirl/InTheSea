package com.ricebaby.video.ui.detail

import com.ricebaby.video.data.db.HistoryEntity
import com.ricebaby.video.net.Episode
import com.ricebaby.video.net.VideoDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailHistoryTest {
    private val detail = VideoDetail(
        id = "1", name = "test", pic = null, typeName = null, year = null, area = null,
        actor = null, director = null, content = null, remarks = null, source = "test",
        episodes = List(50) { Episode("第${it + 1}集", "") },
    )
    private val previous = HistoryEntity(
        source = "test", vodId = "1", name = "test", episodeIndex = 30, updatedAt = 100,
    )
    private val loaded = DetailUiState(detail = detail).withHistory(previous)

    @Test fun initialLoadRestoresValidProgress() {
        assertTrue(loaded.hasHistory)
        assertEquals(30, loaded.selectedEpisode)
        assertFalse(loaded.episodePicked)
    }

    @Test fun failedAttemptDoesNotUndoManualSelection() {
        val picked = loaded.copy(selectedEpisode = 49, episodePicked = true)
        assertSame(picked, picked.withHistory(previous.copy()))
        assertSame(picked, picked.withHistory(null))
    }

    @Test fun progressFromPlayerUpdatesEpisodeAndResumeButton() {
        val picked = loaded.copy(selectedEpisode = 35, episodePicked = true)
        val result = picked.withHistory(previous.copy(episodeIndex = 36, updatedAt = 101))
        assertEquals(36, result.selectedEpisode)
        assertTrue(result.hasHistory)
        assertFalse(result.episodePicked)
    }

    @Test fun badEpisodeCannotReplaceSelection() {
        for (index in listOf(-1, 50)) {
            assertSame(loaded, loaded.withHistory(previous.copy(episodeIndex = index, updatedAt = 200)))
        }
    }
}
