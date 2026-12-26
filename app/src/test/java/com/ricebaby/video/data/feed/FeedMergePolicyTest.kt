package com.ricebaby.video.data.feed

import com.ricebaby.video.data.douban.DoubanItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedMergePolicyTest {
    private fun items(n: Int) = (1..n).map { DoubanItem(id = "$it", title = "片$it", cover = "", rate = "", playable = true) }

    @Test
    fun `翻过多页后正常的新第一页仍可替换`() {
        val page = FeedPage(items(80), start = 60, hasMore = true)
        val result = page.replace(FeedMergePolicy.decideReplace(page.items, items(20)))
        assertEquals(FeedPage(items(20), start = 0, hasMore = true), result)
    }

    @Test
    fun `第一页原始满页时去重后仍可继续翻页`() {
        val raw = items(19) + items(1)
        val page = FeedPage().replace(FeedMergePolicy.decideReplace(emptyList(), raw))
        assertEquals(19, page.items.size)
        assertTrue(page.hasMore)
        assertEquals(20, page.append(items(40).takeLast(20)).start)
    }

    @Test
    fun `推荐翻页时沿用原标签直到成功刷新`() {
        val page = FeedPage(items(20), hasMore = true, requestTag = "热门")
        val next = page.append(items(40).takeLast(20))
        assertEquals("热门", next.requestTag)
        assertEquals("热门", next.replace(FeedMergePolicy.decideReplace(next.items, null), "欧美").requestTag)
        assertEquals("欧美", next.replace(FeedMergePolicy.decideReplace(next.items, items(20)), "欧美").requestTag)
    }

    @Test
    fun `保留旧内容时保留页码与下一页重试位置`() {
        val page = FeedPage(items(40), start = 20, hasMore = true)
        assertEquals(page, page.replace(FeedMergePolicy.decideReplace(page.items, items(3))))
        assertEquals(page, page.append(null))
        assertEquals(40, page.append(items(60).takeLast(20)).start)
    }

    @Test
    fun `重复页和短页会结束翻页且网格键不重复`() {
        val page = FeedPage(items(20), hasMore = true)
        assertFalse(page.append(items(20)).hasMore)
        assertFalse(page.append(emptyList()).hasMore)
        val next = page.append(items(21).takeLast(3))
        assertEquals(21, next.items.size)
        assertFalse(next.hasMore)
        val first = FeedMergePolicy.decideReplace(emptyList(), items(2) + items(2) + items(1).first().copy(id = ""))
        assertEquals(items(2), first.items)
    }

    @Test
    fun `正常替换用新列表`() {
        val d = FeedMergePolicy.decideReplace(items(20), items(20))
        assertEquals(20, d.items.size)
        assertFalse(d.keptOld)
        assertFalse(d.failed)
    }

    @Test
    fun `请求失败且有旧数据时保留旧列表`() {
        val old = items(20)
        val d = FeedMergePolicy.decideReplace(old, null)
        assertEquals(old, d.items)
        assertTrue(d.keptOld)
        assertTrue(d.failed)
    }

    @Test
    fun `请求失败且无旧数据时标记失败`() {
        val d = FeedMergePolicy.decideReplace(emptyList(), null)
        assertTrue(d.items.isEmpty())
        assertTrue(d.failed)
        assertFalse(d.keptOld)
    }

    @Test
    fun `新列表骤减到旧列表三分之一以下时保留旧列表`() {
        val old = items(20)
        val d = FeedMergePolicy.decideReplace(old, items(6))
        assertEquals(old, d.items)
        assertTrue(d.keptOld)
        assertFalse(d.failed)
    }

    @Test
    fun `新列表为空且旧列表非空时保留旧列表`() {
        val old = items(20)
        val d = FeedMergePolicy.decideReplace(old, emptyList())
        assertEquals(old, d.items)
        assertTrue(d.keptOld)
    }

    @Test
    fun `旧列表为空时空结果不算截断`() {
        val d = FeedMergePolicy.decideReplace(emptyList(), emptyList())
        assertTrue(d.items.isEmpty())
        assertFalse(d.keptOld)
        assertFalse(d.failed)
    }
}
