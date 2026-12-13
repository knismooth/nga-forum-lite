package com.nga.forumlite.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.database.dao.SearchHistoryDao
import com.nga.forumlite.core.database.entity.SearchHistoryEntity
import com.nga.forumlite.core.model.ForumSearchItem
import com.nga.forumlite.core.model.SearchRecommend
import com.nga.forumlite.core.model.Subject
import com.nga.forumlite.core.model.UserSearchItem
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.spec.SpecRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 搜索 Tab（B7 主题 / B8 版块 / U2 用户） */
enum class SearchTab { TOPIC, FORUM, USER }

data class SearchResultData(
    val topics: List<Subject> = emptyList(),
    val forums: List<ForumSearchItem> = emptyList(),
    val users: List<UserSearchItem> = emptyList(),
)

/**
 * 搜索：联想词（B9 实时）+ 三 Tab 结果（B7/B8/U2）+ 历史（去重、点击加权排序、清空）。
 */
@HiltViewModel
class SearchViewModel
    @Inject
    constructor(
        private val api: NgaApiClient,
        private val searchHistoryDao: SearchHistoryDao,
    ) : ViewModel() {
        private val _state = MutableStateFlow<UiState<SearchResultData>>(UiState.loading())
        val state: StateFlow<UiState<SearchResultData>> = _state.asStateFlow()

        private val _suggestions = MutableStateFlow<List<String>>(emptyList())
        val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

        private val _tab = MutableStateFlow(SearchTab.TOPIC)
        val tab: StateFlow<SearchTab> = _tab.asStateFlow()

        private val _keyword = MutableStateFlow("")
        val keyword: StateFlow<String> = _keyword.asStateFlow()

        /** 搜索历史（点击加权排序） */
        val history: StateFlow<List<String>> =
            searchHistoryDao
                .recent(limit = 50)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
                .let { flow ->
                    MutableStateFlow(listOf<String>()).also { out ->
                        viewModelScope.launch {
                            flow.collect { out.value = it.map { h -> h.keyword } }
                        }
                    }
                }

        private var suggestJob: Job? = null

        fun onKeywordChanged(keyword: String) {
            _keyword.value = keyword
            // 联想实时出词（防抖 300ms）
            suggestJob?.cancel()
            suggestJob =
                viewModelScope.launch {
                    delay(300)
                    if (keyword.isNotBlank()) {
                        try {
                            val json = api.executeJson(SpecRegistry.searchSuggest(keyword))
                            val recom =
                                runCatching {
                                    kotlinx.serialization.json.Json
                                        .decodeFromString(
                                            SearchRecommend.serializer(),
                                            "{\"recom_list\":$json}",
                                        ).words()
                                }.getOrDefault(emptyList())
                            _suggestions.value = recom
                        } catch (e: NgaApiException) {
                            _suggestions.value = emptyList()
                        }
                    } else {
                        _suggestions.value = emptyList()
                    }
                }
        }

        fun search(keyword: String) {
            val key = keyword.trim()
            if (key.isBlank()) return
            _keyword.value = key
            viewModelScope.launch {
                // 历史写入 + 加权
                searchHistoryDao.upsert(SearchHistoryEntity(keyword = key, ts = System.currentTimeMillis(), count = 1))
                searchHistoryDao.bump(key, System.currentTimeMillis())

                _state.value = UiState.loading()
                try {
                    when (_tab.value) {
                        SearchTab.TOPIC -> {
                            val paged = api.executePaged(SpecRegistry.searchTopics(key), Subject.serializer())
                            _state.value = UiState.data(SearchResultData(topics = paged.items))
                        }
                        SearchTab.FORUM -> {
                            val paged = api.executePaged(SpecRegistry.searchForums(key), ForumSearchItem.serializer())
                            _state.value = UiState.data(SearchResultData(forums = paged.items))
                        }
                        SearchTab.USER -> {
                            val paged = api.executePaged(SpecRegistry.userByName(key), UserSearchItem.serializer())
                            _state.value = UiState.data(SearchResultData(users = paged.items))
                        }
                    }
                } catch (e: NgaApiException) {
                    _state.value = UiState.error(e.message ?: "搜索失败")
                }
            }
        }

        fun setTab(tab: SearchTab) {
            if (_tab.value == tab) return
            _tab.value = tab
            if (_keyword.value.isNotBlank()) search(_keyword.value)
        }

        fun clearHistory() {
            viewModelScope.launch {
                searchHistoryDao.clear()
            }
        }
    }
