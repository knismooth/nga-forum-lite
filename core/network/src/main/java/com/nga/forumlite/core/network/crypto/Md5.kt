package com.nga.forumlite.core.network.crypto

/** MD5 语义：UTF-8 字节，小写十六进制 */
internal fun md5Hex(input: String): String {
    if (input.isEmpty()) return ""
    val digest =
        java.security.MessageDigest
            .getInstance("MD5")
            .digest(input.toByteArray(Charsets.UTF_8))
    val sb = StringBuilder(digest.size * 2)
    for (b in digest) {
        val i = b.toInt() and 0xFF
        if (i < 16) sb.append('0')
        sb.append(Integer.toHexString(i))
    }
    return sb.toString()
}
