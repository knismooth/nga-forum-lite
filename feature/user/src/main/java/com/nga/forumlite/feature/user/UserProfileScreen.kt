package com.nga.forumlite.feature.user

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.common.ui.EmptyState
import com.nga.forumlite.core.common.ui.ErrorState
import com.nga.forumlite.core.common.ui.LoadingState
import com.nga.forumlite.core.model.Post
import com.nga.forumlite.core.model.Subject
import com.nga.forumlite.core.model.UserInfoDataBean

/**
 * 用户主页（界面规范 屏 8）：资料（U1）/ 主题（U3）/ 回复（U4）三 Tab。
 * 本人主页提供编辑签名：ModalBottomSheet（U6 预填 → U5 提交）。
 */
@Composable
fun UserProfileScreen(
    modifier: Modifier = Modifier,
    viewModel: UserProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val isSelf by viewModel.isSelf.collectAsState()
    var tabIndex by remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text(text = "资料") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text(text = "主题") })
            Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text(text = "回复") })
        }
        when (val s = state) {
            is UiState.Loading -> LoadingState()
            is UiState.Error -> ErrorState(message = s.message, onRetry = viewModel::loadProfile)
            is UiState.Data ->
                when (tabIndex) {
                    0 -> ProfileTab(user = s.value.user, isSelf = isSelf, viewModel = viewModel)
                    1 -> SubjectTab(subjects = s.value.subjects, viewModel = viewModel)
                    else -> ReplyTab(replys = s.value.replys, viewModel = viewModel)
                }
        }
    }
}

// ---------- 资料 Tab ----------

@Composable
private fun ProfileTab(
    user: UserInfoDataBean,
    isSelf: Boolean,
    viewModel: UserProfileViewModel,
) {
    var showSignatureEditor by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Filled.AccountCircle,
            contentDescription = "头像",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp).padding(top = 20.dp),
        )
        Text(
            text = user.username.ifBlank { "未命名" },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = "UID ${user.uid}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "注册日期：${user.regdate.ifBlank { "未知" }}",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            text = "发帖数：${user.posts}",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (user.signature.isNotBlank()) {
            Text(
                text = "签名",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 14.dp),
            )
            Text(
                text = user.signature,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }
        if (isSelf) {
            TextButton(onClick = { showSignatureEditor = true }) {
                Text(text = "编辑签名")
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showSignatureEditor) {
        SignatureEditSheet(
            viewModel = viewModel,
            onDismiss = { showSignatureEditor = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignatureEditSheet(
    viewModel: UserProfileViewModel,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val saveError by viewModel.saveError.collectAsState()
    val saving by viewModel.saving.collectAsState()

    // U6 读取现有签名预填编辑框
    LaunchedEffect(viewModel.uid) {
        viewModel.fetchSignature { text -> draft = text }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding(),
        ) {
            Text(
                text = "编辑签名",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                enabled = !saving,
                placeholder = { Text(text = "输入签名内容") },
            )
            if (saveError != null) {
                Text(
                    text = saveError ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss, enabled = !saving) { Text(text = "取消") }
                Button(
                    onClick = { viewModel.updateSignature(draft) { onDismiss() } },
                    enabled = draft.isNotBlank() && !saving,
                    modifier = Modifier.padding(start = 8.dp),
                ) { Text(text = "保存") }
            }
        }
    }
}

// ---------- 主题 Tab ----------

@Composable
private fun SubjectTab(
    subjects: List<Subject>,
    viewModel: UserProfileViewModel,
) {
    if (subjects.isEmpty()) {
        EmptyState(title = "暂无主题", hint = "该用户还没有发过主题")
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(subjects, key = { it.tid }) { subject ->
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 15.dp, vertical = 10.dp),
            ) {
                Text(
                    text = subject.subject.ifBlank { "无标题" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${subject.author} · 回复 ${subject.replies} · ${subject.lastpost}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            HorizontalDivider()
        }
        item {
            TextButton(
                onClick = viewModel::loadMoreSubjects,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(text = "加载更多") }
        }
    }
}

// ---------- 回复 Tab ----------

@Composable
private fun ReplyTab(
    replys: List<Post>,
    viewModel: UserProfileViewModel,
) {
    if (replys.isEmpty()) {
        EmptyState(title = "暂无回复", hint = "该用户还没有回复过")
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(replys, key = { it.pid }) { post ->
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 15.dp, vertical = 10.dp),
            ) {
                Text(
                    text = post.subject.ifBlank { "回复" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = post.content,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    text = "${post.author.username} · ${post.postdate}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            HorizontalDivider()
        }
        item {
            TextButton(
                onClick = viewModel::loadMoreReplys,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(text = "加载更多") }
        }
    }
}
