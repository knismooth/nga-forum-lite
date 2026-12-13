package com.nga.forumlite.feature.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nga.forumlite.core.model.Post

/**
 * 楼层菜单与举报弹窗（界面规范）：
 * 长按楼层弹出——回复/引用/赞/踩/举报/复制/只看此人/跳转；举报弹窗（预定义原因 + 自定义）。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun FloorMenuSheet(
    post: Post,
    onDismiss: () -> Unit,
    onReply: (Post) -> Unit = {},
    onQuote: (Post) -> Unit = {},
    onEdit: (Post) -> Unit = {},
    isOwnPost: Boolean = false,
    onRecommend: (Post, Int) -> Unit = { _, _ -> },
    onReport: (Post) -> Unit = {},
    onCopyLink: (Post) -> Unit = {},
    onViewAuthor: (Post) -> Unit = {},
    onJump: (Post) -> Unit = {},
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            // 自己的楼层才有编辑入口（modify 动作）
            if (isOwnPost) {
                MenuRow("编辑") {
                    onEdit(post)
                    onDismiss()
                }
            }
            MenuRow("回复") {
                onReply(post)
                onDismiss()
            }
            MenuRow("引用") {
                onQuote(post)
                onDismiss()
            }
            MenuRow("赞") {
                onRecommend(post, 1)
                onDismiss()
            }
            MenuRow("踩") {
                onRecommend(post, -1)
                onDismiss()
            }
            MenuRow("举报") {
                onReport(post)
                onDismiss()
            }
            MenuRow("复制链接") {
                onCopyLink(post)
                onDismiss()
            }
            MenuRow("只看此人") {
                onViewAuthor(post)
                onDismiss()
            }
            MenuRow("跳转到该楼") {
                onJump(post)
                onDismiss()
            }
        }
    }
}

@Composable
private fun MenuRow(
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
    HorizontalDivider()
}

/** 举报弹窗（提交 / 预定义原因） */
@Composable
fun ReportDialog(
    post: Post,
    onDismiss: () -> Unit,
    onSubmit: (Post, String) -> Unit = { _, _ -> },
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "举报楼层 ${post.lou}") },
        text = {
            Column {
                listOf("广告/推广", "人身攻击", "违反版规", "色情低俗", "其他").forEach { preset ->
                    TextButton(onClick = { reason = preset }) {
                        Text(text = if (reason == preset) "● $preset" else preset)
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    placeholder = { Text(text = "举报原因（可选自定义）") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSubmit(post, reason)
                onDismiss()
            }) { Text(text = "提交") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = "取消") }
        },
    )
}
