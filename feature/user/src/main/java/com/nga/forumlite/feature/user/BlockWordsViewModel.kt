package com.nga.forumlite.feature.user

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.database.dao.BlockWordDao
import com.nga.forumlite.core.database.entity.BlockWordEntity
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
 * 屏蔽词（界面规范 屏 21）：BL4 拉取解析 → 本地编辑增删 → 本地镜像
 * （blockWordDao，主题列表屏蔽词折叠共用）→ BL5 云同步保存。
 */
@HiltViewModel
class BlockWordsViewModel
    @Inject
    constructor(
        private val api: NgaApiClient,
        private val blockWordDao: BlockWordDao,
    ) : ViewModel() {
        /** 当前词列表（本地镜像 + 云拉取覆盖） */
        private val _words = MutableStateFlow<List<String>>(emptyList())
        val words: StateFlow<List<String>> = _words.asStateFlow()

        private val _syncing = MutableStateFlow(false)
        val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

        /** 操作反馈（拉取失败/同步结果） */
        private val _notice = MutableStateFlow<String?>(null)
        val notice: StateFlow<String?> = _notice.asStateFlow()

        private var loaded = false

        init {
            load()
        }

        /** 先读本地镜像（离线可用），再 BL4 云拉取覆盖并镜像 */
        fun load() {
            viewModelScope.launch {
                if (!loaded) {
                    _words.value = blockWordDao.allSnapshot()
                }
                loaded = true
                try {
                    val data = api.executeJson(SpecRegistry.blockWords()).asPlainText()
                    val parsed = BlockWordFormat.parse(data)
                    _words.value = parsed
                    mirrorLocal(parsed)
                } catch (e: NgaApiException) {
                    _notice.value = (e.message ?: "屏蔽词拉取失败") + "，当前为本地数据"
                }
            }
        }

        /** 添加词条（本地态，云同步时一并提交） */
        fun addWord(word: String) {
            val w = word.trim()
            if (w.isBlank()) return
            val updated = _words.value.toMutableList().apply { if (!contains(w)) add(w) }
            applyLocal(updated)
        }

        /** 删除词条（本地态） */
        fun removeWord(word: String) {
            applyLocal(_words.value.filter { it != word })
        }

        /** BL5 云同步：当前列表重新拼回 data 格式提交 */
        fun saveToCloud(onDone: () -> Unit = {}) {
            viewModelScope.launch {
                _syncing.value = true
                try {
                    val data = BlockWordFormat.serialize(_words.value)
                    println("NgaApi: blockWordsSave data=${data.replace("\n", "\\n").replace("\t", "\\t")}")
                    api.executeJson(SpecRegistry.blockWordsSave(data))
                    mirrorLocal(_words.value)
                    _notice.value = "已同步到云端"
                    onDone()
                } catch (e: NgaApiException) {
                    _notice.value = e.message ?: "同步失败"
                } finally {
                    _syncing.value = false
                }
            }
        }

        private fun applyLocal(words: List<String>) {
            _words.value = words
            viewModelScope.launch { mirrorLocal(words) }
        }

        /** 本地镜像全量重写（upsert + 清理不在列表中的旧词） */
        private suspend fun mirrorLocal(words: List<String>) {
            val now = System.currentTimeMillis()
            blockWordDao.upsertAll(words.map { BlockWordEntity(word = it, ts = now) })
            if (words.isNotEmpty()) {
                blockWordDao.deleteExcept(words)
            } else {
                blockWordDao.clear()
            }
        }
    }
