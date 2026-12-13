package com.nga.forumlite.feature.topic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.database.dao.HistoryDao
import com.nga.forumlite.core.database.entity.HistoryEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 浏览历史：最近 200 条（DAO 侧 LRU），支持单条删除与清空（本地态，架构说明） */
@HiltViewModel
class HistoryViewModel
    @Inject
    constructor(
        private val historyDao: HistoryDao,
    ) : ViewModel() {
        /** 浏览历史（ts 倒序），分组由 UI 层用 HistoryGrouper 完成 */
        val history: StateFlow<List<HistoryEntity>> =
            historyDao
                .recent(limit = 200)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        /** 删除单条（type + refId 定位） */
        fun delete(entity: HistoryEntity) {
            viewModelScope.launch { historyDao.delete(entity.type, entity.refId) }
        }

        /** 清空全部浏览历史（设置页数据组共用同一动作） */
        fun clear() {
            viewModelScope.launch { historyDao.clear() }
        }
    }
