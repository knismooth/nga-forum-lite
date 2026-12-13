package com.nga.forumlite.core.common.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 验收：通用三态组件与角标/横幅在 Robolectric + Compose 下可渲染。
 * （Paparazzi 截图测试待 CI 环境稳定后接入）
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class StateComponentsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun loadingState_renders() {
        compose.setContent { LoadingState(hint = "加载中…") }
        compose.onNodeWithText("加载中…").assertIsDisplayed()
    }

    @Test
    fun emptyState_rendersTitleAndHint() {
        compose.setContent { EmptyState(title = "这里空空如也", hint = "去发第一帖吧") }
        compose.onNodeWithText("这里空空如也").assertIsDisplayed()
        compose.onNodeWithText("去发第一帖吧").assertIsDisplayed()
    }

    @Test
    fun errorState_rendersRetryButton() {
        compose.setContent { ErrorState(message = "网络开小差了", onRetry = {}) }
        compose.onNodeWithText("网络开小差了").assertIsDisplayed()
        compose.onNodeWithText("重试").assertIsDisplayed()
    }

    @Test
    fun unreadBadge_capsAt99() {
        compose.setContent { UnreadBadge(count = 128) }
        compose.onNodeWithText("99+").assertIsDisplayed()
    }

    @Test
    fun unreadBadge_hiddenWhenZero() {
        compose.setContent { UnreadBadge(count = 0) }
        compose.onNodeWithText("0").assertDoesNotExist()
    }

    @Test
    fun toastBanner_rendersTitleAndSummary() {
        compose.setContent { ToastBanner(title = "新私信", summary = "来自张三的问候") }
        compose.onNodeWithText("新私信").assertIsDisplayed()
        compose.onNodeWithText("来自张三的问候").assertIsDisplayed()
    }
}
