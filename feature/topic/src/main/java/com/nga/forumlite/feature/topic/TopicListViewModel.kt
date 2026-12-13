package com.nga.forumlite.feature.topic

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.database.dao.BlockWordDao
import com.nga.forumlite.core.database.dao.HistoryDao
import com.nga.forumlite.core.model.Subject
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.session.ForumFavoritesStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 主题列表排序（B4：最新回复/发帖时间） */
enum class SortMode(
    val orderBy: String?,
) {
    DEFAULT(null),
    LAST_POST_DESC("lastpostdesc"),
    POST_DATE_DESC("postdatedesc"),
}

/** 列表页 Tab：全部 / 置顶 / 热帖 / 子版面 */
enum class TopicTab { ALL, TOPPED, HOT, SUBFORUM }

/**
 * 主题列表：主题流（B3/B4 排序）+ 置顶/热帖 Tab（B5/B6）+ 已读置灰 + 屏蔽词折叠 + 分页。
 */
@HiltViewModel
class TopicListViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: TopicRepository,
        private val favoritesStore: ForumFavoritesStore,
        private val historyDao: HistoryDao,
        private val blockWordDao: BlockWordDao,
    ) : ViewModel() {
        val fid: String = savedStateHandle.get<String>("fid") ?: ""
        private val stid: String = savedStateHandle.get<String>("stid") ?: ""

        private val _state = MutableStateFlow<UiState<TopicListData>>(UiState.loading())
        val state: StateFlow<UiState<TopicListData>> = _state.asStateFlow()

        private val _sortMode = MutableStateFlow(SortMode.LAST_POST_DESC) // 默认"最新回复"亮起
        val sortMode: StateFlow<SortMode> = _sortMode.asStateFlow()

        private val _tab = MutableStateFlow(TopicTab.ALL)
        val tab: StateFlow<TopicTab> = _tab.asStateFlow()

        /** 已收藏版块/子版面 key 集合（全局 Store 共享——版块页与子版面星标跨页即时同步） */
        val favoriteFids: StateFlow<Set<String>> = favoritesStore.keys

        /** 下拉刷新进行中（独立于 UiState.loading——刷新时保留列表不闪加载态） */
        private val _refreshing = MutableStateFlow(false)
        val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

        private var page = 1
        private var loadingMore = false
        private var hasMore = true
        private val items = mutableListOf<Subject>()
        private val readTids = mutableSetOf<Long>()
        private var blockWords: List<String> = emptyList()

        /** 子版面列表（B3 响应 subForum，仅主版面列表携带；子版面 Tab 数据源） */
        private var subForums: List<com.nga.forumlite.core.model.SubForum> = emptyList()

        init {
            viewModelScope.launch {
                readTids +=
                    historyDao
                        .recent()
                        .first()
                        .filter { it.type == "topic" }
                        .mapNotNull { it.refId.toLongOrNull() }
                blockWords = blockWordDao.allSnapshot()
            }
            loadFirstPage()
            viewModelScope.launch { favoritesStore.refresh() }
        }

        /**
         * 下拉刷新：保留当前列表（不切 Loading 态），**绕过缓存**直接请求服务器
         * （此前缓存命中导致内容不变、观感"没反应"）；
         * SUBFORUM Tab 重拉主版面数据刷新子版面；其余 Tab 重载第 1 页替换列表。
         */
        fun refresh() {
            if (_refreshing.value) return
            viewModelScope.launch {
                _refreshing.value = true
                try {
                    if (_tab.value == TopicTab.SUBFORUM) {
                        runCatching {
                            subForums =
                                repository
                                    .topicList(fid, "", 1, _sortMode.value.orderBy, bypassCache = true)
                                    .first()
                                    .subForums
                        }
                        _state.value = UiState.data(buildData())
                    } else {
                        val list = fetch(1, bypassCache = true)
                        page = 1
                        hasMore = true
                        items.clear()
                        items += list
                        _state.value = UiState.data(buildData())
                    }
                } catch (e: Exception) {
                    println("NgaApi: TopicList refresh error: ${e.message}")
                } finally {
                    _refreshing.value = false
                }
            }
        }

        /** 子版面/版块星标切换（F5/F6，全局 Store 统一处理） */
        fun toggleFavorite(fid: String) {
            viewModelScope.launch {
                favoritesStore.toggle(fid)
            }
        }

        fun loadFirstPage() {
            viewModelScope.launch {
                _state.value = UiState.loading()
                page = 1
                hasMore = true
                items.clear()
                try {
                    val list = fetch(page)
                    items += list
                    _state.value = UiState.data(buildData())
                } catch (e: Exception) {
                    _state.value = UiState.error(e.message ?: "加载失败")
                }
            }
        }

        fun loadMore() {
            // 守卫在协程内：主线程串行执行保证原子性（同一帧多次触发只跑一次）
            viewModelScope.launch {
                if (loadingMore || !hasMore || _tab.value == TopicTab.SUBFORUM) return@launch
                loadingMore = true
                try {
                    page++
                    val list = fetch(page)
                    if (list.isEmpty()) {
                        hasMore = false
                    } else {
                        // 服务端翻页可能重叠（新帖插入），按 tid 去重防 LazyColumn key 冲突
                        val before = items.size
                        items += list
                        val distinct = items.distinctBy { it.tid }
                        items.clear()
                        items += distinct
                        if (distinct.size == before) {
                            // 无新增即到底（短列表/末页重复返回场景——否则 footer 永远转圈，反馈）
                            hasMore = false
                        }
                    }
                    _state.value = UiState.data(buildData())
                } catch (e: NgaApiException) {
                    page-- // 回退页码，允许重试
                } finally {
                    loadingMore = false
                }
            }
        }

        fun setSort(mode: SortMode) {
            if (_sortMode.value == mode) return
            _sortMode.value = mode
            loadFirstPage()
        }

        fun setTab(tab: TopicTab) {
            if (_tab.value == tab) return
            _tab.value = tab
            loadFirstPage()
        }

        private suspend fun fetch(
            page: Int,
            bypassCache: Boolean = false,
        ): List<Subject> =
            when (_tab.value) {
                TopicTab.ALL -> {
                    val fetch =
                        repository
                            .topicList(fid, stid, page, _sortMode.value.orderBy, bypassCache = bypassCache)
                            .first()
                    subForums = fetch.subForums
                    fetch.subjects
                }
                TopicTab.TOPPED -> repository.toppedTopics(fid, page).first()
                TopicTab.HOT -> repository.hotTopics(fid, 7, page).first()
                TopicTab.SUBFORUM -> emptyList() // 无网络请求，直接渲染 subForums
            }

        /** 屏蔽词折叠：命中词的主题标题折叠为"已屏蔽内容"（客户端过滤） */
        private fun buildData(): TopicListData {
            val blocked = blockWords.filter { it.isNotBlank() }
            val mapped =
                items.map { subject ->
                    val hit = blocked.firstOrNull { word -> subject.subject.contains(word) }
                    if (hit != null) subject.copy(subject = BLOCKED_PLACEHOLDER) else subject
                }
            return TopicListData(mapped, hasMore, readTids.toSet(), subForums, _tab.value)
        }

        /** 进入主题后标记已读（置灰） */
        fun markRead(tid: Long) {
            readTids += tid
            _state.value = (state.value as? UiState.Data)?.let { UiState.data(buildData()) } ?: _state.value
        }

        companion object {
            const val BLOCKED_PLACEHOLDER = "已屏蔽内容，点击展开"
        }
    }

data class TopicListData(
    val subjects: List<Subject>,
    val hasMore: Boolean,
    val readTids: Set<Long>,
    val subForums: List<com.nga.forumlite.core.model.SubForum> = emptyList(),
    val tab: TopicTab = TopicTab.ALL,
)
