package com.nga.forumlite.core.network

/** 时间源（签名/校验和的 t 与主机降级计时；测试注入固定时钟） */
fun interface TimeSource {
    fun epochSeconds(): Long
}

object SystemTimeSource : TimeSource {
    override fun epochSeconds(): Long = System.currentTimeMillis() / 1000
}
