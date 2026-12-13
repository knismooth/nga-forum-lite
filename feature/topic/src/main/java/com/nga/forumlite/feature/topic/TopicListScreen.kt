package com.nga.forumlite.feature.topic

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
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
import com.nga.forumlite.core.model.Subject

/**
 * 主题列表（界面规范 屏 5）：主题流 + 排序切换 + 置顶/热帖 Tab + 已读置灰 + 屏蔽词折叠。
 * 列表项两行式（标题主行 + 元信息副行，界面规范）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicListScreen(
    onTopicClick: (Long) -> Unit = {},
    onSubForumClick: (String) -> Unit = {},
    onPublishNew: () -> Unit = {},
    viewModel: TopicListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val sort by viewModel.sortMode.collectAsState()
    val tab by viewModel.tab.collectAsState()
    val favoriteFids by viewModel.favoriteFids.collectAsState()
    val refreshing by viewModel.refreshing.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            // 排序 + 页签行：横向滚动、去默认按钮（NGA 仅两种排序）
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 15.dp, vertical = 4.dp),
            ) {
                // 页签在前：全部/置顶/热帖/子版面；排序在后：最新回复/发帖时间（默认最新回复亮起）
                listOf(
                    TopicTab.ALL to "全部",
                    TopicTab.TOPPED to "置顶",
                    TopicTab.HOT to "热帖",
                    TopicTab.SUBFORUM to "子版面",
                ).forEach { (t, label) ->
                    TextButton(onClick = { viewModel.setTab(t) }) {
                        Text(
                            text = label,
                            color = if (tab == t) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(onClick = { viewModel.setSort(SortMode.LAST_POST_DESC) }) {
                    Text(
                        text = "最新回复",
                        color =
                            if (sort ==
                                SortMode.LAST_POST_DESC
                            ) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
                TextButton(onClick = { viewModel.setSort(SortMode.POST_DATE_DESC) }) {
                    Text(
                        text = "发帖时间",
                        color =
                            if (sort ==
                                SortMode.POST_DATE_DESC
                            ) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when (val s = state) {
                    is UiState.Loading -> LoadingState()
                    is UiState.Error -> ErrorState(message = s.message, onRetry = viewModel::loadFirstPage)
                    is UiState.Data -> {
                        if (s.value.tab == TopicTab.SUBFORUM) {
                            // 子版面列表（点击进入子版面主题流；星标收藏与版块树同源 F4/F5/F6）
                            if (s.value.subForums.isEmpty()) {
                                EmptyState(title = "该版块没有子版面")
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    items(s.value.subForums, key = { it.fid }) { sub ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onSubForumClick(sub.fid) }
                                                    .padding(start = 15.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = sub.displayName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                )
                                                if (sub.info.isNotBlank()) {
                                                    Text(
                                                        text = sub.info,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { viewModel.toggleFavorite(sub.fid) }) {
                                                Icon(
                                                    imageVector =
                                                        if (sub.fid in favoriteFids) {
                                                            Icons.Filled.Star
                                                        } else {
                                                            Icons.Outlined.StarBorder
                                                        },
                                                    contentDescription = "收藏",
                                                    tint =
                                                        if (sub.fid in favoriteFids) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                )
                                            }
                                        }
                                        HorizontalDivider()
                                    }
                                }
                            }
                        } else if (s.value.subjects.isEmpty()) {
                            EmptyState(title = "该版块暂无主题", hint = "去发第一帖吧")
                        } else {
                            val listState = rememberLazyListState()
                            // 滑到底自动加载更多（页面完全滑到最后为触发条件）
                            LaunchedEffect(listState, s.value.hasMore) {
                                snapshotFlow {
                                    val last =
                                        listState.layoutInfo.visibleItemsInfo
                                            .lastOrNull()
                                            ?.index ?: -1
                                    last >= listState.layoutInfo.totalItemsCount - 2
                                }.collect { atEnd ->
                                    if (atEnd && s.value.hasMore) viewModel.loadMore()
                                }
                            }
                            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                                items(s.value.subjects, key = { it.tid }) { subject ->
                                    SubjectRow(
                                        subject = subject,
                                        read = subject.tid in s.value.readTids,
                                        onClick = {
                                            viewModel.markRead(subject.tid)
                                            onTopicClick(subject.tid)
                                        },
                                    )
                                }
                                if (s.value.hasMore) {
                                    item {
                                        Box(modifier = Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 发帖入口（发新主题）
        FloatingActionButton(
            onClick = onPublishNew,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) {
            Icon(imageVector = Icons.Filled.Edit, contentDescription = "发帖")
        }
    }
}

@Composable
private fun SubjectRow(
    subject: Subject,
    read: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 15.dp, vertical = 10.dp),
    ) {
        Row {
            // 类型标签（界面规范 紧凑徽标）
            if (subject.isLocked) BadgeText("锁定")
            if (subject.hasAttachment) BadgeText("附件")
            if (subject.isCollection) BadgeText("合集")
            Text(
                text = subject.subject,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (subject.isBold || !read) FontWeight.Bold else FontWeight.Normal,
                color = if (read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text =
                buildString {
                    // 顺序：发帖人 · 回复数 · 最后回复人 · 最后回复时间（用户指定）
                    append(subject.author)
                    append(" · 回复 ${subject.replies}")
                    if (subject.lastposter.isNotBlank() && subject.lastposter != subject.author) {
                        append(" · ${subject.lastposter}")
                    }
                    if (subject.lastpost > 0) {
                        append(" · ${formatEpoch(subject.lastpost)}")
                    }
                },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    HorizontalDivider()
}

/** epoch 秒 → "MM-dd HH:mm"（B3 lastpost 为 epoch 秒） */
private fun formatEpoch(epochSeconds: Long): String =
    java.text
        .SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
        .format(java.util.Date(epochSeconds * 1000))

@Composable
private fun BadgeText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(end = 6.dp),
    )
}
