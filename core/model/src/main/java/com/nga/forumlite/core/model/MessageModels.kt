package com.nga.forumlite.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/** 私信会话（字段名对齐 Dialogue 响应） */
@Serializable
data class Dialogue(
    @SerialName("did") val did: Long = 0,
    @SerialName("from_uid") val fromUid: String = "",
    @SerialName("from_username") val fromUsername: String = "",
    @SerialName("subject") val subject: String = "",
    @SerialName("addTime") val addTime: String = "",
    @SerialName("posts_num") val postsNum: Int = 0,
    @SerialName("last_modify") val lastModify: String = "",
    @SerialName("bit") val bit: Int = 0,
    @SerialName("last_from") val lastFrom: String = "",
    @SerialName("last_from_username") val lastFromUsername: String = "",
    @SerialName("users") val users: List<UserInfoDataBean> = emptyList(),
)

/** 私信详情（字段名对齐 MessageDetail 响应；user.uid==0 表示系统消息） */
@Serializable
data class MessageDetail(
    @SerialName("id") val id: Long = 0,
    @SerialName("did") val did: Long = 0,
    @SerialName("user") val user: UserInfoDataBean = UserInfoDataBean(),
    @SerialName("subject") val subject: String = "",
    @SerialName("content") val content: String = "",
    @SerialName("addTime") val addTime: String = "",
)

/**
 * 系统通知（字段名对齐 NotificationObj 响应）。
 * type 为模板号（接口参考）：1=回复主题 2=回复回复 3=主题点评 4=回复点评 7=主题@ 8=回复@ 10=新私信 11=私信回复…
 */
@Serializable
data class NotificationObj(
    @SerialName("id") val id: Long = 0,
    @SerialName("type") val type: String = "",
    @SerialName("text") @JsonNames("title", "content") val text: String = "",
    @SerialName("text2") val text2: String = "",
    @SerialName("time") val time: String = "",
    @SerialName("from_uid") val fromUid: String = "",
    @SerialName("from_uname") val fromUname: String = "",
    @SerialName("to_uid") val toUid: String = "",
    @SerialName("to_uname") val toUname: String = "",
    @SerialName("about_id") val aboutId: String = "",
    @SerialName("about_id2") val aboutId2: String = "",
    @SerialName("about_id3") val aboutId3: String = "",
    @SerialName("about_id4") val aboutId4: String = "",
    @SerialName("hasRead") @JsonNames("read") val hasRead: Int = 0,
) {
    val read: Boolean get() = hasRead != 0

    /** 通知模板文案 */
    companion object {
        const val TYPE_REPLY_TOPIC = "1"
        const val TYPE_REPLY_REPLY = "2"
        const val TYPE_COMMENT_TOPIC = "3"
        const val TYPE_COMMENT_REPLY = "4"
        const val TYPE_MENTION_TOPIC = "7"
        const val TYPE_MENTION_REPLY = "8"
        const val TYPE_NEW_MESSAGE = "10"
        const val TYPE_MESSAGE_REPLY = "11"
    }
}

/** 通知响应 result 结构：{reply:[], msg:[], sys:[], unread, lasttime, unread_...} */
@Serializable
data class NotificationListResult(
    @SerialName("reply") val reply: List<NotificationObj> = emptyList(),
    @SerialName("msg") val msg: List<NotificationObj> = emptyList(),
    @SerialName("sys") val sys: List<NotificationObj> = emptyList(),
    @SerialName("unread") val unread: Int = 0,
    @SerialName("lasttime") val lasttime: String = "",
) {
    /** 三类通知合并（界面合并展示；type 前缀区分） */
    fun all(): List<NotificationObj> = reply + msg + sys
}
