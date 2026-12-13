package com.nga.forumlite

import com.nga.forumlite.feature.message.poller.NotificationPoller
import com.nga.forumlite.feature.message.poller.PollSettings
import com.nga.forumlite.feature.settings.AppSettings
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 轮询生命周期宿主：随 App 进程生命周期——
 * 前台启动、后台自动停止（架构说明"应用后台时自动停止"）。
 * 由 MainActivity 的 ON_START/ON_STOP 驱动（app 层生命周期），
 * 网络恢复重置（ConnectivityManager 回调）由 MainActivity 转发 onNetworkRestored。
 * 设置页的轮询配置映射进 PollSettings（设置联动）。
 */
@Singleton
class PollerHost
    @Inject
    constructor(
        private val poller: NotificationPoller,
    ) {
        private var foreground = false

        fun onAppForeground(settings: AppSettings = AppSettings()) {
            if (foreground) return
            foreground = true
            poller.start(settings.toPollSettings())
        }

        fun onAppBackground() {
            if (!foreground) return
            foreground = false
            poller.stop()
        }

        fun updateSettings(settings: AppSettings) {
            poller.updateSettings(settings.toPollSettings())
        }

        fun onNetworkRestored() {
            poller.onNetworkRestored()
        }
    }

/** 设置 → 轮询配置映射（可调区间/Wi-Fi 限定/夜间免打扰） */
fun AppSettings.toPollSettings(): PollSettings =
    PollSettings(
        intervalMillis = pollIntervalSec * 1000L,
        wifiOnly = wifiOnly,
        nightQuiet = nightDnd,
    )
