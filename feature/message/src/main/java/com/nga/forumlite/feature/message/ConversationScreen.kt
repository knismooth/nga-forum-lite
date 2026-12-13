package com.nga.forumlite.feature.message

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nga.forumlite.core.bbcode.BbParseCache
import com.nga.forumlite.core.bbcode.BbRenderer
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.common.ui.EmptyState
import com.nga.forumlite.core.common.ui.ErrorState
import com.nga.forumlite.core.common.ui.LoadingState
import com.nga.forumlite.core.model.MessageDetail

/**
 * 会话详情（界面规范 屏 15）：消息气泡流（**只读**）。
 * 用户决策：服务端私信服务不稳定（会话被服务端删除/通知无 id/风控可疑），
 * 本客户端去掉私信回复与发私信功能，收到的私信按系统消息同等方式只读展示。
 * 进会话自动已读（VM init 触发）。
 */
@Composable
fun ConversationScreen(viewModel: ConversationViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()

    // 顶层路由无 Scaffold：状态栏留白与主题列表页一致（statusBarsPadding）
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        when (val s = state) {
            is UiState.Loading -> LoadingState(modifier = Modifier.weight(1f))
            is UiState.Error -> ErrorState(modifier = Modifier.weight(1f), message = s.message, onRetry = viewModel::loadFirstPage)
            is UiState.Data -> {
                if (s.value.isEmpty()) {
                    EmptyState(modifier = Modifier.weight(1f), title = "暂无消息")
                } else {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(s.value, key = { it.id }) { message ->
                            MessageBubble(message)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(message: MessageDetail) {
    val isSystem = message.user.uid == "0"
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 6.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
    ) {
        Column(
            modifier = Modifier.padding(start = 40.dp),
            horizontalAlignment = Alignment.End,
        ) {
            if (!isSystem) {
                Text(
                    text = message.user.username,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                color = if (isSystem) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary,
                shape = MaterialTheme.shapes.medium,
            ) {
                // 私信内容含 HTML/BBCode 标签：正常渲染样式（表情/图片降级文本占位）
                val bubbleTextColor =
                    if (isSystem) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    }
                val rendered =
                    remember(message.content) {
                        BbRenderer.renderWithTextPlaceholders(
                            BbParseCache.parse(message.content),
                            baseColor = bubbleTextColor,
                            fontSize = 15.sp,
                        )
                    }
                Text(
                    text = rendered.annotated,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isSystem) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}
