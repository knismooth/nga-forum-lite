package com.nga.forumlite.feature.message

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nga.forumlite.core.bbcode.BbParseCache
import com.nga.forumlite.core.bbcode.BbRenderer
import com.nga.forumlite.core.bbcode.plainText
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.common.ui.EmptyState
import com.nga.forumlite.core.common.ui.ErrorState
import com.nga.forumlite.core.common.ui.LoadingState
import com.nga.forumlite.core.model.NotificationObj

/**
 * 消息中心（界面规范 屏 14）：私信会话 | 系统通知 两 Tab。
 * 未读加粗；通知时间倒序、未读圆点、单删/全读（架构说明）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageScreen(
    onDialogueClick: (Long) -> Unit = {},
    onTopicClick: (Long, Long) -> Unit = { _, _ -> },
    viewModel: MessageViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val dialogues by viewModel.dialogues.collectAsState()
    val notifications by viewModel.notifications.collectAsState()
    var tabIndex by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text(text = "私信") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text(text = "系统通知") })
        }
        when (val s = state) {
            is UiState.Loading -> LoadingState()
            is UiState.Error -> ErrorState(message = s.message, onRetry = viewModel::refresh)
            is UiState.Data -> {
                if (tabIndex == 0) {
                    if (dialogues.isEmpty()) {
                        EmptyState(title = "暂无私信", hint = "点击会话进入对话")
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(dialogues, key = { it.did }) { d ->
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { onDialogueClick(d.did) }
                                            .padding(horizontal = 15.dp, vertical = 10.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = d.fromUsername.ifBlank { "系统" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (d.unread > 0) FontWeight.Bold else FontWeight.Normal,
                                        )
                                        Text(
                                            text = d.lastMsg,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                    if (d.unread > 0) {
                                        Text(
                                            text = d.unread.toString(),
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                } else {
                    // 系统通知（时间倒序 + 未读圆点 + 全读/单删）
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp)) {
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = viewModel::markAllNotificationsRead) { Text(text = "全部已读") }
                    }
                    if (notifications.isEmpty()) {
                        EmptyState(title = "暂无系统通知")
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(notifications, key = { it.key }) { n ->
                                // 点击：标已读 + 私信类通知跳转对应会话；长按：删除（单条删除入口）
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    viewModel.markNotificationRead(n.key)
                                                    // 回复类通知跳对应帖子楼层（tid, pid）；私信类跳会话
                                                    n.targetTopic()?.let { (tid, pid) ->
                                                        onTopicClick(tid, pid)
                                                    } ?: run {
                                                        val targetDid = n.aboutId.toLongOrNull()
                                                        if (
                                                            targetDid != null &&
                                                            (
                                                                n.type == NotificationObj.TYPE_NEW_MESSAGE ||
                                                                    n.type == NotificationObj.TYPE_MESSAGE_REPLY
                                                            )
                                                        ) {
                                                            onDialogueClick(targetDid)
                                                        }
                                                    }
                                                },
                                                onLongClick = { viewModel.deleteNotification(n.key) },
                                            ).padding(horizontal = 15.dp, vertical = 10.dp),
                                ) {
                                    if (!n.read) {
                                        Text(
                                            text = "● ",
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = remember(n.title) { BbParseCache.parse(n.title).plainText() },
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (!n.read) FontWeight.Bold else FontWeight.Normal,
                                        )
                                        if (n.content.isNotBlank()) {
                                            // 系统消息含 HTML/BBCode 标签：正常渲染样式（表情/图片降级文本占位）
                                            val contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            val rendered =
                                                remember(n.content) {
                                                    BbRenderer.renderWithTextPlaceholders(
                                                        BbParseCache.parse(n.content),
                                                        baseColor = contentColor,
                                                        fontSize = 12.sp,
                                                    )
                                                }
                                            Text(
                                                text = rendered.annotated,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}
