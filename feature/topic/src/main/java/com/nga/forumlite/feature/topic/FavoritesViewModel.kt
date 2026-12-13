package com.nga.forumlite.feature.topic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.model.NgaJson
import com.nga.forumlite.core.model.Subject
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.spec.SpecRegistry
import com.nga.forumlite.core.session.ActiveUidStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import javax.inject.Inject

/** 收藏夹条目（F8 list_folder；folder 为夹 id，"0" 即默认夹） */
data class FavorFolder(
    val name: String = "",
    val folder: String = "",
    val topicCount: String = "",
)

/**
 * 收藏页：收藏夹 Tab（F8 列表 + F9 新建 / F10 改名 / F11 删除）+
 * 主题收藏列表（F1，选中收藏夹内 F12 移动 / F13 移出 + F2/F3 收藏/取消）+
 * 收藏内搜索（F14，结果覆盖列表）。
 */
@HiltViewModel
class FavoritesViewModel
    @Inject
    constructor(
        private val api: NgaApiClient,
        private val activeUidStore: ActiveUidStore,
    ) : ViewModel() {
        /** 收藏夹列表（F8） */
        private val _folders = MutableStateFlow<List<FavorFolder>>(emptyList())
        val folders: StateFlow<List<FavorFolder>> = _folders.asStateFlow()

        /** 当前目录主题列表（F1；F14 搜索时被搜索结果覆盖） */
        private val _topics = MutableStateFlow<UiState<List<Subject>>>(UiState.loading())
        val topics: StateFlow<UiState<List<Subject>>> = _topics.asStateFlow()

        /** 当前选中收藏夹（"" = 全部收藏） */
        private val _currentFolder = MutableStateFlow("")
        val currentFolder: StateFlow<String> = _currentFolder.asStateFlow()

        /** 收藏内搜索关键词（非空表示处于 F14 搜索态） */
        private val _searchKeyword = MutableStateFlow("")
        val searchKeyword: StateFlow<String> = _searchKeyword.asStateFlow()

        /** 操作结果提示（新建/改名/删除/移动等） */
        private val _toast = MutableStateFlow<String?>(null)
        val toast: StateFlow<String?> = _toast.asStateFlow()

        private var uid: String = ""
        private var searchJob: Job? = null

        init {
            viewModelScope.launch {
                uid = activeUidStore.activeUid.first()
                if (uid.isBlank()) {
                    _topics.value = UiState.error("请先登录后再查看收藏")
                } else {
                    loadFolders()
                    loadTopics()
                }
            }
        }

        /** F8 收藏夹列表（不阻塞列表；失败仅提示） */
        fun loadFolders() {
            viewModelScope.launch {
                try {
                    val json = api.executeJson(SpecRegistry.favorFolders(uid))
                    _folders.value = parseFolders(json)
                } catch (e: NgaApiException) {
                    _toast.value = e.message ?: "收藏夹加载失败"
                }
            }
        }

        fun selectFolder(folder: String) {
            if (_currentFolder.value == folder) return
            _currentFolder.value = folder
            if (_searchKeyword.value.isBlank()) {
                loadTopics()
            } else {
                viewModelScope.launch { search(_searchKeyword.value) }
            }
        }

        /** F1 当前目录收藏列表（F14 搜索态下恢复 F1 覆盖） */
        fun loadTopics() {
            _searchKeyword.value = ""
            viewModelScope.launch {
                _topics.value = UiState.loading()
                try {
                    val json = api.executeJson(SpecRegistry.favorTopics(_currentFolder.value, uid))
                    _topics.value = UiState.data(parseSubjects(json))
                } catch (e: NgaApiException) {
                    _topics.value = UiState.error(e.message ?: "收藏加载失败")
                }
            }
        }

        /** 收藏内搜索（F14，防抖 300ms；结果覆盖列表） */
        fun onSearchChanged(keyword: String) {
            searchJob?.cancel()
            val key = keyword.trim()
            if (key.isBlank()) {
                _searchKeyword.value = ""
                loadTopics()
                return
            }
            _searchKeyword.value = key
            searchJob =
                viewModelScope.launch {
                    delay(300)
                    search(key)
                }
        }

        private suspend fun search(key: String) {
            _topics.value = UiState.loading()
            try {
                val json = api.executeJson(SpecRegistry.favorSearch(key))
                _topics.value = UiState.data(parseSubjects(json))
            } catch (e: NgaApiException) {
                _topics.value = UiState.error(e.message ?: "搜索失败")
            }
        }

        /** F9 新建收藏夹（成功后选中新夹） */
        fun createFolder(name: String) {
            val trimmed = name.trim()
            if (trimmed.isBlank()) return
            viewModelScope.launch {
                try {
                    api.executeJson(SpecRegistry.favorFolderNew(trimmed))
                    loadFolders()
                    _toast.value = "已创建收藏夹「$trimmed」"
                } catch (e: NgaApiException) {
                    _toast.value = e.message ?: "新建收藏夹失败"
                }
            }
        }

        /** F10 收藏夹改名 */
        fun renameFolder(
            folder: String,
            name: String,
        ) {
            val trimmed = name.trim()
            if (trimmed.isBlank()) return
            viewModelScope.launch {
                try {
                    api.executeJson(SpecRegistry.favorFolderModify(folder, trimmed))
                    loadFolders()
                    _toast.value = "已改名"
                } catch (e: NgaApiException) {
                    _toast.value = e.message ?: "改名失败"
                }
            }
        }

        /** F11 删除收藏夹（删到当前夹则回到全部） */
        fun deleteFolder(folder: String) {
            viewModelScope.launch {
                try {
                    api.executeJson(SpecRegistry.favorFolderDel(folder))
                    if (_currentFolder.value == folder) {
                        _currentFolder.value = ""
                    }
                    loadFolders()
                    loadTopics()
                    _toast.value = "已删除收藏夹"
                } catch (e: NgaApiException) {
                    _toast.value = e.message ?: "删除收藏夹失败"
                }
            }
        }

        /** F13 移出收藏夹（彻底取消收藏） */
        fun removeFromFavorites(tid: Long) {
            viewModelScope.launch {
                try {
                    api.executeJson(SpecRegistry.favorFolderDel(tid))
                    refreshAfterMutation()
                    _toast.value = "已移出收藏夹"
                } catch (e: NgaApiException) {
                    _toast.value = e.message ?: "移出失败"
                }
            }
        }

        /** F12 移动到指定收藏夹（源夹内时先 F12 再加入目标夹） */
        fun moveToFolder(
            tid: Long,
            targetFolder: String,
        ) {
            if (targetFolder == _currentFolder.value) return
            viewModelScope.launch {
                try {
                    api.executeJson(SpecRegistry.favorFolderAdd(tid, targetFolder))
                    if (_currentFolder.value.isNotBlank()) {
                        api.executeJson(SpecRegistry.favorFolderDel(tid))
                    }
                    refreshAfterMutation()
                    _toast.value = "已移动到收藏夹"
                } catch (e: NgaApiException) {
                    _toast.value = e.message ?: "移动失败"
                }
            }
        }

        /** F2/F3 收藏/取消（行内星标切换；当前列表即收藏列表 → 常态为取消） */
        fun toggleFavorite(tid: Long) {
            viewModelScope.launch {
                val favorited = (stateList()).any { it.tid == tid }
                try {
                    if (favorited) {
                        api.executeJson(SpecRegistry.favorDel(tid))
                        _toast.value = "已取消收藏"
                    } else {
                        api.executeJson(SpecRegistry.favorAdd(tid))
                        _toast.value = "已加入收藏"
                    }
                    refreshAfterMutation()
                } catch (e: NgaApiException) {
                    _toast.value = e.message ?: "收藏操作失败"
                }
            }
        }

        fun consumeToast() {
            _toast.value = null
        }

        private fun refreshAfterMutation() {
            loadFolders()
            if (_searchKeyword.value.isBlank()) {
                loadTopics()
            } else {
                val key = _searchKeyword.value
                _searchKeyword.value = ""
                onSearchChanged(key)
            }
        }

        private fun stateList(): List<Subject> = (_topics.value as? UiState.Data)?.value ?: emptyList()

        // ---------- 解析（服务端字段漂移容忍，NgaJson 规则） ----------

        private fun parseFolders(json: JsonElement): List<FavorFolder> {
            val arr =
                when (json) {
                    is JsonArray -> json
                    is JsonObject ->
                        json["folders"] as? JsonArray
                            ?: json["data"] as? JsonArray
                            ?: return emptyList()
                    else -> return emptyList()
                }
            return arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val name = obj.str("name")
                val folder = obj.str("folder").ifBlank { obj.str("id") }
                if (name.isBlank() && folder.isBlank()) {
                    null
                } else {
                    FavorFolder(
                        name = name,
                        folder = folder,
                        topicCount = obj.str("topic_count").ifBlank { obj.str("count") },
                    )
                }
            }
        }

        private fun parseSubjects(json: JsonElement): List<Subject> {
            val arr =
                when (json) {
                    is JsonArray -> json
                    is JsonObject ->
                        listOf("data", "__R", "list", "topics", "items")
                            .firstNotNullOfOrNull { json[it] as? JsonArray }
                            ?: return emptyList()
                    else -> return emptyList()
                }
            return arr.mapNotNull { el ->
                runCatching { NgaJson.decodeFromString(Subject.serializer(), el.toString()) }.getOrNull()
            }
        }

        private fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.content?.trim().orEmpty()
    }
