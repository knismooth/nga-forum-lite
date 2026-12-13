package com.nga.forumlite.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.database.dao.HistoryDao
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 设置页：DataStore 持久化 + 数据组内联动作（清空浏览历史） */
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val settingsStore: DataStoreSettingsStore,
        private val historyDao: HistoryDao,
        private val forumCacheDao: com.nga.forumlite.core.database.dao.ForumCacheDao,
        private val topicCacheDao: com.nga.forumlite.core.database.dao.TopicCacheDao,
        private val subjectCacheDao: com.nga.forumlite.core.database.dao.SubjectCacheDao,
        private val favoritesCacheDao: com.nga.forumlite.core.database.dao.FavoritesCacheDao,
        @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    ) : ViewModel() {
        /** 当前设置（未订阅时停流，首次订阅回填默认值） */
        val settings: StateFlow<AppSettings> =
            settingsStore.settings
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

        fun setThemeMode(mode: ThemeMode) {
            viewModelScope.launch { settingsStore.setThemeMode(mode) }
        }

        fun setFontSize(level: Int) {
            viewModelScope.launch { settingsStore.setFontSize(level) }
        }

        fun setImagePolicy(policy: ImagePolicy) {
            viewModelScope.launch { settingsStore.setImagePolicy(policy) }
        }

        fun setPollIntervalSec(seconds: Int) {
            viewModelScope.launch { settingsStore.setPollIntervalSec(seconds) }
        }

        fun setWifiOnly(enabled: Boolean) {
            viewModelScope.launch { settingsStore.setWifiOnly(enabled) }
        }

        fun setNightDnd(enabled: Boolean) {
            viewModelScope.launch { settingsStore.setNightDnd(enabled) }
        }

        /** 清空浏览历史（与历史页共用 historyDao.clear） */
        fun clearHistory() {
            viewModelScope.launch { historyDao.clear() }
        }

        /** 清理缓存：Room 缓存表全清 + cacheDir 文件（离线能力可重建） */
        fun clearCache() {
            viewModelScope.launch {
                forumCacheDao.clear()
                topicCacheDao.purge(0)
                subjectCacheDao.purge(0)
                favoritesCacheDao.purge(0)
                context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                println("NgaApi: clearCache done")
            }
        }
    }
