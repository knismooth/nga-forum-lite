package com.nga.forumlite.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.model.LoginDataBean
import com.nga.forumlite.core.model.NgaJson
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.crypto.PasswordCrypto
import com.nga.forumlite.core.network.spec.SpecRegistry
import com.nga.forumlite.core.session.AccountInfo
import com.nga.forumlite.core.session.LoginChannel
import com.nga.forumlite.core.session.LoginError
import com.nga.forumlite.core.session.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import javax.inject.Inject

/**
 * 认证（登录 / 切号）：
 * - WebView 主链路：登录页 Cookie 提取 access_uid/access_token → iflogin 确认 → 会话落地；
 * - 原生备链路：邮箱密码（PasswordCrypto）→ nuke login；
 * - 多账号切换（iflogin + 占位 trackid）与登出。
 */
@HiltViewModel
class AuthViewModel
    @Inject
    constructor(
        private val api: NgaApiClient,
        private val sessionManager: SessionManager,
    ) : ViewModel() {
        /** 登录结果事件（成功/失败，一次性） */
        private val _events = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 2)
        val events: SharedFlow<AuthEvent> = _events.asSharedFlow()

        val accounts = sessionManager.accounts()

        /** WebView 登录成功后：提取到的 Cookie → iflogin 确认（主链路） */
        fun confirmWebViewLogin(
            uid: String,
            token: String,
            username: String = "",
            avatar: String = "",
        ) {
            if (uid.isBlank() || token.isBlank()) {
                _events.tryEmit(AuthEvent.Error(LoginError(-1, "未获取到登录凭据，请重试")))
                return
            }
            // 页面 loginSuccess 桥回传的凭据即权威会话（服务端 iflogin 仅用于切号）；
            // 登录后调 nuke.php iflogin 会挂起无响应——直接落地与服务端行为一致
            viewModelScope.launch {
                sessionManager.beginLogin(LoginChannel.WEBVIEW)
                sessionManager.loginSuccess(
                    LoginDataBean(uid = uid, token = token, username = username, avatar = avatar),
                    LoginChannel.WEBVIEW,
                )
                _events.tryEmit(AuthEvent.Success)
            }
        }

        /** 原生邮箱密码登录（备链路） */
        fun nativeLogin(
            email: String,
            password: String,
        ) {
            viewModelScope.launch {
                sessionManager.beginLogin(LoginChannel.NATIVE)
                try {
                    val passwordEnc = PasswordCrypto.encrypt(password)
                    val spec = SpecRegistry.loginByEmail(email, passwordEnc)
                    val json = api.executeJson(spec)
                    // 登录响应：result 为数组，result[0] 为 LoginDataBean（接口参考）
                    val list =
                        (json as? kotlinx.serialization.json.JsonArray)
                            ?.mapNotNull { runCatching { NgaJson.decodeFromString(LoginDataBean.serializer(), it.toString()) }.getOrNull() }
                            ?: emptyList()
                    val login = list.firstOrNull()
                    if (login == null) {
                        sessionManager.loginFailed(-3, "登录失败，请检查邮箱与密码")
                        _events.tryEmit(AuthEvent.Error(LoginError(-3, "登录失败，请检查邮箱与密码")))
                        return@launch
                    }
                    sessionManager.loginSuccess(login, LoginChannel.NATIVE)
                    _events.tryEmit(AuthEvent.Success)
                } catch (e: NgaApiException) {
                    sessionManager.loginFailed(e.code(), e.message ?: "登录失败")
                    _events.tryEmit(AuthEvent.Error(LoginError(e.code(), e.message ?: "登录失败")))
                }
            }
        }

        /** 多账号切换：本地账号选号 → iflogin（占位 trackid 被服务端接受） */
        fun switchAccount(account: AccountInfo) {
            viewModelScope.launch {
                sessionManager.beginLogin(LoginChannel.QUICK_SWITCH)
                try {
                    val json =
                        api.executeJson(
                            SpecRegistry.ifLogin(account.uid, sessionManager.tokenFor(account.uid) ?: "", device = "forum-lite-device"),
                        )
                    println("NgaApi: switchAccount iflogin resp: ${json.toString().take(300)}")
                    val login = parseLoginFromIfLogin(json)
                    if (login != null) {
                        sessionManager.switchAccount(login)
                        _events.tryEmit(AuthEvent.Success)
                    } else {
                        _events.tryEmit(AuthEvent.Error(LoginError(-2, "切换失败，请重新登录该账号")))
                    }
                } catch (e: NgaApiException) {
                    println("NgaApi: switchAccount error: ${e.message}")
                    sessionManager.loginFailed(e.code(), e.message ?: "切换失败")
                    val apiError = e as? NgaApiException.ApiError
                    val msg =
                        if (e.message?.contains("SESSION TIMEOUT") == true || apiError?.code == 1) {
                            "该账号登录已过期，请使用 NGA 账号重新登录"
                        } else {
                            e.message ?: "切换失败"
                        }
                    _events.tryEmit(AuthEvent.Error(LoginError(e.code(), msg)))
                }
            }
        }

        fun logout() {
            viewModelScope.launch {
                try {
                    api.executeJson(SpecRegistry.logout())
                } catch (e: NgaApiException) {
                    // 服务端登出失败也继续本地清理
                }
                // removeLocal=false：保留本地账号记录（登录页可一键重登；反馈退出后账号列表丢失）
                sessionManager.logout(removeLocal = false)
            }
        }

        /** iflogin 响应结构宽松解析：result 数组取第一项，或 result 直接为对象 */
        private fun parseLoginFromIfLogin(json: kotlinx.serialization.json.JsonElement): LoginDataBean? {
            val array = json as? kotlinx.serialization.json.JsonArray
            val candidates = array?.toList() ?: listOf(json)
            return candidates.firstNotNullOfOrNull { element ->
                if (element is JsonObject) {
                    runCatching { NgaJson.decodeFromString(LoginDataBean.serializer(), element.toString()) }
                        .getOrNull()
                        ?.takeIf { it.uid.isNotBlank() && it.token.isNotBlank() }
                } else {
                    null
                }
            }
        }

        private fun NgaApiException.code(): Int =
            when (this) {
                is NgaApiException.ApiError -> code
                is NgaApiException.SessionExpired -> 12
                is NgaApiException.RiskControl -> 521
                is NgaApiException.Network -> -1
                is com.nga.forumlite.core.network.HttpStatusException -> code
            }
    }

sealed interface AuthEvent {
    data object Success : AuthEvent

    data class Error(
        val error: LoginError,
    ) : AuthEvent
}
