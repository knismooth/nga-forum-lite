package com.nga.forumlite.feature.auth

import com.nga.forumlite.core.session.SessionManager
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** WebView 桥与会话管理器交互的入口（Composable 非 ViewModel 场景） */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AuthEntryPoint {
    fun sessionManager(): SessionManager
}
