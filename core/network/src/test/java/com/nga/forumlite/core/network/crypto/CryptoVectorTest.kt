package com.nga.forumlite.core.network.crypto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 加密工具回归测试：签名 / 客户端校验和 / 密码加密的输入→期望输出向量逐条比对，
 * 防止算法实现漂移导致接口请求全部失效。向量只含匿名输入（uid/token 为空），不含任何凭据。
 */
class CryptoVectorTest {
    @Serializable
    private data class Vector(
        val kind: String = "",
        val name: String = "",
        val expected: String = "",
        val input: JsonObject = JsonObject(emptyMap()),
    )

    private fun loadVectors(): List<Vector> {
        val text =
            javaClass
                .getResourceAsStream("/vectors/sign_vectors.json")!!
                .bufferedReader()
                .readText()
        val obj = Json.parseToJsonElement(text).jsonObject
        val vectors = obj["vectors"]!!.jsonArray
        val json = Json { ignoreUnknownKeys = true }
        return vectors.map { el -> json.decodeFromString(Vector.serializer(), el.toString()) }
    }

    private fun str(
        v: Vector,
        key: String,
    ): String =
        when (val el = v.input[key]) {
            is kotlinx.serialization.json.JsonPrimitive -> el.content
            is JsonArray -> el.first().jsonPrimitive.content
            else -> ""
        }

    private fun values(v: Vector): List<String> =
        (v.input["values"] as? JsonArray)
            ?.map { it.jsonPrimitive.content }
            ?: emptyList()

    @Test
    fun `sign 向量全部匹配`() {
        loadVectors().filter { it.kind == "sign" }.forEach { v ->
            val actual = Signer.sign(str(v, "uid"), str(v, "token"), str(v, "t").toLong(), values(v))
            assertEquals(v.expected, actual, "sign/${v.name}")
        }
    }

    @Test
    fun `checksum 向量全部匹配`() {
        loadVectors().filter { it.kind == "checksum" }.forEach { v ->
            val actual = ClientChecksum.checksum(str(v, "uid"), str(v, "t").toLong())
            assertEquals(v.expected, actual, "checksum/${v.name}")
        }
    }

    @Test
    fun `password 向量全部匹配`() {
        loadVectors().filter { it.kind == "password" }.forEach { v ->
            val actual = PasswordCrypto.encrypt(str(v, "plain"))
            assertEquals(v.expected, actual, "password/${v.name}")
        }
    }

    @Test
    fun `协议常量回归`() {
        assertEquals("1010", Signer.APP_ID)
        assertEquals("392e916a6d1d8b7523e2701470000c30bc2165a1", Signer.SALT)
    }
}
