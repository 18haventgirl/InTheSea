package com.ricebaby.video.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeGroupsTest {
    @Test
    fun `短剧单页展示且空清单不生成区间`() {
        assertTrue(episodeGroups(0).isEmpty())
        assertEquals(listOf(0..35), episodeGroups(36))
    }

    @Test
    fun `长剧分组不漏集也不重复并保留原始集序`() {
        for (count in listOf(37, 48, 49, 500, 1000)) {
            val groups = episodeGroups(count)
            assertEquals((0 until count).toList(), groups.flatten())
            assertTrue(groups.all { it.count() in 1..24 })
        }
        assertEquals(480..499, episodeGroups(500).last())
    }
}
