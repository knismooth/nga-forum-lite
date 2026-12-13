package com.nga.forumlite.feature.message.poller

import com.nga.forumlite.core.database.entity.DialogueCacheEntity
import com.nga.forumlite.core.database.entity.NotificationCacheEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/**
 * 验收（单测部分）：diff 去重（幂等，不重复弹横幅）与退避节奏（×2 上限 10min、成功/网络恢复重置）、
 * 夜间免打扰与可调区间（架构说明 全规范）。
 */
class PollerLogicTest {
    // ---------- 退避 ----------

    @Test
    fun `退避 - 连续 3 次失败才翻倍`() {
        val policy = BackoffPolicy(baseIntervalMillis = 60_000)
        assertEquals(60_000, policy.nextIntervalMillis())
        policy.onFailure() // 1 次
        assertEquals(60_000, policy.nextIntervalMillis())
        policy.onFailure() // 2 次
        assertEquals(60_000, policy.nextIntervalMillis())
        policy.onFailure() // 3 次 → 退避开始
        assertEquals("第 3 次失败起翻倍", 120_000, policy.nextIntervalMillis())
    }

    @Test
    fun `退避 - 超过阈值后每次翻倍 - 上限 10 分钟`() {
        val policy = BackoffPolicy(baseIntervalMillis = 60_000)
        repeat(4) { policy.onFailure() }
        assertEquals("第 4 次失败 ×2", 240_000, policy.nextIntervalMillis())
        policy.onFailure() // 5 次
        assertEquals(480_000, policy.nextIntervalMillis())
        repeat(6) { policy.onFailure() }
        assertEquals("上限 10 分钟", BackoffPolicy.MAX_INTERVAL_MILLIS, policy.nextIntervalMillis())
    }

    @Test
    fun `退避 - 成功即重置`() {
        val policy = BackoffPolicy(baseIntervalMillis = 60_000)
        repeat(6) { policy.onFailure() }
        assertEquals(BackoffPolicy.MAX_INTERVAL_MILLIS, policy.nextIntervalMillis())
        policy.onSuccess()
        assertEquals(60_000, policy.nextIntervalMillis())
    }

    @Test
    fun `退避 - 网络恢复重置`() {
        val policy = BackoffPolicy(baseIntervalMillis = 60_000)
        repeat(5) { policy.onFailure() }
        policy.reset()
        assertEquals(60_000, policy.nextIntervalMillis())
    }

    // ---------- 调度判定 ----------

    @Test
    fun `可调区间 - 30 至 300 秒钳制`() {
        assertEquals(30_000, PollSettings(intervalMillis = 10_000).clampedInterval())
        assertEquals(300_000, PollSettings(intervalMillis = 600_000).clampedInterval())
        assertEquals(60_000, PollSettings(intervalMillis = 60_000).clampedInterval())
    }

    @Test
    fun `夜间免打扰 - 默认关闭 - 开启后 22 至 8 点静默`() {
        val off = PollSettings(nightQuiet = false)
        assertFalse(off.isQuietTime(LocalTime.of(23, 0)))
        val on = PollSettings(nightQuiet = true)
        assertTrue(on.isQuietTime(LocalTime.of(22, 30)))
        assertTrue("跨零点时段", on.isQuietTime(LocalTime.of(2, 0)))
        assertTrue(on.isQuietTime(LocalTime.of(7, 59)))
        assertFalse(on.isQuietTime(LocalTime.of(8, 0)))
        assertFalse(on.isQuietTime(LocalTime.of(12, 0)))
    }

    // ---------- diff 去重 ----------

    @Test
    fun `diff - 新会话与新通知识别`() {
        val prevDialogues = listOf(DialogueCacheEntity(did = 1, ts = 100))
        val prevNotifications = listOf(NotificationCacheEntity(key = "1::100", id = 10, type = "1", ts = 100))
        val result =
            NotificationDiff.diff(
                prevDialogues,
                prevNotifications,
                PollFetchResult(
                    dialogues =
                        listOf(
                            DialogueCacheEntity(did = 1, ts = 100), // 旧
                            DialogueCacheEntity(did = 2, ts = 200), // 新
                        ),
                    notifications =
                        listOf(
                            NotificationCacheEntity(key = "1::100", id = 10, type = "1", ts = 100), // 旧
                            NotificationCacheEntity(key = "10::200", id = 11, type = "10", ts = 200), // 新
                        ),
                ),
            )
        assertEquals(listOf(2L), result.newDialogues.map { it.did })
        assertEquals(listOf("10::200"), result.newNotifications.map { it.key })
    }

    @Test
    fun `diff - 幂等 - 重复轮询零新项（不重复弹横幅）`() {
        val prev = listOf(DialogueCacheEntity(did = 1, ts = 100))
        val notifPrev = listOf(NotificationCacheEntity(key = "1::100", id = 10, type = "1", ts = 100))
        val first =
            NotificationDiff.diff(
                prev,
                notifPrev,
                PollFetchResult(listOf(DialogueCacheEntity(did = 1, ts = 100)), notifPrev),
            )
        assertTrue(first.newDialogues.isEmpty())
        assertTrue(first.newNotifications.isEmpty())
        // 第二次以 first+prev 镜像再次 diff 同样为空
        val second =
            NotificationDiff.diff(
                prev + first.newDialogues,
                notifPrev + first.newNotifications,
                PollFetchResult(listOf(DialogueCacheEntity(did = 1, ts = 100)), notifPrev),
            )
        assertTrue(second.newDialogues.isEmpty())
        assertTrue(second.newNotifications.isEmpty())
    }

    @Test
    fun `通知合成键 - type 加 aboutId 加 time（私信通知无服务器 id）`() {
        assertEquals("10:5759857:1786853579", NotificationDiff.notificationKey("10", "5759857", "1786853579"))
    }
}
