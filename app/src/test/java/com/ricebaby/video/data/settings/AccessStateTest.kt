package com.ricebaby.video.data.settings

import com.ricebaby.video.data.model.SiteInstance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessStateTest {
    private val site = SiteInstance("a", "自定义站点", "https://example.test")
    private val configured = AppSettings(instances = listOf(site), activeInstanceId = site.id)

    @Test
    fun `仅有解锁标志时保留口令与自定义站点入口`() = runBlocking {
        assertFalse(accessState(flowOf(true), flowOf(AppSettings())).first())
    }

    @Test
    fun `站点选择指向已删除的记录时不能打开空首页`() = runBlocking {
        val stale = configured.copy(activeInstanceId = "missing")
        assertFalse(accessState(flowOf(true), flowOf(stale)).first())
    }

    @Test
    fun `站点写入后仍需完成授权`() = runBlocking {
        assertFalse(accessState(flowOf(false), flowOf(configured)).first())
        assertTrue(accessState(flowOf(true), flowOf(configured)).first())
    }

    @Test
    fun `中断后重新设置站点即可进入首页且移除后可再次配置`() = runBlocking {
        withTimeout(5_000) {
            val settings = MutableStateFlow(AppSettings())
            val access = accessState(flowOf(true), settings).produceIn(this)
            try {
                assertFalse(access.receive())
                settings.value = configured
                assertTrue(access.receive())
                settings.value = AppSettings()
                assertFalse(access.receive())
            } finally {
                access.cancel()
            }
        }
    }
}
