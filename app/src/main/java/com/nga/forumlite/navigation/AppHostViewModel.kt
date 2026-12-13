package com.nga.forumlite.navigation

import androidx.lifecycle.ViewModel
import com.nga.forumlite.feature.message.poller.NotificationPoller
import com.nga.forumlite.feature.message.poller.PollNews
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** 主壳数据：未读角标 + 新内容横幅事件（来自轮询器） */
@HiltViewModel
class AppHostViewModel
    @Inject
    constructor(
        poller: NotificationPoller,
    ) : ViewModel() {
        val unreadTotal: StateFlow<Int> = poller.unreadTotal
        val news: SharedFlow<PollNews> = poller.news
    }
