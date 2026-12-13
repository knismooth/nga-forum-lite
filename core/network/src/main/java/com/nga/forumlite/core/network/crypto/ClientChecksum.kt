package com.nga.forumlite.core.network.crypto

/**
 * 客户端校验和 __ngaClientChecksum（接口参考）。
 *
 * ```
 * md5₁ = MD5("161c8c015f912abf4434c3263279c296" + t)
 * md5₂ = MD5(md5₁ + "12d6af9da0f1fe4e3c87f76ce0aec149")
 * checksum = MD5(uid + md5₂ + t) + t
 * ```
 */
object ClientChecksum {
    private const val S1 = "161c8c015f912abf4434c3263279c296"
    private const val S2 = "12d6af9da0f1fe4e3c87f76ce0aec149"

    fun checksum(
        uid: String,
        t: Long,
    ): String {
        val md51 = md5Hex(S1 + t)
        val md52 = md5Hex(md51 + S2)
        return md5Hex(uid + md52 + t) + t
    }
}
