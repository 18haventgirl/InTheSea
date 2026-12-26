package com.ricebaby.video.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ricebaby.video.BuildConfig
import com.ricebaby.video.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val Context.unlockDataStore: DataStore<Preferences> by preferencesDataStore(name = "ricebaby_unlock")

internal data class AccessGrant(val granted: Boolean, val revision: String? = null)

internal fun isBuiltInSite(url: String): Boolean {
    val host = url.toHttpUrlOrNull()?.host?.trimEnd('.') ?: return false
    return host == BuildConfig.DEFAULT_BASE_URL.toHttpUrlOrNull()?.host
}

// 内置站点的授权随口令更新失效。自建站点不依赖内置口令，沿用已有授权。
internal fun accessState(grants: Flow<AccessGrant>, settings: Flow<AppSettings>): Flow<Boolean> =
    combine(grants, settings) { grant, current ->
        val site = current.activeInstance ?: return@combine false
        grant.granted && (!isBuiltInSite(site.baseUrl) || grant.revision == BuildConfig.UNLOCK_SHA256)
    }.distinctUntilChanged()

/** 入口口令只需要验证一次，之后记住解锁状态。 */
@Singleton
class UnlockRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
) {
    val unlocked = accessState(
        context.unlockDataStore.data.map { AccessGrant(it[KEY_UNLOCKED] == true, it[KEY_REVISION]) },
        settingsRepository.state,
    )

    suspend fun submit(passphrase: String): Boolean {
        if (!AppUnlock.matches(passphrase, BuildConfig.UNLOCK_SHA256)) return false
        // 先持久化站点，再发布解锁状态，首页首次读取时就有可用地址。
        settingsRepository.ensureDefaultInstance(
            name = context.getString(R.string.site_name),
            baseUrlRaw = BuildConfig.DEFAULT_BASE_URL,
        )
        context.unlockDataStore.edit {
            it[KEY_UNLOCKED] = true
            it[KEY_REVISION] = BuildConfig.UNLOCK_SHA256
        }
        return true
    }

    /** 自带站点地址的进阶用法不需要口令，直接把解锁状态打开。 */
    suspend fun grantSelfHosted() {
        context.unlockDataStore.edit { prefs -> prefs[KEY_UNLOCKED] = true }
    }

    companion object {
        private val KEY_UNLOCKED = booleanPreferencesKey("unlocked")
        private val KEY_REVISION = stringPreferencesKey("passphrase_revision")
    }
}
