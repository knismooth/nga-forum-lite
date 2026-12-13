package com.nga.forumlite.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 用户信息（楼层作者/私信参与者；字段名对齐 UserInfoDataBean 响应） */
@Serializable
data class UserInfoDataBean(
    @SerialName("uid") val uid: String = "",
    @SerialName("username") @JsonNames("nickname") val username: String = "",
    @SerialName("avatar") val avatar: String = "",
    @SerialName("bit") val bit: Int = 0,
    @SerialName("honor") val honor: String = "",
    @SerialName("fame") val fame: String = "",
    @SerialName("signature") @JsonNames("mSign") val signature: String = "",
    @SerialName("regdate") val regdate: String = "",
    @SerialName("posts") val posts: Int = 0,
    @SerialName("memberid") val memberid: String = "",
    @SerialName("groupid") val groupid: String = "",
    @SerialName("group") val group: String = "",
    @SerialName("mute_time") val muteTime: String = "",
    @SerialName("verified") val verified: String = "",
    @SerialName("title") val title: String = "",
    @SerialName("faction") val faction: Int = 0,
    @SerialName("ipLoc") val ipLoc: String = "",
)

/**
 * 楼层（字段名对齐 Post 响应）。
 * content 为 BBCode 原文（渲染走 core/bbcode）。
 * attachs 以 JsonElement 承载：服务端返回结构有 `attches` 数组与字符串两种形态，用 [attachImageUrls] 统一解析。
 */
@Serializable
data class Post(
    @SerialName("pid") val pid: Long = 0,
    @SerialName("tid") val tid: Long = 0,
    @SerialName("fid") val fid: Long = 0,
    @Serializable(with = LenientStringSerializer::class)
    @SerialName("content") val content: String = "", // 特殊帖型可能为对象（兜底提取内层文本）
    @SerialName("author") val author: UserInfoDataBean = UserInfoDataBean(),
    @SerialName("attches") @JsonNames("attachs") val attachs: JsonElement? = null,
    @SerialName("comments") val comments: List<Post> = emptyList(),
    @SerialName("replys") val replys: List<Post> = emptyList(),
    @SerialName("lou") val lou: Int = 0,
    @SerialName("subject") val subject: String = "",
    /** postdate 为字符串 "yyyy-MM-dd HH:mm" */
    @SerialName("postdate") val postdate: String = "",
    @SerialName("postdatetimestamp") val postdateTimestamp: Long = 0,
    @SerialName("type") val type: Int = 0,
    @SerialName("vote_good") val voteGood: Int = 0,
    @SerialName("vote_bad") val voteBad: Int = 0,
    @SerialName("alterinfo") val alterinfo: String = "",
    @SerialName("from_client") val fromClient: String = "",
    @SerialName("address") val address: JsonElement? = null, // 为对象 {}
    @SerialName("isTieTiao") val isTieTiao: Boolean = false,
    @SerialName("remark") val remark: JsonElement? = null,
) {
    /** 附件图片 URL 列表（兼容字符串数组 / 对象数组两种形态） */
    fun attachImageUrls(): List<String> {
        val el = attachs ?: return emptyList()
        if (el is JsonArray) {
            return el.mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.content.takeIf { it.isNotBlank() }
                    is JsonObject -> {
                        val v = item["attachurl"] ?: item["url"] ?: item["img"]
                        (v as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
                    }
                    else -> null
                }
            }
        }
        return emptyList()
    }
}

/**
 * 风控预检响应（字段以 curl 实测为准）：
 * auth=上传凭证、attach_url=附件上传地址（服务器下发，非固定）、content=预检内容
 * （提交时若非空需前置：实体解码 + <br/>→\n 后拼接到正文前）。
 */
@Serializable
data class ActionCheck(
    @SerialName("action") val action: String = "",
    @SerialName("auth") val auth: String = "",
    @SerialName("attach_url") val attachUrl: String = "",
    @SerialName("content") val content: String = "",
    @SerialName("attachArray") val attachArray: String = "",
    @SerialName("attachCheckArray") val attachCheckArray: String = "",
    @SerialName("fid") val fid: String = "",
    @SerialName("pid") val pid: String = "",
    @SerialName("tid") val tid: String = "",
    // 为 Int 0/1（Boolean 定义会解码失败，导致预检结果被丢弃、上传无地址）
    @SerialName("if_moderator") val ifModerator: Int = 0,
)
