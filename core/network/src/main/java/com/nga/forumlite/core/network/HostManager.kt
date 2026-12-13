package com.nga.forumlite.core.network

/**
 * 多主机管理（架构说明 / 接口参考）：
 * 故障自动切换链 bbs.nga.cn → bbs.ngabbs.com → bbs.ngacn.cc → nga.178.com → bbs.bigccq.cn，
 * 默认主域 bbs.ngabbs.com（DataStore 键 "mainssl"）；连续失败降级 5 分钟（内存态）。
 */
class HostManager(
    private val timeSource: TimeSource,
    private val defaultHost: String = DEFAULT_HOST,
    private val fallbackChain: List<String> = OFFICIAL_FALLBACK_CHAIN,
) {
    /** 备选链（自动切换顺序，按实测顺序；测试可注入假主机） */
    internal val chain: List<String> get() = fallbackChain

    private val demotedUntil = mutableMapOf<String, Long>()

    /** 当前可用主机：默认主机未降级则用默认，否则按备选链取第一个未降级的 */
    fun activeHost(): String {
        val candidates = listOf(defaultHost) + fallbackChain.filter { it != defaultHost }
        val now = timeSource.epochSeconds()
        return candidates.firstOrNull { (demotedUntil[it] ?: 0) <= now } ?: defaultHost
    }

    fun onFailure(host: String) {
        demotedUntil[host] = timeSource.epochSeconds() + DEMOTE_SECONDS
    }

    fun onSuccess(host: String) {
        demotedUntil.remove(host)
    }

    /** 测试用：清空降级状态 */
    fun reset() = demotedUntil.clear()

    fun demotedHosts(): Set<String> =
        demotedUntil
            .filterValues { it > timeSource.epochSeconds() }
            .keys

    companion object {
        const val DEFAULT_HOST = "ngabbs.com"
        const val DEMOTE_SECONDS = 5 * 60L

        /** 备选链（主机无 bbs 子域前缀，实测确认 ngabbs.com） */
        val OFFICIAL_FALLBACK_CHAIN =
            listOf(
                "nga.cn",
                "ngabbs.com",
                "ngacn.cc",
                "nga.178.com",
                "bigccq.cn",
            )
    }
}
