package com.nga.forumlite.feature.message

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.database.dao.DialogueCacheDao
import com.nga.forumlite.core.database.dao.NotificationCacheDao
import com.nga.forumlite.core.model.MessageDetail
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.spec.SpecRegistry
import com.nga.forumlite.core.session.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 会话详情：气泡流（分页，**只读**——已去掉私信回复/发送）+ 进会话自动已读。
 */
@HiltViewModel
class ConversationViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val api: NgaApiClient,
        private val sessionManager: SessionManager,
        private val dialogueCacheDao: DialogueCacheDao,
        private val notificationCacheDao: NotificationCacheDao,
    ) : ViewModel() {
        val did: Long = savedStateHandle.get<Long>("did") ?: 0L

        private val _state = MutableStateFlow<UiState<List<MessageDetail>>>(UiState.loading())
        val state: StateFlow<UiState<List<MessageDetail>>> = _state.asStateFlow()

        private val messages = mutableListOf<MessageDetail>()
        private var page = 1
        private var hasMore = true

        init {
            viewModelScope.launch {
                loadFirstPage()
                // 进会话自动已读（本地镜像联动——角标/列表加粗立即清除）
                markRead()
            }
        }

        fun loadFirstPage() {
            viewModelScope.launch {
                _state.value = UiState.loading()
                page = 1
                hasMore = true
                messages.clear()
                try {
                    val list = api.executePaged(SpecRegistry.messageDetail(did, page), MessageDetail.serializer()).items
                    messages += list
                    _state.value = UiState.data(messages.toList())
                } catch (e: NgaApiException) {
                    if ((e as? NgaApiException.ApiError)?.code == 23) {
                        // 对方删除私信 → 服务端详情返回"帖子不存在"；清除本地镜像并给出明确提示
                        dialogueCacheDao.delete(did)
                        notificationCacheDao.markReadByAboutId(did.toString())
                        dialogueCacheDao.syncDialogueUnread()
                        _state.value = UiState.error("会话不存在或已被对方删除")
                    } else {
                        _state.value = UiState.error(e.message ?: "加载失败")
                    }
                }
            }
        }

        fun loadMore() {
            viewModelScope.launch {
                try {
                    page++
                    val list = api.executePaged(SpecRegistry.messageDetail(did, page), MessageDetail.serializer()).items
                    if (list.isEmpty()) {
                        hasMore = false
                    } else {
                        messages += list
                    }
                    _state.value = UiState.data(messages.toList())
                } catch (e: NgaApiException) {
                    if ((e as? NgaApiException.ApiError)?.code == 23) {
                        hasMore = false
                    } else {
                        page--
                    }
                }
            }
        }

        /** 标记已读（leave 传自己 uid + did + 当前登录 uid）；本地镜像联动清除未读 */
        private suspend fun markRead() {
            runCatching {
                api.executeJson(SpecRegistry.messageLeave(did, sessionManager.uid()))
            }
            // 私信类通知（type 10/11，about_id=did）标已读 → 会话加粗与 Tab 角标立即清除
            notificationCacheDao.markReadByAboutId(did.toString())
            dialogueCacheDao.markDialogueRead(did)
            dialogueCacheDao.syncDialogueUnread()
        }
    }
