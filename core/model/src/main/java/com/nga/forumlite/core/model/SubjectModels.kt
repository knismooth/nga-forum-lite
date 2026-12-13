package com.nga.forumlite.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * 主题行（B3/B4/B5/B6 列表项；字段名对齐 Subject 响应）。
 * type 位掩码（接口参考 / 界面规范）：1024=锁定 8192=附件 32768=合集。
 */
@Serializable
data class Subject(
    @SerialName("tid") val tid: Long = 0,
    @SerialName("subject") val subject: String = "",
    @SerialName("author") val author: String = "",
    @SerialName("author_info") val authorInfo: UserInfoDataBean? = null,
    @SerialName("replies") val replies: Int = 0,
    @SerialName("lastpost") val lastpost: Long = 0, // 最后回复时间（epoch 秒）
    @SerialName("lastposter") val lastposter: String = "", // 最后回复人（此前缺失导致显示原始数字）
    @SerialName("postdate") val postdate: Long = 0,
    @SerialName("type") val type: Int = 0,
    @SerialName("vote_good") val voteGood: Int = 0,
    @SerialName("vote_bad") val voteBad: Int = 0,
    @SerialName("fid") val fid: Long = 0,
    @SerialName("forumname") val forumName: String = "",
    @SerialName("isBold") val isBold: Boolean = false,
    @SerialName("titlefont_api") val titleFontApi: JsonElement? = null, // 为对象 {color,bold,italic,underline}
    @SerialName("topic_misc_var_bit1") val topicMiscVarBit1: String = "",
) {
    /** 类型标签位（界面规范：置顶/精华/锁定/附件/合集） */
    companion object {
        const val TYPE_LOCKED = 1024
        const val TYPE_ATTACHMENT = 8192
        const val TYPE_COLLECTION = 32768
    }

    val isLocked: Boolean get() = type and TYPE_LOCKED != 0
    val hasAttachment: Boolean get() = type and TYPE_ATTACHMENT != 0
    val isCollection: Boolean get() = type and TYPE_COLLECTION != 0
}

/** 主题列表响应（TopicListInfo：data=主题数组 + 版块头部信息） */
@Serializable
data class TopicListInfo(
    @SerialName("data") val data: List<Subject> = emptyList(),
    @SerialName("header") val header: JsonElement? = null,
    @SerialName("subForum") val subForum: List<SubForum> = emptyList(),
    @SerialName("attachPrefix") val attachPrefix: String = "",
    @SerialName("topic_key") val topicKey: String = "",
    @SerialName("sessionPrivilege") val sessionPrivilege: String = "",
)

/**
 * 子版面（B3 响应 subForum 数组元素；同时存在数字键 "0"/"1" 与 id/name 双份字段）。
 * fid 混合 int/string（LenientString 兜底）。
 */
@Serializable
data class SubForum(
    @Serializable(with = LenientStringSerializer::class) @SerialName("id") val id: String = "",
    @SerialName("name") val name: String = "",
    @Serializable(with = LenientStringSerializer::class) @SerialName("0") val fidAlt: String = "",
    @SerialName("1") val nameAlt: String = "",
    @SerialName("info") val info: String = "",
    @SerialName("sub_type") val subType: String = "",
    @SerialName("tid") val tid: Long = 0,
) {
    val fid: String get() = id.ifBlank { fidAlt }

    val displayName: String get() = name.ifBlank { nameAlt }
}
