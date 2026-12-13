package com.nga.forumlite.feature.board

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.common.ui.EmptyState
import com.nga.forumlite.core.common.ui.ErrorState
import com.nga.forumlite.core.common.ui.LoadingState
import com.nga.forumlite.core.model.Forum

/**
 * 版块页（界面规范 屏 4）：分类 Tab + 版块列表（图标/名称/收藏星标）+ 收藏版块置顶。
 * 点击版块 → 主题列表（AppRoute.topicList(fid)）。
 */
@Composable
fun BoardScreen(
    onForumClick: (Forum) -> Unit = {},
    onFavoriteForumClick: (String) -> Unit = {},
    viewModel: BoardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val favorites by viewModel.favoriteFids.collectAsState()
    val favoriteEntries by viewModel.favoriteForums.collectAsState()

    when (val s = state) {
        is UiState.Loading -> LoadingState()
        is UiState.Error -> ErrorState(message = s.message, onRetry = viewModel::load)
        is UiState.Data -> {
            val categories = s.value.categories
            val tabNames = listOf("收藏") + categories.map { it.name }
            var selectedTabIndex by remember { mutableIntStateOf(0) }
            Column(modifier = Modifier.fillMaxSize()) {
                ScrollableTabRow(selectedTabIndex = selectedTabIndex) {
                    tabNames.forEachIndexed { index, name ->
                        Tab(
                            selected = index == selectedTabIndex,
                            onClick = { selectedTabIndex = index },
                            text = { Text(text = name) },
                        )
                    }
                }
                if (selectedTabIndex == 0) {
                    // 收藏 Tab：直接渲染 F4 条目（B1 树不含子版面，此前按树过滤导致子版面收藏不显示）
                    if (favoriteEntries.isEmpty()) {
                        EmptyState(title = "暂无收藏版面", hint = "点版块/子版面行尾的星标收藏")
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(favoriteEntries, key = { it.key }) { entry ->
                                // 行结构与版块树 ForumRow 对齐（星标用 Box+Icon，行高一致）
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { onFavoriteForumClick(entry.key) }
                                            .padding(horizontal = 15.dp, vertical = 10.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = entry.name.ifBlank { entry.key }, style = MaterialTheme.typography.titleSmall)
                                    }
                                    Box(
                                        modifier =
                                            Modifier
                                                .clickable { viewModel.toggleFavorite(entry.key) }
                                                .padding(8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = "取消收藏",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                } else {
                    // 闪退：同一版块出现在多个组（fid=428 重复）→ LazyColumn key 冲突；按 fid 去重
                    val forums =
                        categories[selectedTabIndex - 1]
                            .allForums()
                            .distinctBy { it.fid }
                            .sortedByDescending { it.fid in favorites }
                    if (forums.isEmpty()) {
                        EmptyState(title = "该分类暂无版块")
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(forums, key = { it.fid }) { forum ->
                                ForumRow(
                                    forum = forum,
                                    isFavorite = forum.fid in favorites,
                                    onFavorite = { viewModel.toggleFavorite(forum.fid) },
                                    onClick = { onForumClick(forum) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForumRow(
    forum: Forum,
    isFavorite: Boolean,
    onFavorite: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 15.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = forum.name, style = MaterialTheme.typography.titleSmall)
            if (forum.info.isNotBlank()) {
                Text(
                    text = forum.info,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Box(
            modifier =
                Modifier
                    .clickable(onClick = onFavorite)
                    .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = if (isFavorite) "取消收藏版块" else "收藏版块",
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    HorizontalDivider()
}
