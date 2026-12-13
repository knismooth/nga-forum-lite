package com.nga.forumlite.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonPrimitive

/** 搜索联想（B9；recom_list 为词条数组，条目可能是字符串或对象） */
@Serializable
data class SearchRecommend(
    @SerialName("recom_list") val recomList: JsonElement? = null,
) {
    fun words(): List<String> {
        val el = recomList ?: return emptyList()
        if (el is JsonArray) {
            return el.mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.content.takeIf { it.isNotBlank() }
                    else -> {
                        val obj = item as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                        val v = obj["word"] ?: obj["name"] ?: obj["subject"]
                        (v as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
                    }
                }
            }
        }
        return emptyList()
    }
}

/** 版块搜索结果行（B8） */
@Serializable
data class ForumSearchItem(
    @SerialName("fid") val fid: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("info") val info: String = "",
    @SerialName("stid") val stid: String = "",
)

/** 用户搜索结果行（U2） */
@Serializable
data class UserSearchItem(
    @SerialName("uid") val uid: String = "",
    @SerialName("username") @JsonNames("nickname") val username: String = "",
    @SerialName("avatar") val avatar: String = "",
    @SerialName("group") val group: String = "",
)
