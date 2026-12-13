package com.nga.forumlite.feature.board

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.model.Category
import com.nga.forumlite.core.session.ForumFavoritesStore
import com.nga.forumlite.core.session.SessionManager
import com.nga.forumlite.core.session.SessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 版块页：分类 Tab + 版块树（B1）+ 收藏星标（F4/F5/F6）+ 离线缓存 */
@HiltViewModel
class BoardViewModel
    @Inject
    constructor(
        private val repository: BoardRepository,
        private val favoritesStore: ForumFavoritesStore,
        sessionManager: SessionManager,
    ) : ViewModel() {
        private val _state = MutableStateFlow<UiState<BoardTree>>(UiState.loading())
        val state: StateFlow<UiState<BoardTree>> = _state.asStateFlow()

        private val _selectedCategory = MutableStateFlow<String?>(null)
        val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

        /** 已收藏版块条目（收藏 Tab 数据源——含子版面，B1 树中不存在子版面条目；全局 Store 共享，跨页即时同步） */
        val favoriteForums: StateFlow<List<com.nga.forumlite.core.network.FavoriteForum>> = favoritesStore.forums

        /** 已收藏版块 key 集合（树内星标判定用；全局 Store 共享） */
        val favoriteFids: StateFlow<Set<String>> = favoritesStore.keys

        init {
            load()
            viewModelScope.launch { favoritesStore.refresh() }
            // 首次登录场景：VM 在登录前创建时收藏拉取无会话（空），登录后自动重拉
            // （反馈：全新安装首次登录后收藏 Tab 空、星标缺失，重启才恢复）
            viewModelScope.launch {
                sessionManager.state
                    .filterIsInstance<SessionState.LoggedIn>()
                    .map { it.account.uid }
                    .distinctUntilChanged()
                    .collect { favoritesStore.refresh() }
            }
        }

        fun load() {
            viewModelScope.launch {
                _state.value = UiState.loading()
                try {
                    repository.boardTree().collect { tree ->
                        _state.value = UiState.data(tree)
                        if (_selectedCategory.value == null) {
                            _selectedCategory.value = tree.categories.firstOrNull()?.categoryId
                        }
                    }
                } catch (e: Exception) {
                    _state.value = UiState.error(e.message ?: "加载失败")
                }
            }
        }

        /** 星标切换（F5/F6；全局 Store 统一处理，跨页即时同步） */
        fun toggleFavorite(fid: String) {
            viewModelScope.launch {
                favoritesStore.toggle(fid)
            }
        }

        fun selectCategory(category: Category?) {
            _selectedCategory.value = category?.categoryId
        }
    }
