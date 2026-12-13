package com.nga.forumlite.core.session

import com.nga.forumlite.core.network.FavoriteForum
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.addFavoriteForum
import com.nga.forumlite.core.network.delFavoriteForum
import com.nga.forumlite.core.network.fetchFavoriteForums
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 版块/子版面收藏全局状态（F4/F5/F6）：BoardViewModel（版块树星标 + 收藏 Tab）与
 * TopicListViewModel（子版面星标）共享——任意一处切换收藏，所有页面即时同步
 * （此前两处各自拉取，子版面收藏后首页收藏 Tab 要重启才更新）。
 */
@Singleton
class ForumFavoritesStore
    @Inject
    constructor(
        private val api: NgaApiClient,
    ) {
        private val _forums = MutableStateFlow<List<FavoriteForum>>(emptyList())
        val forums: StateFlow<List<FavoriteForum>> = _forums.asStateFlow()

        private val _keys = MutableStateFlow<Set<String>>(emptySet())
        val keys: StateFlow<Set<String>> = _keys.asStateFlow()

        /** 从服务端刷新（F4）；失败保持现状 */
        suspend fun refresh() {
            try {
                val entries = api.fetchFavoriteForums()
                _forums.value = entries
                _keys.value = entries.map { it.key }.toSet()
            } catch (e: NgaApiException) {
                // 静默：保留现有状态
            }
        }

        /** 星标切换（F5/F6）：乐观更新 → 失败回滚 → 成功以服务端为准刷新 */
        suspend fun toggle(key: String) {
            val isFav = key in _keys.value
            _keys.value = if (isFav) _keys.value - key else _keys.value + key
            try {
                if (isFav) {
                    api.delFavoriteForum(key)
                } else {
                    api.addFavoriteForum(key)
                }
                refresh()
            } catch (e: NgaApiException) {
                _keys.value = if (isFav) _keys.value + key else _keys.value - key
            }
        }
    }
