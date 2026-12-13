package com.nga.forumlite.feature.user

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nga.forumlite.core.session.AccountInfo
import com.nga.forumlite.core.session.SessionState

/**
 * 我的页（界面规范 屏 17）：登录状态卡 + 功能入口网格
 * （收藏/浏览历史/黑名单/屏蔽词/设置，仅回调，宿主导航）。
 */
@Composable
fun UserScreen(
    onLoginClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onBlockListClick: () -> Unit = {},
    onBlockWordsClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: UserViewModel = hiltViewModel(),
) {
    val sessionState by viewModel.sessionState.collectAsState()

    val entries =
        listOf(
            UserEntry("浏览历史", Icons.Filled.History, onHistoryClick),
            UserEntry("黑名单", Icons.Filled.Block, onBlockListClick),
            UserEntry("屏蔽词", Icons.Filled.GppGood, onBlockWordsClick),
            UserEntry("设置", Icons.Filled.Settings, onSettingsClick),
        )

    LazyColumn(modifier = modifier.fillMaxSize()) {
        item {
            when (val s = sessionState) {
                is SessionState.LoggedIn ->
                    UserCard(
                        account = s.account,
                        onLoginClick = onLoginClick,
                        onLogoutClick = onLogoutClick,
                    )
                is SessionState.LoggingIn -> UserCard(account = null, hint = "登录中…")
                else -> UserCard(account = null, onLoginClick = onLoginClick)
            }
        }
        item {
            Text(
                text = "我的服务",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 15.dp, top = 20.dp, bottom = 8.dp),
            )
        }
        items(entries.chunked(2)) { rowEntries ->
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp)) {
                rowEntries.forEach { entry ->
                    EntryCell(entry = entry, modifier = Modifier.weight(1f))
                }
                repeat(2 - rowEntries.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

/** 顶部用户卡：已登录显示头像/昵称/uid；未登录显示登录按钮 */
@Composable
private fun UserCard(
    account: AccountInfo?,
    modifier: Modifier = Modifier,
    hint: String = "",
    onLoginClick: (() -> Unit)? = null,
    onLogoutClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.AccountCircle,
                contentDescription = "头像",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp),
            )
            Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                if (account != null) {
                    Text(
                        text = account.username.ifBlank { "未命名" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "UID ${account.uid}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (onLoginClick != null || onLogoutClick != null) {
                        // 横向排列：退出登录在前、账号管理在后（用户反馈布局）
                        Row {
                            if (onLogoutClick != null) {
                                TextButton(onClick = onLogoutClick) {
                                    Text(text = "退出登录", color = MaterialTheme.colorScheme.error)
                                }
                            }
                            if (onLoginClick != null) {
                                // 账号管理入口（切号：登录页账号列表点击即切换）
                                TextButton(onClick = onLoginClick) {
                                    Text(text = "账号管理")
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = hint.ifBlank { "未登录" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "登录后可同步收藏、黑名单与屏蔽词",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (account == null && onLoginClick != null) {
                Button(onClick = onLoginClick) { Text(text = "登录") }
            }
        }
    }
}

/** 功能入口单元格（两列网格） */
@Composable
private fun EntryCell(
    entry: UserEntry,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .clickable(onClick = entry.onClick)
                .padding(vertical = 14.dp, horizontal = 8.dp),
    ) {
        Icon(
            imageVector = entry.icon,
            contentDescription = entry.label,
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = entry.label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

private data class UserEntry(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)
