package com.nga.forumlite.core.session

/** 登录渠道（架构说明） */
enum class LoginChannel { WEBVIEW, NATIVE, QUICK_SWITCH }

/** 账号概要（UI 展示用，不含 token） */
data class AccountInfo(
    val uid: String,
    val username: String = "",
    val avatar: String = "",
    val email: String = "",
)

/**
 * 会话状态机（架构说明）：
 * LoggedOut → LoggingIn(渠道) → LoggedIn(Account) → Expired → LoggedOut
 */
sealed interface SessionState {
    data object LoggedOut : SessionState

    data class LoggingIn(
        val channel: LoginChannel,
    ) : SessionState

    data class LoggedIn(
        val account: AccountInfo,
    ) : SessionState

    data object Expired : SessionState
}

/** 登录失败事件（瞬态，不进入状态机主状态） */
data class LoginError(
    val code: Int,
    val msg: String,
)
