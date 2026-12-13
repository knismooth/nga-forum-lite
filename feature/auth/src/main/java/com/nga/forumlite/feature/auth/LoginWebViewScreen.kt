package com.nga.forumlite.feature.auth

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import com.nga.forumlite.core.network.HostManager
import com.nga.forumlite.core.session.SessionState
import dagger.hilt.android.EntryPointAccessors

/**
 * 登录 WebView（主链路 / 界面规范 屏 3）：
 * 打开服务端 `nuke/account.html?login`（注入宿主 UA），页面成功后从 CookieManager 提取
 * access_uid/access_token → iflogin 确认 → 会话落地（架构说明）。
 * 注入一致 ngaObj 最小面桥（登录页 Android 分支必需，缺桥 JS 崩溃白屏；
 * 见 对 架构说明 的偏差记录）。不读取密码字段。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginWebViewScreen(
    host: String = HostManager.DEFAULT_HOST,
    onLoginSuccess: () -> Unit = {},
    onError: (String) -> Unit = {},
    viewModel: AuthViewModel = hiltViewModel(),
) {
    // Hilt EntryPoint：桥需要当前会话（currentUid/currentToken）
    val appContext = LocalContext.current.applicationContext
    val sessionManager =
        remember {
            EntryPointAccessors.fromApplication(appContext, AuthEntryPoint::class.java).sessionManager()
        }
    val loginUrl = "https://$host/nuke/account.html?login"
    val darkTheme = isSystemInDarkTheme() // 供 JS 桥使用（factory 非 Composable 上下文）
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is AuthEvent.Success -> onLoginSuccess()
                is AuthEvent.Error -> {
                    loading = false
                    onError(event.error.msg)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    // 服务端登录页 Android 分支依赖 ngaObj 桥（缺桥则 JS 崩溃白屏）：
                    // __getDataFromApp('style') → window.ngaObj.doAction(n,a)。只实现最小面，不读取密码字段。
                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun doAction(
                                action: String?,
                                data: String?,
                            ): String =
                                try {
                                    when (action) {
                                        "style" -> if (darkTheme) "night" else "day"
                                        "appid" -> "1010"
                                        // 隐私最小化：设备指纹用固定占位符（架构说明）
                                        "deviceid" -> "forumlite-device"
                                        "trackid" -> "imei\t\t\tsuuid\t\t"
                                        "checksum" -> {
                                            val uid = data?.let { Regex(""""uid":(\d+)""").find(it)?.groupValues?.get(1) } ?: ""
                                            com.nga.forumlite.core.network.crypto.ClientChecksum.checksum(
                                                uid,
                                                System.currentTimeMillis() / 1000,
                                            )
                                        }
                                        "currentUid" -> sessionManager.uid()
                                        "currentUsername" ->
                                            (sessionManager.state.value as? SessionState.LoggedIn)?.account?.username ?: ""
                                        "currentToken" -> sessionManager.token()
                                        "userAgent" -> settings.userAgentString
                                        "loginSuccess" -> {
                                            // 页面通过桥回传登录凭据（客户端同款通道；Cookie 提取作为兜底）。
                                            // JS 侧 JSON 中文字段为 \uXXXX 转义形态——正则提取后需解码（反馈显示转义码）。
                                            val uid = data?.let { Regex(""""uid":(\d+)""").find(it)?.groupValues?.get(1) } ?: ""
                                            val token = data?.let { Regex(""""token":"([^"]+)"""").find(it)?.groupValues?.get(1) } ?: ""
                                            val username =
                                                data
                                                    ?.let { Regex(""""username":"([^"]+)"""").find(it)?.groupValues?.get(1) }
                                                    ?.let { unescapeJson(it) } ?: ""
                                            val avatar = data?.let { Regex(""""avatar":"([^"]*)"""").find(it)?.groupValues?.get(1) } ?: ""
                                            Log.d("WebConsole", "loginSuccess uid=$uid username=$username")
                                            if (uid.isNotBlank() && token.isNotBlank()) {
                                                viewModel.confirmWebViewLogin(uid, token, username, avatar)
                                            }
                                            ""
                                        }
                                        else -> {
                                            Log.d("WebConsole", "ngaObj.doAction: $action data=$data")
                                            ""
                                        }
                                    }
                                } catch (e: Throwable) {
                                    Log.e("WebConsole", "桥异常 action=$action", e)
                                    ""
                                }
                        },
                        "ngaObj",
                    )
                    webChromeClient =
                        object : WebChromeClient() {
                            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                                // 登录页 JS 报错进 logcat（诊断白屏：adb logcat -s WebConsole）
                                Log.d("WebConsole", "登录页JS[${message.messageLevel()}]: ${message.message()}")
                                return true
                            }
                        }
                    // 注入宿主 UA（架构说明：仅 UA 与公共 Cookie，无 JS 桥）
                    settings.userAgentString = settings.userAgentString + " Nga_Official/90967"
                    CookieManager.getInstance().setAcceptCookie(true)
                    webViewClient =
                        object : WebViewClient() {
                            override fun onPageFinished(
                                view: WebView?,
                                url: String?,
                            ) {
                                super.onPageFinished(view, url)
                                loading = false
                                if (url == null) return
                                // 登录成功页 → 提取 Cookie → iflogin 确认
                                val cookies = CookieManager.getInstance().getCookie(url) ?: ""
                                val uid = extract(cookies, "access_uid")
                                val token = extract(cookies, "access_token")
                                if (uid.isNotBlank() && token.isNotBlank()) {
                                    viewModel.confirmWebViewLogin(uid, token)
                                }
                            }

                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: Bitmap?,
                            ) {
                                super.onPageStarted(view, url, favicon)
                                loading = true
                            }
                        }
                    loadUrl(loginUrl)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        }
        error?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.TopCenter).padding(16.dp),
            )
        }
    }
}

/** 从 Cookie 串提取键值 */
private fun extract(
    cookies: String,
    key: String,
): String =
    cookies
        .split(";")
        .mapNotNull { part ->
            val pair = part.trim().split("=", limit = 2)
            if (pair.size == 2 && pair[0] == key) pair[1] else null
        }.firstOrNull()
        ?: ""

/** JS JSON 字符串的 \uXXXX 转义解码（WebView 桥中文字段，反馈显示转义码） */
private fun unescapeJson(text: String): String =
    Regex("""\\u([0-9a-fA-F]{4})""").replace(text) { m ->
        m.groupValues[1]
            .toInt(16)
            .toChar()
            .toString()
    }
