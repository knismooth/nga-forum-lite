package com.nga.forumlite.feature.user

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 把 result JsonElement 还原为纯文本（U6 签名 / BL4 屏蔽词 data 的兼容兜底） */
internal fun JsonElement.asPlainText(): String =
    when (this) {
        is JsonPrimitive -> content
        is JsonArray -> firstOrNull()?.asPlainText() ?: ""
        is JsonObject -> (this["data"] ?: this["0"])?.let { (it as? JsonPrimitive)?.content } ?: ""
        else -> ""
    }
