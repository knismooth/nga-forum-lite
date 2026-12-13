package com.nga.forumlite.core.network.crypto

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 原生登录密码加密（接口参考；登录与注册调用点共用）。
 *
 * ```
 * password_enc = Base64( AES-128/ECB/PKCS5Padding( 明文密码, key = SALT.substring(24) ) )
 * ```
 * `Cipher.getInstance("AES")` 即 AES/ECB/PKCS5Padding；key 为签名盐的后 16 字符。
 */
object PasswordCrypto {
    private val KEY = Signer.SALT.substring(24)

    fun encrypt(plain: String): String {
        val keySpec = SecretKeySpec(KEY.toByteArray(Charsets.UTF_8), "AES")
        val cipher = Cipher.getInstance("AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec)
        return Base64.getEncoder().encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)))
    }
}
