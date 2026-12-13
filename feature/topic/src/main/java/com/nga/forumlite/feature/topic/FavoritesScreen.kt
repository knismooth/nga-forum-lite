package com.nga.forumlite.feature.topic

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.common.ui.EmptyState
import com.nga.forumlite.core.common.ui.ErrorState
import com.nga.forumlite.core.common.ui.LoadingState
import com.nga.forumlite.core.model.Subject
import kotlinx.coroutines.delay

/**
 * 收藏页（界面规范 屏 11）：收藏内搜索（F14）+ 收藏夹 Tab（F8，新建/改名/删除 F9-11）+
 * 主题收藏列表（F1，夹内移动 F12 / 移出 F13 + 收藏/取消 F2/F3）。
 */
@Composable
fun FavoritesScreen(
    onTopicClick: (Long) -> Unit = {},
    viewModel: FavoritesViewModel = hiltViewModel(),
) {
    val folders by viewModel.folders.collectAsState()
    val topicsState by viewModel.topics.collectAsState()
    val currentFolder by viewModel.currentFolder.collectAsState()
    val searchKeyword by viewModel.searchKeyword.collectAsState()
    val toast by viewModel.toast.collectAsState()

    var searchText by remember { mutableStateOf("") }
    var newFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FavorFolder?>(null) }
    var deleteTarget by remember { mutableStateOf<FavorFolder?>(null) }
    var moveTargetTid by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2000)
            viewModel.consumeToast()
        }
    }

    val selectedFolder = folders.firstOrNull { it.folder == currentFolder }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        // 收藏内搜索（F14）
        OutlinedTextField(
            value = searchText,
            onValueChange = {
                searchText = it
                viewModel.onSearchChanged(it)
            },
            placeholder = { Text(text = "搜索我的收藏") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { viewModel.onSearchChanged(searchText) }),
            leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (searchText.isNotBlank()) {
                    IconButton(onClick = {
                        searchText = ""
                        viewModel.onSearchChanged("")
                    }) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = "清空搜索")
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp),
        )

        // 收藏夹 Tab（F8）+ 新建（F9）
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 15.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = currentFolder.isEmpty(),
                onClick = { viewModel.selectFolder("") },
                label = { Text(text = "全部") },
            )
            folders.forEach { folder ->
                FilterChip(
                    selected = currentFolder == folder.folder,
                    onClick = { viewModel.selectFolder(folder.folder) },
                    label = {
                        Text(
                            text = folder.topicCount.ifBlank { null }?.let { "${folder.name} ($it)" } ?: folder.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
            IconButton(onClick = { newFolderDialog = true }) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = "新建收藏夹")
            }
        }

        // 选中收藏夹的操作（改名 F10 / 删除 F11）
        if (selectedFolder != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = selectedFolder.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(onClick = { renameTarget = selectedFolder }) { Text(text = "改名") }
                TextButton(onClick = { deleteTarget = selectedFolder }) { Text(text = "删除") }
            }
        }

        // 操作提示
        toast?.let { message ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 4.dp),
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // 主题收藏列表（F1 / F14 搜索结果）
        when (val s = topicsState) {
            is UiState.Loading -> LoadingState(hint = "加载中…")
            is UiState.Error ->
                ErrorState(message = s.message, onRetry = {
                    if (searchKeyword.isBlank()) viewModel.loadTopics() else viewModel.onSearchChanged(searchKeyword)
                })
            is UiState.Data -> {
                if (s.value.isEmpty()) {
                    EmptyState(
                        title = if (searchKeyword.isNotBlank()) "没有搜到相关收藏" else "暂无收藏",
                        hint = if (searchKeyword.isBlank()) "去主题页点星标收藏吧" else null,
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(s.value, key = { it.tid }) { subject ->
                            FavoriteTopicRow(
                                subject = subject,
                                showFolderActions = currentFolder.isNotEmpty(),
                                onOpen = { onTopicClick(subject.tid) },
                                onToggleFavorite = { viewModel.toggleFavorite(subject.tid) },
                                onMove = { moveTargetTid = subject.tid },
                                onRemove = { viewModel.removeFromFavorites(subject.tid) },
                            )
                        }
                    }
                }
            }
        }
    }

    // 新建收藏夹（F9）
    if (newFolderDialog) {
        NameInputDialog(
            title = "新建收藏夹",
            confirmLabel = "新建",
            onDismiss = { newFolderDialog = false },
            onConfirm = { name ->
                viewModel.createFolder(name)
                newFolderDialog = false
            },
        )
    }

    // 改名收藏夹（F10）
    renameTarget?.let { folder ->
        NameInputDialog(
            title = "改名收藏夹",
            initial = folder.name,
            confirmLabel = "保存",
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                viewModel.renameFolder(folder.folder, name)
                renameTarget = null
            },
        )
    }

    // 删除收藏夹（F11）
    deleteTarget?.let { folder ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(text = "删除收藏夹") },
            text = { Text(text = "确定删除收藏夹「${folder.name}」吗？夹内主题不会从收藏中移除。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteFolder(folder.folder)
                    deleteTarget = null
                }) { Text(text = "删除") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(text = "取消") } },
        )
    }

    // 移动到收藏夹（F12）
    moveTargetTid?.let { tid ->
        MoveDialog(
            folders = folders.filter { it.folder != currentFolder },
            onDismiss = { moveTargetTid = null },
            onPick = { folder ->
                viewModel.moveToFolder(tid, folder.folder)
                moveTargetTid = null
            },
        )
    }
}

/** 收藏主题行：标题/作者/回复数 + 收藏星标（F2/F3）+ 夹内移动（F12）/ 移出（F13） */
@Composable
private fun FavoriteTopicRow(
    subject: Subject,
    showFolderActions: Boolean,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMove: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(horizontal = 15.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = subject.subject,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (subject.isBold) FontWeight.Bold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${subject.author} · 回复 ${subject.replies} · ${subject.lastpost}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = "取消收藏",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        if (showFolderActions) {
            IconButton(onClick = onMove) {
                Icon(
                    imageVector = Icons.Filled.DriveFileMove,
                    contentDescription = "移动到收藏夹",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "移出收藏夹",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    HorizontalDivider()
}

/** 名称输入对话框（新建 F9 / 改名 F10 共用） */
@Composable
private fun NameInputDialog(
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    initial: String = "",
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(text = "收藏夹名称") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
            ) { Text(text = confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(text = "取消") } },
    )
}

/** 移动到收藏夹对话框（F12 目标选择） */
@Composable
private fun MoveDialog(
    folders: List<FavorFolder>,
    onDismiss: () -> Unit,
    onPick: (FavorFolder) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "移动到收藏夹") },
        text = {
            Column {
                if (folders.isEmpty()) {
                    Text(
                        text = "没有其他收藏夹，请先新建一个",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                folders.forEach { folder ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(folder) }
                                .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CreateNewFolder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(text = "取消") } },
    )
}
