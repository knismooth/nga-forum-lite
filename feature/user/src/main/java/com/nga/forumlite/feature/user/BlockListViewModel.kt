package com.nga.forumlite.feature.user

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.model.UserInfoDataBean
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.spec.SpecRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 黑名单（界面规范 屏 20）：BL2 列表（分页）+ BL3 移除。
 */
@HiltViewModel
class BlockListViewModel
    @Inject
    constructor(
        private val api: NgaApiClient,
    ) : ViewModel() {
        private val _state = MutableStateFlow<UiState<List<UserInfoDataBean>>>(UiState.loading())
        val state: StateFlow<UiState<List<UserInfoDataBean>>> = _state.asStateFlow()

        private val _hasMore = MutableStateFlow(false)
        val hasMore: StateFlow<Boolean> = _hasMore.asStateFlow()

        /** 正在移除的 uid（按钮禁用态） */
        private val _removing = MutableStateFlow<String?>(null)
        val removing: StateFlow<String?> = _removing.asStateFlow()

        private var page = 1
        private var loadingMore = false

        init {
            loadFirstPage()
        }

        /** BL2 第一页 */
        fun loadFirstPage() {
            viewModelScope.launch {
                _state.value = UiState.loading()
                page = 1
                try {
                    val paged = api.executePaged(SpecRegistry.blockList(page), UserInfoDataBean.serializer())
                    _hasMore.value = paged.hasMore
                    _state.value = UiState.data(paged.items)
                } catch (e: NgaApiException) {
                    _state.value = UiState.error(e.message ?: "加载失败")
                }
            }
        }

        /** BL2 翻页 */
        fun loadMore() {
            val current = _state.value as? UiState.Data ?: return
            if (loadingMore || !_hasMore.value) return
            viewModelScope.launch {
                loadingMore = true
                try {
                    page++
                    val paged = api.executePaged(SpecRegistry.blockList(page), UserInfoDataBean.serializer())
                    _hasMore.value = paged.hasMore
                    _state.value = UiState.data(current.value + paged.items)
                } catch (e: NgaApiException) {
                    page--
                } finally {
                    loadingMore = false
                }
            }
        }

        /** BL3 取消拉黑：成功后本地移除（失败保留，可重试） */
        fun remove(uid: String) {
            if (_removing.value != null) return
            viewModelScope.launch {
                _removing.value = uid
                try {
                    api.executeJson(SpecRegistry.blockDel(uid))
                    val current = _state.value as? UiState.Data
                    if (current != null) {
                        _state.value = UiState.data(current.value.filter { it.uid != uid })
                    }
                } catch (e: NgaApiException) {
                    // 失败静默保留
                } finally {
                    _removing.value = null
                }
            }
        }
    }
