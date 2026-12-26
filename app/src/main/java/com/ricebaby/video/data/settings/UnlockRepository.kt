package com.ricebaby.video.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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

private val Context.unlockDataStore: DataStore<Preferences> by preferencesDataStore(name = "ricebaby_unlock")

// 两份 DataStore 可能因进程中断而不同步。缺少有效站点时保留两个配置入口。
internal fun accessState(grants: Flow<Boolean>, settings: Flow<AppSettings>): Flow<Boolean> =
    combine(grants, settings) { granted, current -> granted && current.activeInstance != null }
        .distinctUntilChanged()

/** 入口口令只需要验证一次，之后记住解锁状态。 */
@Singleton
class UnlockRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
) {
    val unlocked = accessState(
        context.unlockDataStore.data.map { it[KEY_UNLOCKED] == true },
        settingsRepository.state,
    )

    suspend fun submit(passphrase: String): Boolean {
        if (!AppUnlock.matches(passphrase, BuildConfig.UNLOCK_SHA256)) return false
        // 先持久化站点，再发布解锁状态，首页首次读取时就有可用地址。
        settingsRepository.ensureDefaultInstance(
            name = context.getString(R.string.site_name),
            baseUrlRaw = BuildConfig.DEFAULT_BASE_URL,
        )
        grant()
        return true
    }

    /** 自带站点地址的进阶用法不需要口令，直接把解锁状态打开。 */
    suspend fun grant() {
        context.unlockDataStore.edit { prefs -> prefs[KEY_UNLOCKED] = true }
    }

    companion object {
        private val KEY_UNLOCKED = booleanPreferencesKey("unlocked")
    }
}
