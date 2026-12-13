package com.nga.forumlite.feature.user

import androidx.lifecycle.ViewModel
import com.nga.forumlite.core.session.SessionManager
import com.nga.forumlite.core.session.SessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * 我的页（界面规范 屏 17）：仅暴露会话状态（登录卡/未登录引导）。
 * 功能入口（收藏/浏览历史/黑名单/屏蔽词/设置）均为纯回调，由宿主导航实现。
 */
@HiltViewModel
class UserViewModel
    @Inject
    constructor(
        private val sessionManager: SessionManager,
    ) : ViewModel() {
        /** 会话状态（AppInitializer 启动 restore 后持续有效） */
        val sessionState: StateFlow<SessionState> = sessionManager.state
    }
