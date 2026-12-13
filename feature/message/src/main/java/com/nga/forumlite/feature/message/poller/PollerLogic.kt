package com.nga.forumlite.feature.message.poller

import com.nga.forumlite.core.database.entity.DialogueCacheEntity
import com.nga.forumlite.core.database.entity.NotificationCacheEntity
import java.time.LocalTime

/**
 * 轮询退避策略（架构说明）：
 * 连续 3 次失败 → 间隔 ×2（上限 10min）；成功即重置；网络恢复即重置。
 */
class BackoffPolicy(
    val baseIntervalMillis: Long = DEFAULT_INTERVAL_MILLIS,
    val maxIntervalMillis: Long = MAX_INTERVAL_MILLIS,
    val failureThreshold: Int = FAILURE_THRESHOLD,
) {
    private var consecutiveFailures = 0

    fun onSuccess() {
        consecutiveFailures = 0
    }

    fun onFailure() {
        consecutiveFailures++
    }

    fun reset() {
        consecutiveFailures = 0
    }

    /** 下一轮间隔 */
    fun nextIntervalMillis(): Long {
        if (consecutiveFailures < failureThreshold) return baseIntervalMillis
        val multiplier = 1 shl (consecutiveFailures - failureThreshold + 1)
        return (baseIntervalMillis * multiplier).coerceAtMost(maxIntervalMillis)
    }

    val failures: Int get() = consecutiveFailures

    companion object {
        const val DEFAULT_INTERVAL_MILLIS = 60_000L
        const val MAX_INTERVAL_MILLIS = 10 * 60_000L
        const val FAILURE_THRESHOLD = 3
        const val MIN_INTERVAL_MILLIS = 30_000L
        const val MAX_USER_INTERVAL_MILLIS = 300_000L
    }
}

/** 轮询调度判定（架构说明：可调范围/Wi-Fi 限定/夜间免打扰） */
data class PollSettings(
    val intervalMillis: Long = BackoffPolicy.DEFAULT_INTERVAL_MILLIS,
    val wifiOnly: Boolean = true,
    val nightQuiet: Boolean = false,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 8,
) {
    /** 用户可调区间 30–300s 钳制 */
    fun clampedInterval(): Long =
        intervalMillis
            .coerceIn(BackoffPolicy.MIN_INTERVAL_MILLIS, BackoffPolicy.MAX_USER_INTERVAL_MILLIS)

    /** 夜间免打扰时段（22:00–8:00 默认关闭） */
    fun isQuietTime(now: LocalTime): Boolean {
        if (!nightQuiet) return false
        val start = LocalTime.of(quietStartHour, 0)
        val end = LocalTime.of(quietEndHour, 0)
        return if (start.isBefore(end)) {
            now >= start && now < end
        } else {
            // 跨零点时段
            now >= start || now < end
        }
    }
}

/** 一轮轮询的拉取结果（并发拉 message/list + notification/list 后交给 diff） */
data class PollFetchResult(
    val dialogues: List<DialogueCacheEntity>,
    val notifications: List<NotificationCacheEntity>,
)

/**
 * 增量 diff 去重（架构说明 幂等去重）：
 * 与本地镜像对比，只保留新会话（did 未见过）/ 新通知（id 未见过）；返回用于横幅提示的新项。
 */
object NotificationDiff {
    data class DiffResult(
        val newDialogues: List<DialogueCacheEntity>,
        val newNotifications: List<NotificationCacheEntity>,
    )

    fun diff(
        previousDialogues: List<DialogueCacheEntity>,
        previousNotifications: List<NotificationCacheEntity>,
        fetched: PollFetchResult,
    ): DiffResult {
        val knownDids = previousDialogues.map { it.did }.toSet()
        // 按合成键去重（服务器私信通知无 id 字段，不能按 id 判新）
        val knownNotificationKeys = previousNotifications.map { it.key }.toSet()
        return DiffResult(
            newDialogues = fetched.dialogues.filter { it.did !in knownDids },
            newNotifications = fetched.notifications.filter { it.key !in knownNotificationKeys },
        )
    }

    /** 通知合成键（type + about_id + time 幂等；type 10/11 无服务器 id） */
    fun notificationKey(
        type: String,
        aboutId: String,
        time: String,
    ): String = "$type:$aboutId:$time"
}
