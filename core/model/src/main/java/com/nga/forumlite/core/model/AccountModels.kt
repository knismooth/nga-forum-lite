package com.nga.forumlite.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/** 登录响应 result[0]（接口参考 / LoginDataBean） */
@Serializable
data class LoginDataBean(
    @SerialName("uid") val uid: String = "",
    @SerialName("token") val token: String = "",
    @SerialName("email") val email: String = "",
    @SerialName("username") @JsonNames("nickname") val username: String = "",
    @SerialName("avatar") val avatar: String = "",
    @SerialName("regdate") val regdate: String = "",
    @SerialName("memberid") val memberid: String = "",
    @SerialName("login_type") val loginType: String = "",
    @SerialName("ip_location") @JsonNames("ipLoc") val ipLocation: String = "",
)
