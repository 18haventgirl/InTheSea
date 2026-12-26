package com.ricebaby.video.data.settings

import com.ricebaby.video.BuildConfig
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
    fun `内置站点拒绝旧版授权和过期口令但接受本次验证`() = runBlocking {
        val builtIn = flowOf(configured.copy(instances = listOf(site.copy(baseUrl = BuildConfig.DEFAULT_BASE_URL))))
        assertFalse(accessState(flowOf(AccessGrant(true)), builtIn).first())
        assertFalse(accessState(flowOf(AccessGrant(true, "expired")), builtIn).first())
        assertFalse(accessState(flowOf(AccessGrant(false, BuildConfig.UNLOCK_SHA256)), builtIn).first())
        assertTrue(accessState(flowOf(AccessGrant(true, BuildConfig.UNLOCK_SHA256)), builtIn).first())
    }

    @Test
    fun `自建站点保留原有授权且内置域名大小写和路径不影响识别`() = runBlocking {
        assertTrue(accessState(flowOf(AccessGrant(true, "old")), flowOf(configured)).first())
        assertTrue(isBuiltInSite(BuildConfig.DEFAULT_BASE_URL.uppercase() + "/path/"))
        assertFalse(isBuiltInSite(site.baseUrl))
    }

    @Test
    fun `仅有解锁标志时保留口令与自定义站点入口`() = runBlocking {
        assertFalse(accessState(flowOf(AccessGrant(true)), flowOf(AppSettings())).first())
    }

    @Test
    fun `站点选择指向已删除的记录时不能打开空首页`() = runBlocking {
        val stale = configured.copy(activeInstanceId = "missing")
        assertFalse(accessState(flowOf(AccessGrant(true)), flowOf(stale)).first())
    }

    @Test
    fun `站点写入后仍需完成授权`() = runBlocking {
        assertFalse(accessState(flowOf(AccessGrant(false)), flowOf(configured)).first())
        assertTrue(accessState(flowOf(AccessGrant(true)), flowOf(configured)).first())
    }

    @Test
    fun `中断后重新设置站点即可进入首页且移除后可再次配置`() = runBlocking {
        withTimeout(5_000) {
            val settings = MutableStateFlow(AppSettings())
            val access = accessState(flowOf(AccessGrant(true)), settings).produceIn(this)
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
