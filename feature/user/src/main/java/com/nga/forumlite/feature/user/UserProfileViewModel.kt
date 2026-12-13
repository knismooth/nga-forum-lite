package com.nga.forumlite.feature.user

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.model.NgaJson
import com.nga.forumlite.core.model.Post
import com.nga.forumlite.core.model.Subject
import com.nga.forumlite.core.model.UserInfoDataBean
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import javax.inject.Inject

/**
 * 用户主页（界面规范 屏 8）：资料 Tab（U1）+ 主题 Tab（U3）+ 回复 Tab（U4）。
 * 编辑签名（仅本人）：U6 读取现有签名 → 编辑框 → U5 updateUserInfo("signature", value) 提交。
 */
@HiltViewModel
class UserProfileViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val api: NgaApiClient,
        private val sessionManager: SessionManager,
    ) : ViewModel() {
        val uid: String =
            savedStateHandle.get<String>("uid")
                ?: savedStateHandle.get<Long>("uid")?.toString()
                ?: ""

        /** 本人主页才展示编辑签名入口 */
        val isSelf: StateFlow<Boolean> =
            sessionManager.state
                .map { s -> uid.isNotBlank() && (s as? SessionState.LoggedIn)?.account?.uid == uid }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

        private val _state = MutableStateFlow<UiState<UserProfileData>>(UiState.loading())
        val state: StateFlow<UiState<UserProfileData>> = _state.asStateFlow()

        private val _saveError = MutableStateFlow<String?>(null)
        val saveError: StateFlow<String?> = _saveError.asStateFlow()

        private val _saving = MutableStateFlow(false)
        val saving: StateFlow<Boolean> = _saving.asStateFlow()

        private var subjectPage = 1
        private var subjectHasMore = true
        private var replyPage = 1
        private var replyHasMore = true
        private var loadingMore = false

        init {
            if (uid.isBlank()) {
                _state.value = UiState.error("缺少用户 uid")
            } else {
                loadProfile()
            }
        }

        /** 全量加载：U1 资料 + U3 主题第一页 + U4 回复第一页 */
        fun loadProfile() {
            if (uid.isBlank()) return
            viewModelScope.launch {
                _state.value = UiState.loading()
                subjectPage = 1
                replyPage = 1
                subjectHasMore = true
                replyHasMore = true
                try {
                    val user =
                        decodeUserInfo(api.executeJson(SpecRegistry.userDetail(uid)))
                            ?: UserInfoDataBean(uid = uid)
                    val subjects = api.executePaged(SpecRegistry.userSubjects(uid, 1), Subject.serializer())
                    val replys = api.executePaged(SpecRegistry.userReplys(uid, 1), Post.serializer())
                    subjectHasMore = subjects.hasMore
                    replyHasMore = replys.hasMore
                    _state.value = UiState.data(UserProfileData(user, subjects.items, replys.items))
                } catch (e: NgaApiException) {
                    _state.value = UiState.error(e.message ?: "加载失败")
                }
            }
        }

        /** U3 主题翻页 */
        fun loadMoreSubjects() {
            val current = _state.value as? UiState.Data ?: return
            if (loadingMore || !subjectHasMore) return
            viewModelScope.launch {
                loadingMore = true
                try {
                    subjectPage++
                    val paged = api.executePaged(SpecRegistry.userSubjects(uid, subjectPage), Subject.serializer())
                    subjectHasMore = paged.hasMore
                    _state.value = UiState.data(current.value.copy(subjects = current.value.subjects + paged.items))
                } catch (e: NgaApiException) {
                    subjectPage--
                } finally {
                    loadingMore = false
                }
            }
        }

        /** U4 回复翻页 */
        fun loadMoreReplys() {
            val current = _state.value as? UiState.Data ?: return
            if (loadingMore || !replyHasMore) return
            viewModelScope.launch {
                loadingMore = true
                try {
                    replyPage++
                    val paged = api.executePaged(SpecRegistry.userReplys(uid, replyPage), Post.serializer())
                    replyHasMore = paged.hasMore
                    _state.value = UiState.data(current.value.copy(replys = current.value.replys + paged.items))
                } catch (e: NgaApiException) {
                    replyPage--
                } finally {
                    loadingMore = false
                }
            }
        }

        /** U6 读取现有签名（编辑框预填） */
        fun fetchSignature(onResult: (String) -> Unit) {
            if (uid.isBlank()) return
            viewModelScope.launch {
                val text =
                    runCatching { api.executeJson(SpecRegistry.editSignature(uid)).asPlainText() }
                        .getOrDefault("")
                onResult(text)
            }
        }

        /** U5 updateUserInfo("signature", value) 提交，成功后刷新本地资料卡 */
        fun updateSignature(
            value: String,
            onDone: () -> Unit = {},
        ) {
            val text = value.trim()
            if (uid.isBlank() || text.isEmpty()) return
            viewModelScope.launch {
                _saving.value = true
                _saveError.value = null
                try {
                    api.executeJson(SpecRegistry.updateUserInfo("signature", text))
                    refreshUser()
                    onDone()
                } catch (e: NgaApiException) {
                    _saveError.value = e.message ?: "保存失败"
                } finally {
                    _saving.value = false
                }
            }
        }

        private suspend fun refreshUser() {
            val current = _state.value as? UiState.Data ?: return
            val user =
                runCatching {
                    decodeUserInfo(api.executeJson(SpecRegistry.userDetail(uid)))
                }.getOrNull()
            if (user != null) {
                _state.value = UiState.data(current.value.copy(user = user))
            }
        }

        /** U1 result 兼容解析：直接用户对象 / {"0": {...}} / uid 键对象 / 数组首元素 */
        private fun decodeUserInfo(json: JsonElement): UserInfoDataBean? {
            val element: JsonElement? =
                when {
                    json is JsonObject && json.containsKey("uid") -> json
                    json is JsonObject -> json["0"] ?: json.values.firstOrNull()
                    json is JsonArray -> json.firstOrNull()
                    else -> json
                } ?: return null
            return runCatching {
                NgaJson.decodeFromString(UserInfoDataBean.serializer(), element.toString())
            }.getOrNull()
        }
    }

/** 用户主页数据（三 Tab 共用一份 UiState） */
data class UserProfileData(
    val user: UserInfoDataBean,
    val subjects: List<Subject>,
    val replys: List<Post>,
)
