package com.nga.forumlite.feature.message

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.database.dao.DialogueCacheDao
import com.nga.forumlite.core.database.dao.NotificationCacheDao
import com.nga.forumlite.core.database.entity.DialogueCacheEntity
import com.nga.forumlite.core.database.entity.NotificationCacheEntity
import com.nga.forumlite.core.model.NgaJson
import com.nga.forumlite.core.model.NotificationListResult
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.spec.SpecRegistry
import com.nga.forumlite.core.session.SessionManager
import com.nga.forumlite.core.session.SessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 消息中心（私信会话列表 + 系统通知列表）：
 * 网络拉取 → 本地镜像 upsert（增量）；未读 = 私信未读 + 新系统通知（Tab 角标数据源，与通知共用）。
 */
@HiltViewModel
class MessageViewModel
    @Inject
    constructor(
        private val api: NgaApiClient,
        private val dialogueCacheDao: DialogueCacheDao,
        private val notificationCacheDao: NotificationCacheDao,
        sessionManager: SessionManager,
    ) : ViewModel() {
        private val _state = MutableStateFlow<UiState<Unit>>(UiState.loading())
        val state: StateFlow<UiState<Unit>> = _state.asStateFlow()

        /** 私信会话镜像 */
        val dialogues: StateFlow<List<DialogueCacheEntity>> =
            dialogueCacheDao
                .all()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        /** 系统通知镜像（时间倒序） */
        val notifications: StateFlow<List<NotificationCacheEntity>> =
            notificationCacheDao
                .all()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        /**
         * 未读总数（99+ 封顶由 UI 层处理）：通知镜像未读为唯一数据源——
         * 私信未读由私信类通知（type 10/11）承载，其余为系统通知未读（避免与会话未读重复计数）。
         */
        val unreadTotal: StateFlow<Int> =
            notificationCacheDao
                .unreadCount()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

        init {
            // 登录/切号成功后自动重拉（反馈：切换账号后消息界面仍是上一个账号的内容）
            viewModelScope.launch {
                sessionManager.state
                    .filterIsInstance<SessionState.LoggedIn>()
                    .map { it.account.uid }
                    .distinctUntilChanged()
                    .drop(1) // 首次进入已有 init refresh
                    .collect { refresh() }
            }
            refresh()
        }

        /** 全量刷新（进入消息中心 + 轮询共用；增量去重由本地镜像 upsert 幂等保证） */
        fun refresh() {
            viewModelScope.launch {
                _state.value = UiState.loading()
                try {
                    // 私信会话列表（对账：服务端已删除的会话清除本地镜像，避免点击 code=23）
                    val (dialogueItems, hasMore) = fetchDialogues(api)
                    dialogueCacheDao.upsertAll(dialogueItems.map { it.toCacheEntity() })
                    if (!hasMore) dialogueCacheDao.deleteExcept(dialogueItems.map { it.did })
                    // 系统通知（增量 time_limit 由调用方传入；此处全量刷新）
                    // 通知响应 result 为对象 {reply,msg,sys}（非数组）——executeJson 直接解
                    val notifyJson = api.executeJson(SpecRegistry.notificationList())
                    val notify = NgaJson.decodeFromString(NotificationListResult.serializer(), notifyJson.toString())
                    // 服务器不返回 hasRead：已读为本地状态，全量刷新时保留镜像中已有记录的已读标记（按合成键匹配）
                    val prevReadByKey = notificationCacheDao.all().first().associate { it.key to it.read }
                    notificationCacheDao.upsertAll(
                        notify.all().map { n ->
                            val key = "${n.type}:${n.aboutId}:${n.time}"
                            n.toCacheEntity(prevReadByKey[key] ?: n.read)
                        },
                    )
                    // 会话未读态与通知镜像联动（私信未读的唯一信号源）
                    dialogueCacheDao.syncDialogueUnread()
                    _state.value = UiState.data(Unit)
                } catch (e: NgaApiException) {
                    _state.value = UiState.error(e.message ?: "加载失败")
                }
            }
        }

        /** 标记通知全部已读（本地态，架构说明） */
        fun markAllNotificationsRead() {
            viewModelScope.launch {
                notificationCacheDao.markAllRead()
            }
        }

        /** 单条通知标记已读（本地态，点击联动） */
        fun markNotificationRead(key: String) {
            viewModelScope.launch {
                notificationCacheDao.markRead(key)
            }
        }

        /** 删除单条通知（本地态） */
        fun deleteNotification(key: String) {
            viewModelScope.launch {
                notificationCacheDao.delete(key)
            }
        }
    }
