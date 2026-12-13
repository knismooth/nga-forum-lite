package com.nga.forumlite.feature.post

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.database.dao.HistoryDao
import com.nga.forumlite.core.database.entity.HistoryEntity
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.spec.SpecRegistry
import com.nga.forumlite.core.session.SessionManager
import com.nga.forumlite.feature.post.publish.PublishIntentStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 帖子详情（核心页）：楼层流（分页/pid 定位/opt 过滤）+ 阅读进度悬浮条 +
 * 楼层菜单骨架 + 浏览历史写入 + 只看楼主 + 倒序浏览。
 *
 * 只看楼主（curl 实测）：opt=2 + uid=楼主uid，签名值保持 [tid,"","","",""]（authorUid/authorName 槽位恒空，
 * 填实际值反而 code=5）；楼主 uid 优先取响应顶层 tauthorid。
 * 倒序浏览：楼层响应顶层 totalPage 为总页数——首屏拉第 1 页取元数据后改拉最后一页展示，继续上滑向前补页。
 */
@HiltViewModel
class TopicDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: PostRepository,
        private val historyDao: HistoryDao,
        private val api: NgaApiClient,
        private val publishIntentStore: PublishIntentStore,
        private val sessionManager: SessionManager,
    ) : ViewModel() {
        val tid: Long = savedStateHandle.get<Long>("tid") ?: 0L

        /** 当前登录 uid（楼层菜单"编辑"仅自己的楼层可见） */
        val myUid: String = sessionManager.uid()
        private val targetPid: Long = savedStateHandle.get<Long>("pid") ?: 0L

        private val _state = MutableStateFlow<UiState<PostPage>>(UiState.loading())
        val state: StateFlow<UiState<PostPage>> = _state.asStateFlow()

        /** 阅读进度悬浮条："上次看到第 N 楼"（界面规范） */
        private val _readPosition = MutableStateFlow<Long?>(null)
        val readPosition: StateFlow<Long?> = _readPosition.asStateFlow()

        /** 通知跳转定位：目标楼层高亮 2s（验收） */
        private val _highlightPid = MutableStateFlow<Long?>(null)
        val highlightPid: StateFlow<Long?> = _highlightPid.asStateFlow()

        /** 只看楼主（opt=2 + uid 过滤） */
        private val _authorOnly = MutableStateFlow(false)
        val authorOnly: StateFlow<Boolean> = _authorOnly.asStateFlow()

        /** 倒序浏览（末页优先，从后往前读） */
        private val _reverse = MutableStateFlow(false)
        val reverse: StateFlow<Boolean> = _reverse.asStateFlow()

        private var page = 1
        private var reverseNextPage = 0

        /** 倒序模式已加载页集合（下拉刷新新增页后跳过已加载页） */
        private val loadedPages = mutableSetOf<Int>()
        private var loadingMore = false

        /** 下拉刷新进行中（独立于 UiState.loading——刷新时保留列表不闪加载态，PullToRefreshBox 指示器依赖） */
        private val _refreshing = MutableStateFlow(false)
        val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()
        private val _hasMore = MutableStateFlow(true)

        /** 是否还有更多楼层（UI 据此控制底部加载指示器） */
        val hasMore: StateFlow<Boolean> = _hasMore.asStateFlow()
        private val posts = mutableListOf<com.nga.forumlite.core.model.Post>()
        private var authorUid: String = ""

        init {
            viewModelScope.launch {
                _readPosition.value = repository.readPosition(tid)
                loadFirstPage()
            }
        }

        fun loadFirstPage() {
            viewModelScope.launch {
                _state.value = UiState.loading()
                page = 1
                reverseNextPage = 0
                loadedPages.clear()
                _hasMore.value = true
                posts.clear()
                try {
                    // 倒序需要顶层 totalPage 元数据：绕过首页缓存（缓存路径无元数据）
                    val first =
                        repository
                            .postList(tid, 1, 0L, filterOpt(), filterUid(), bypassCache = _reverse.value)
                            .first()
                    posts += first.posts
                    authorUid =
                        first.authorId.ifBlank {
                            first.posts
                                .firstOrNull()
                                ?.author
                                ?.uid ?: ""
                        }
                    // 历史标题用响应顶层 tsubject（帖子内 subject 字段为空，此前历史全是空卡片）
                    recordHistory(first.subject.ifBlank { first.posts.firstOrNull()?.subject ?: "" })
                    val totalPage = first.totalPage
                    if (_reverse.value && totalPage != null && totalPage > 0) {
                        // 倒序：最后一页优先展示且页内楼层也倒序（最新楼层在最上，反馈"页内仍正序"修正）；
                        // 继续上滑按 totalPage-1, totalPage-2... 补页。
                        // 注意：第 1 页仅用于取元数据（内容未展示），不能标"已加载"——否则跳过已加载页
                        // 的逻辑会跳过它、永远拉不到最早楼层（反馈 48-20 楼后不再加载 19-0 楼）。
                        val last =
                            repository
                                .postList(tid, totalPage, 0L, filterOpt(), filterUid())
                                .first()
                        posts.clear()
                        posts += last.posts.reversed()
                        page = totalPage
                        loadedPages += totalPage
                        reverseNextPage = totalPage - 1
                        _hasMore.value = reverseNextPage > 0
                    } else if (!_reverse.value) {
                        // 普通模式：顶层 totalPage 为准（只看楼主过滤后 totalPage=1，直接无更多）
                        _hasMore.value = totalPage == null || page < totalPage
                    }
                    if (targetPid > 0 && !_reverse.value) {
                        _highlightPid.value = targetPid
                        kotlinx.coroutines.delay(2000)
                        _highlightPid.value = null
                    }
                    _state.value = UiState.data(PostPage(posts.toList()))
                } catch (e: Exception) {
                    _state.value = UiState.error(e.message ?: "加载失败")
                }
            }
        }

        fun loadMore() {
            // 守卫在协程内：主线程串行执行保证原子性（同一帧多次触发只跑一次）
            viewModelScope.launch {
                if (loadingMore || !_hasMore.value) return@launch
                loadingMore = true
                try {
                    val result =
                        if (_reverse.value) {
                            // 跳过已加载页（下拉刷新新增页后 reverseNextPage 会回退到已加载区间）
                            while (reverseNextPage > 0 && reverseNextPage in loadedPages) reverseNextPage--
                            if (reverseNextPage <= 0) {
                                _hasMore.value = false
                                return@launch
                            }
                            val r =
                                repository
                                    .postList(tid, reverseNextPage, 0L, filterOpt(), filterUid())
                                    .first()
                            loadedPages += reverseNextPage
                            reverseNextPage--
                            if (reverseNextPage <= 0) _hasMore.value = false
                            // 页内楼层同样倒序追加（展示顺序全局从新到旧）
                            r.copy(posts = r.posts.reversed())
                        } else {
                            page++
                            repository.postList(tid, page, 0L, filterOpt(), filterUid()).first()
                        }
                    if (result.posts.isEmpty()) {
                        _hasMore.value = false
                    } else {
                        val knownPids = posts.map { it.pid }.toSet()
                        val fresh = result.posts.filter { it.pid !in knownPids }
                        if (fresh.isEmpty()) {
                            // 服务端末页可能重复返回最后内容：无新增即停（修复加载圈一直转）
                            _hasMore.value = false
                        } else {
                            // 服务端翻页可能重叠，按 pid 去重防 LazyColumn key 冲突
                            posts += result.posts
                            val distinct = posts.distinctBy { it.pid }
                            posts.clear()
                            posts += distinct
                            if (!_reverse.value && result.totalPage != null) {
                                _hasMore.value = page < result.totalPage
                            }
                        }
                    }
                    _state.value = UiState.data(PostPage(posts.toList()))
                } catch (e: NgaApiException) {
                    if (!_reverse.value) page--
                } finally {
                    loadingMore = false
                }
            }
        }

        fun toggleAuthorOnly() {
            _authorOnly.value = !_authorOnly.value
            if (_authorOnly.value && authorUid.isBlank()) {
                // 从当前已加载楼层取楼主 uid（首楼），保证首屏就带过滤参数
                authorUid = posts.firstOrNull()?.author?.uid ?: ""
            }
            loadFirstPage()
        }

        fun toggleReverse() {
            _reverse.value = !_reverse.value
            loadFirstPage()
        }

        /**
         * 下拉刷新（保留列表、不切 Loading 态）：
         * 普通模式 = 重载第 1 页替换列表；倒序模式 = 拉取最新楼层（新增楼层插到列表最前）——
         * 重取第 1 页元数据得到最新 totalPage，再拉最新页并前置未见过的新楼层。
         */
        fun refresh() {
            if (_refreshing.value) return
            viewModelScope.launch {
                _refreshing.value = true
                try {
                    if (!_reverse.value) {
                        // 普通模式：绕过缓存重载第 1 页（缓存命中会导致刷新无可见变化）
                        val first =
                            repository
                                .postList(tid, 1, 0L, filterOpt(), filterUid(), bypassCache = true)
                                .first()
                        posts.clear()
                        posts += first.posts
                        page = 1
                        _hasMore.value = first.totalPage == null || 1 < first.totalPage
                        _state.value = UiState.data(PostPage(posts.toList()))
                        return@launch
                    }
                    if (loadingMore) return@launch
                    loadingMore = true
                    try {
                        val meta =
                            repository
                                .postList(tid, 1, 0L, filterOpt(), filterUid(), bypassCache = true)
                                .first()
                        val newTotal = meta.totalPage ?: page
                        val newest =
                            repository
                                .postList(tid, newTotal, 0L, filterOpt(), filterUid())
                                .first()
                        val knownPids = posts.map { it.pid }.toSet()
                        val fresh = newest.posts.reversed().filter { it.pid !in knownPids }
                        if (fresh.isNotEmpty()) {
                            posts.addAll(0, fresh) // 最新楼层置顶（页内倒序后 fresh 已是新→旧）
                        }
                        if (newTotal != page) {
                            page = newTotal
                            loadedPages += newTotal
                            reverseNextPage = newTotal - 1
                            _hasMore.value = true
                        }
                        _state.value = UiState.data(PostPage(posts.toList()))
                    } catch (e: NgaApiException) {
                        // 静默：下拉刷新失败保留现有内容
                    } finally {
                        loadingMore = false
                    }
                } catch (e: Exception) {
                    println("NgaApi: TopicDetail refresh error: ${e.message}")
                } finally {
                    _refreshing.value = false
                }
            }
        }

        /** 保存阅读进度（滚动经过的楼层，防抖由 UI 层控制） */
        fun saveReadPosition(pid: Long) {
            _readPosition.value = pid
            viewModelScope.launch {
                repository.saveReadPosition(tid, pid)
            }
        }

        // ---------- 楼层交互（赞踩/举报/只看此人/高亮） ----------

        /** 赞/踩（签名 [tid, pid, value]）：乐观更新，失败回滚 */
        fun recommend(
            pid: Long,
            value: Int,
        ) {
            val idx = posts.indexOfFirst { it.pid == pid }
            if (idx < 0) return
            val original = posts[idx]
            posts[idx] =
                if (value > 0) {
                    original.copy(voteGood = original.voteGood + 1)
                } else {
                    original.copy(voteBad = original.voteBad + 1)
                }
            _state.value = UiState.data(PostPage(posts.toList()))
            viewModelScope.launch {
                try {
                    api.executeJson(SpecRegistry.recommend(tid, pid, value, atPage = page))
                } catch (e: NgaApiException) {
                    // 失败回滚（赞踩可重复/风控提示由 toast 层处理）
                    println("NgaApi: recommend error: ${e.message}")
                    posts[idx] = original
                    _state.value = UiState.data(PostPage(posts.toList()))
                }
            }
        }

        /** 举报 */
        fun report(
            pid: Long,
            reason: String,
        ) {
            viewModelScope.launch {
                try {
                    api.executeJson(SpecRegistry.report(pid, tid, reason))
                } catch (e: NgaApiException) {
                    println("NgaApi: report error: ${e.message}")
                }
            }
        }

        /** 只看此人：以该楼作者过滤（opt=author_only + uid，与只看楼主同机制） */
        fun viewOnlyAuthor(uid: String) {
            if (uid.isBlank()) return
            _authorOnly.value = true
            authorUid = uid
            loadFirstPage()
        }

        /** 楼层高亮 2s（菜单"跳转到该楼"，验收） */
        fun highlightFloor(pid: Long) {
            viewModelScope.launch {
                _highlightPid.value = pid
                kotlinx.coroutines.delay(2000)
                _highlightPid.value = null
            }
        }

        /** 菜单"引用/回复该楼"：把目标楼层交给发帖页（标准格式 BBCode 引用块预填） */
        fun preparePublish(post: com.nga.forumlite.core.model.Post) {
            publishIntentStore.attach(post)
        }

        /** 只看楼主：opt 为 action 字符串 "author_only"（数字位掩码 2 只返回主楼） */
        private fun filterOpt(): String = if (_authorOnly.value) "author_only" else ""

        private fun filterUid(): String = if (_authorOnly.value) authorUid else ""

        private suspend fun recordHistory(title: String) {
            // 同帖重复浏览只保留最新一条（先删后插；反馈重复点击出现多条空卡片）
            historyDao.delete("topic", tid.toString())
            historyDao.upsert(
                HistoryEntity(
                    type = "topic",
                    refId = tid.toString(),
                    title = title,
                    ts = System.currentTimeMillis(),
                ),
            )
            historyDao.trimToLimit()
        }
    }
