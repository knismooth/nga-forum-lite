package com.nga.forumlite.core.database

/**
 * 缓存统一策略（架构说明：CachePolicy(ttl=30min, maxSize)）。
 * 首页缓存 TTL 30 分钟（架构说明：主题列表/帖子详情首页缓存进 Room，非首页仅内存）。
 */
data class CachePolicy(
    val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    val maxEntries: Int = DEFAULT_MAX_ENTRIES,
) {
    fun isExpired(
        cachedAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean = nowMillis - cachedAtMillis > ttlMillis

    companion object {
        const val DEFAULT_TTL_MILLIS = 30 * 60 * 1000L
        const val DEFAULT_MAX_ENTRIES = 500
    }
}
