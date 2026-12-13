package com.nga.forumlite.core.network

/** 会话凭据提供者（core/network 为纯 JVM 模块，不依赖 Android；由 core/session 在 App 侧注入实现） */
interface SessionProvider {
    fun uid(): String

    fun token(): String

    object Empty : SessionProvider {
        override fun uid(): String = ""

        override fun token(): String = ""
    }
}
