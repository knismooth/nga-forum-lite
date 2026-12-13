package com.nga.forumlite.core.network

/** 协议层异常体系（架构说明 错误码 → 领域错误） */
sealed class NgaApiException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    /** code=12 登录态失效 → SessionStore 登出 → 跳登录页 */
    class SessionExpired(
        val serverMsg: String = "",
    ) : NgaApiException("登录态已失效 (code=12) $serverMsg")

    /** code=521 / 风险拦截 → 展示服务端风险提示页（WebView） */
    class RiskControl(
        val serverMsg: String = "",
    ) : NgaApiException("操作被风控拦截 (code=521) $serverMsg")

    /** 其他业务错误码 → msg 直出提示 */
    class ApiError(
        val code: Int,
        val serverMsg: String = "",
    ) : NgaApiException("服务端错误 (code=$code): $serverMsg")

    /** 网络类错误（IO/超时，已重试+主机轮换仍失败） */
    class Network(
        val lastHost: String,
        cause: Throwable,
    ) : NgaApiException("网络请求失败（最后尝试主机 $lastHost）", cause)
}

/** HTTP 状态错误（4xx/5xx，架构说明：错误态 + 可选浏览器打开） */
class HttpStatusException(
    val code: Int,
    val url: String,
) : NgaApiException("HTTP $code: $url")
