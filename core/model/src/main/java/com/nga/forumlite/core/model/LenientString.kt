package com.nga.forumlite.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 宽松字符串反序列化：服务端字段漂移容忍。
 * - 字符串 → 原样；
 * - 对象 → 提取 text/content/subject 等内层字符串字段拼接，无则空串；
 * - 数字/布尔 → toString。
 * 用于存在对象形态的字段（如特殊帖型的 content）。
 */
object LenientStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientString", PrimitiveKind.STRING)

    override fun serialize(
        encoder: Encoder,
        value: String,
    ) {
        encoder.encodeString(value)
    }

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString()
        val element: JsonElement = jsonDecoder.decodeJsonElement()
        return when (element) {
            is JsonPrimitive -> element.content
            is JsonObject -> {
                val textKeys = listOf("text", "content", "subject", "title")
                textKeys
                    .mapNotNull { key ->
                        (element[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
                    }.joinToString(" ")
                    .ifBlank { element.toString() }
            }
            else -> element.toString()
        }
    }
}
