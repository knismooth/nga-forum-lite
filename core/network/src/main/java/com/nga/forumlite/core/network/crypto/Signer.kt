package com.nga.forumlite.core.network.crypto

/**
 * 请求签名（架构说明；签名值按调用点顺序拼接）。
 *
 * ```
 * sign = MD5( app_id + access_uid + access_token + signValues按调用点顺序拼接 + t + SALT )
 * ```
 * 未登录时 uid/token 为空串仍参与拼接（不可省略）。
 * 常量与线上实现逐字一致，不可改动（协议零改动原则）。
 */
object Signer {
    const val APP_ID = "1010"
    const val SALT = "392e916a6d1d8b7523e2701470000c30bc2165a1"

    fun sign(
        uid: String,
        token: String,
        t: Long,
        signValues: List<String>,
    ): String = md5Hex(APP_ID + uid + token + signValues.joinToString("") + t + SALT)
}
