package com.nga.forumlite.feature.topic

import com.nga.forumlite.core.database.entity.HistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

/** 验收（单测部分）：时间分组（今天/昨天/更早）与时间文案，纯 JVM 无 Robolectric */
class HistoryGrouperTest {
    private val zone = ZoneOffset.UTC
    private val now = LocalDateTime.of(2026, 8, 14, 12, 0).toInstant(zone).toEpochMilli()

    private fun ts(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        second: Int = 0,
    ): Long = LocalDateTime.of(year, month, day, hour, minute, second).toInstant(zone).toEpochMilli()

    private fun item(
        timestamp: Long,
        type: String = "topic",
        refId: String = "1",
        title: String = "标题",
    ): HistoryEntity = HistoryEntity(type = type, refId = refId, title = title, ts = timestamp)

    // ---------- 分组 ----------

    @Test
    fun `今天昨天更早_各自成组且组序固定`() {
        val items =
            listOf(
                item(timestamp = ts(2026, 8, 10, 8, 0), title = "更早"),
                item(timestamp = ts(2026, 8, 13, 23, 0), title = "昨天"),
                item(timestamp = ts(2026, 8, 14, 10, 0), title = "今天"),
            )
        val groups = HistoryGrouper.group(items, nowMillis = now, zone = zone)
        assertEquals("组数应为 3", 3, groups.size)
        assertEquals(
            "组序固定为 今天/昨天/更早",
            listOf(HistoryGrouper.GROUP_TODAY, HistoryGrouper.GROUP_YESTERDAY, HistoryGrouper.GROUP_EARLIER),
            groups.map { it.label },
        )
        assertEquals("今天组内容", listOf("今天"), groups[0].items.map { it.title })
        assertEquals("昨天组内容", listOf("昨天"), groups[1].items.map { it.title })
        assertEquals("更早组内容", listOf("更早"), groups[2].items.map { it.title })
    }

    @Test
    fun `空列表_返回空分组`() {
        assertEquals("空列表不应产生任何组", emptyList<HistoryGroup>(), HistoryGrouper.group(emptyList(), nowMillis = now, zone = zone))
    }

    @Test
    fun `仅更早记录_只出现更早一组`() {
        val items = listOf(item(timestamp = ts(2026, 7, 1, 0, 0), title = "七月"), item(timestamp = ts(2026, 8, 1, 0, 0), title = "八月"))
        val groups = HistoryGrouper.group(items, nowMillis = now, zone = zone)
        assertEquals("应只有 更早 一组", listOf(HistoryGrouper.GROUP_EARLIER), groups.map { it.label })
    }

    @Test
    fun `午夜边界_零点前算昨天_零点整算今天`() {
        val beforeMidnight = item(timestamp = ts(2026, 8, 13, 23, 59, 59), title = "昨天末")
        val atMidnight = item(timestamp = ts(2026, 8, 14, 0, 0, 0), title = "今天始")
        val midnightNow = ts(2026, 8, 14, 0, 0, 0)
        val groups = HistoryGrouper.group(listOf(beforeMidnight, atMidnight), nowMillis = midnightNow, zone = zone)
        assertEquals("应有 今天/昨天 两组", listOf(HistoryGrouper.GROUP_TODAY, HistoryGrouper.GROUP_YESTERDAY), groups.map { it.label })
        assertEquals("零点整归今天", listOf("今天始"), groups[0].items.map { it.title })
        assertEquals("零点前一秒归昨天", listOf("昨天末"), groups[1].items.map { it.title })
    }

    @Test
    fun `组内按ts倒序_与输入顺序无关`() {
        val t10 = item(timestamp = ts(2026, 8, 14, 10, 0), title = "十点")
        val t8 = item(timestamp = ts(2026, 8, 14, 8, 0), title = "八点")
        val t9 = item(timestamp = ts(2026, 8, 14, 9, 0), title = "九点")
        val groups = HistoryGrouper.group(listOf(t8, t10, t9), nowMillis = now, zone = zone)
        assertEquals("组内按 ts 倒序", listOf("十点", "九点", "八点"), groups[0].items.map { it.title })
    }

    @Test
    fun `多类型记录混合分组_按ts而非类型`() {
        val topic = item(timestamp = ts(2026, 8, 14, 9, 0), type = "topic", refId = "1", title = "主题")
        val user = item(timestamp = ts(2026, 8, 13, 9, 0), type = "user", refId = "2", title = "用户")
        val forum = item(timestamp = ts(2026, 8, 14, 10, 0), type = "forum", refId = "3", title = "版块")
        val groups = HistoryGrouper.group(listOf(topic, user, forum), nowMillis = now, zone = zone)
        assertEquals("今天组含主题与版块", listOf("版块", "主题"), groups[0].items.map { it.title })
        assertEquals("昨天组含用户", listOf("用户"), groups[1].items.map { it.title })
    }

    // ---------- 时间文案 ----------

    @Test
    fun `时间文案_今天显示时分`() {
        assertEquals("今天应显示 HH:mm", "09:05", HistoryGrouper.formatTs(ts(2026, 8, 14, 9, 5), nowMillis = now, zone = zone))
    }

    @Test
    fun `时间文案_昨天带前缀`() {
        assertEquals(
            "昨天应带前缀",
            "昨天 22:30",
            HistoryGrouper.formatTs(ts(2026, 8, 13, 22, 30), nowMillis = now, zone = zone),
        )
    }

    @Test
    fun `时间文案_更早同年显示月日`() {
        assertEquals("更早应显示 MM-dd", "08-01", HistoryGrouper.formatTs(ts(2026, 8, 1, 12, 0), nowMillis = now, zone = zone))
    }

    @Test
    fun `时间文案_更早跨年显示完整日期`() {
        assertEquals(
            "跨年应显示 yyyy-MM-dd",
            "2025-12-31",
            HistoryGrouper.formatTs(ts(2025, 12, 31, 23, 59), nowMillis = now, zone = zone),
        )
    }

    @Test
    fun `时间文案_与分组口径一致_昨天边界`() {
        val boundaryNow = ts(2026, 8, 14, 0, 0, 0)
        assertEquals(
            "零点前一秒归昨天文案",
            "昨天 23:59",
            HistoryGrouper.formatTs(ts(2026, 8, 13, 23, 59), nowMillis = boundaryNow, zone = zone),
        )
        assertEquals(
            "零点整归今天文案",
            "00:00",
            HistoryGrouper.formatTs(ts(2026, 8, 14, 0, 0), nowMillis = boundaryNow, zone = zone),
        )
    }
}
