package com.nga.forumlite.core.bbcode

import android.util.LruCache

/**
 * BBCode 解析缓存（界面规范：解析结果按 contentHash 缓存）。
 * 千楼长文本重复渲染时直接命中 AST，避免重复解析。
 */
object BbParseCache {
    private const val MAX_ENTRIES = 512

    private val cache = LruCache<String, List<BbNode>>(MAX_ENTRIES)

    fun parse(content: String): List<BbNode> =
        cache.get(content) ?: BbParser.parse(content).also {
            cache.put(content, it)
        }

    fun hitCount() = cache.hitCount()

    fun missCount() = cache.missCount()

    fun hitRate(): Double {
        val total = cache.hitCount() + cache.missCount()
        return if (total == 0) 0.0 else cache.hitCount().toDouble() / total
    }

    fun clear() = cache.evictAll()
}
