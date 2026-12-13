package com.nga.forumlite.feature.topic

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 文章页（界面规范 屏 9）：read.php HTML 渲染（WebView）+ 日/夜 CSS + 图片 Referer。
 * CSS 资源：assets/css/style.css（日间）/ style.night.css（夜间，接口参考）。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ArticleScreen(
    tid: Long,
    dark: Boolean = isSystemInDarkTheme(),
) {
    var loading by remember { mutableStateOf(true) }
    val articleUrl = "https://bbs.ngabbs.com/read.php?tid=$tid"

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    // WebView UA 后缀（接口参考）
                    settings.userAgentString = settings.userAgentString + " Nga_ForumLite/0.1.0"
                    webViewClient =
                        object : WebViewClient() {
                            override fun onPageFinished(
                                view: WebView?,
                                url: String?,
                            ) {
                                super.onPageFinished(view, url)
                                loading = false
                                // 日/夜 CSS 切换（style.night.css + 图片降亮由 CSS 处理）
                                if (dark) {
                                    val css =
                                        """
                                        (function() {
                                          var links = document.querySelectorAll('link[rel=stylesheet]');
                                          for (var i = 0; i < links.length; i++) {
                                            if (links[i].href.indexOf('style.css') > -1) {
                                              var n = document.createElement('link');
                                              n.rel = 'stylesheet';
                                              n.href = links[i].href.replace('style.css', 'style.night.css');
                                              document.head.appendChild(n);
                                            }
                                          }
                                        })();
                                        """.trimIndent()
                                    view?.evaluateJavascript(css, null)
                                }
                            }
                        }
                    loadUrl(articleUrl)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        }
    }
}
