package com.nga.forumlite.feature.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** 深色模式偏好（与 app 层 NgaTheme 的 DarkThemePref 三态对应） */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 图片加载策略 */
enum class ImagePolicy { ALWAYS, WIFI_ONLY, NONE }

/** 设置项聚合；所有取值均已收敛到合法区间 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontSize: Int = DEFAULT_FONT_SIZE, // 档位 1-5
    val imagePolicy: ImagePolicy = ImagePolicy.ALWAYS,
    val pollIntervalSec: Int = DEFAULT_POLL_INTERVAL_SEC, // 30-300 秒
    val wifiOnly: Boolean = false,
    val nightDnd: Boolean = false,
) {
    companion object {
        const val FONT_SIZE_MIN = 1
        const val FONT_SIZE_MAX = 5
        const val DEFAULT_FONT_SIZE = 3
        const val POLL_INTERVAL_MIN_SEC = 30
        const val POLL_INTERVAL_MAX_SEC = 300
        const val DEFAULT_POLL_INTERVAL_SEC = 120
    }
}

/** 设置持久化（DataStore，参照 core/session/ActiveUidStore 的 preferencesDataStore 委托写法） */
interface SettingsDataStore {
    val settings: Flow<AppSettings>

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setFontSize(level: Int)

    suspend fun setImagePolicy(policy: ImagePolicy)

    suspend fun setPollIntervalSec(seconds: Int)

    suspend fun setWifiOnly(enabled: Boolean)

    suspend fun setNightDnd(enabled: Boolean)
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings_store")

@Singleton
class DataStoreSettingsStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : SettingsDataStore {
        private val dataStore = context.settingsDataStore

        override val settings: Flow<AppSettings> =
            dataStore.data.map { prefs ->
                AppSettings(
                    themeMode =
                        prefs[KEY_THEME_MODE]
                            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                            ?: ThemeMode.SYSTEM,
                    fontSize =
                        (prefs[KEY_FONT_SIZE] ?: AppSettings.DEFAULT_FONT_SIZE)
                            .coerceIn(AppSettings.FONT_SIZE_MIN, AppSettings.FONT_SIZE_MAX),
                    imagePolicy =
                        prefs[KEY_IMAGE_POLICY]
                            ?.let { runCatching { ImagePolicy.valueOf(it) }.getOrNull() }
                            ?: ImagePolicy.ALWAYS,
                    pollIntervalSec =
                        (prefs[KEY_POLL_INTERVAL] ?: AppSettings.DEFAULT_POLL_INTERVAL_SEC)
                            .coerceIn(AppSettings.POLL_INTERVAL_MIN_SEC, AppSettings.POLL_INTERVAL_MAX_SEC),
                    wifiOnly = prefs[KEY_WIFI_ONLY] ?: false,
                    nightDnd = prefs[KEY_NIGHT_DND] ?: false,
                )
            }

        override suspend fun setThemeMode(mode: ThemeMode) {
            dataStore.edit { it[KEY_THEME_MODE] = mode.name }
        }

        override suspend fun setFontSize(level: Int) {
            dataStore.edit { it[KEY_FONT_SIZE] = level.coerceIn(AppSettings.FONT_SIZE_MIN, AppSettings.FONT_SIZE_MAX) }
        }

        override suspend fun setImagePolicy(policy: ImagePolicy) {
            dataStore.edit { it[KEY_IMAGE_POLICY] = policy.name }
        }

        override suspend fun setPollIntervalSec(seconds: Int) {
            dataStore.edit {
                it[KEY_POLL_INTERVAL] = seconds.coerceIn(AppSettings.POLL_INTERVAL_MIN_SEC, AppSettings.POLL_INTERVAL_MAX_SEC)
            }
        }

        override suspend fun setWifiOnly(enabled: Boolean) {
            dataStore.edit { it[KEY_WIFI_ONLY] = enabled }
        }

        override suspend fun setNightDnd(enabled: Boolean) {
            dataStore.edit { it[KEY_NIGHT_DND] = enabled }
        }

        companion object {
            private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
            private val KEY_FONT_SIZE = intPreferencesKey("font_size")
            private val KEY_IMAGE_POLICY = stringPreferencesKey("image_policy")
            private val KEY_POLL_INTERVAL = intPreferencesKey("poll_interval_sec")
            private val KEY_WIFI_ONLY = booleanPreferencesKey("wifi_only")
            private val KEY_NIGHT_DND = booleanPreferencesKey("night_dnd")
        }
    }
