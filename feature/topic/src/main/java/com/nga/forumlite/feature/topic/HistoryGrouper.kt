package com.nga.forumlite.feature.topic

import com.nga.forumlite.core.database.entity.HistoryEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 浏览历史按时间分组（今天/昨天/更早）与时间文案；纯函数便于 JVM 单测 */
object HistoryGrouper {
    const val GROUP_TODAY = "今天"
    const val GROUP_YESTERDAY = "昨天"
    const val GROUP_EARLIER = "更早"

    private val HH_MM = DateTimeFormatter.ofPattern("HH:mm")
    private val MM_DD = DateTimeFormatter.ofPattern("MM-dd")

    /**
     * 按 ts 分组为 今天/昨天/更早（组间固定顺序，组内按 ts 倒序）。
     * @param nowMillis 参考时间（测试注入）
     * @param zone 分组时区（测试注入）
     */
    fun group(
        items: List<HistoryEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<HistoryGroup> {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val yesterday = today.minusDays(1)
        val buckets =
            listOf(
                mutableListOf<HistoryEntity>(),
                mutableListOf<HistoryEntity>(),
                mutableListOf<HistoryEntity>(),
            )
        for (item in items) {
            val date = Instant.ofEpochMilli(item.ts).atZone(zone).toLocalDate()
            val bucket =
                when {
                    date.isEqual(today) -> 0
                    date.isEqual(yesterday) -> 1
                    else -> 2
                }
            buckets[bucket] += item
        }
        val labels = listOf(GROUP_TODAY, GROUP_YESTERDAY, GROUP_EARLIER)
        return labels.mapIndexedNotNull { index, label ->
            val sorted = buckets[index].sortedByDescending { it.ts }
            if (sorted.isEmpty()) null else HistoryGroup(label, sorted)
        }
    }

    /** 时间文案：今天 → HH:mm；昨天 → 昨天 HH:mm；更早 → 同年 MM-dd，跨年 yyyy-MM-dd */
    fun formatTs(
        ts: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val zoned = Instant.ofEpochMilli(ts).atZone(zone)
        val date = zoned.toLocalDate()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val time = zoned.toLocalTime().format(HH_MM)
        return when {
            date.isEqual(today) -> time
            date.isEqual(today.minusDays(1)) -> "$GROUP_YESTERDAY $time"
            date.year == today.year -> date.format(MM_DD)
            else -> date.toString()
        }
    }
}

/** 历史分组（label 恒为 今天/昨天/更早，items 按 ts 倒序） */
data class HistoryGroup(
    val label: String,
    val items: List<HistoryEntity>,
)
