package com.nga.forumlite.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.common.ui.EmptyState
import com.nga.forumlite.core.common.ui.ErrorState
import com.nga.forumlite.core.common.ui.LoadingState
import com.nga.forumlite.core.model.ForumSearchItem
import com.nga.forumlite.core.model.Subject
import com.nga.forumlite.core.model.UserSearchItem

/**
 * 搜索页（界面规范 屏 9）：搜索框（B9 联想下拉）+ 历史词条流式布局（点击即搜、清空）+
 * 三 Tab 结果列表（B7 主题 / B8 版块 / U2 用户）。
 */
@Composable
fun SearchScreen(
    onTopicClick: (Long) -> Unit = {},
    onUserClick: (Long) -> Unit = {},
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val history by viewModel.history.collectAsState()
    val tab by viewModel.tab.collectAsState()
    val keyword by viewModel.keyword.collectAsState()

    // 已执行搜索的关键词（联想只在"输入中"展示，搜索后让位给结果列表）
    var searchedKeyword by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // 搜索框（IME 搜索键触发；清空按钮复位到历史视图）
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = keyword,
                onValueChange = {
                    searchedKeyword = null
                    viewModel.onKeywordChanged(it)
                },
                placeholder = { Text(text = "搜索主题 / 版块 / 用户") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions =
                    KeyboardActions(onSearch = {
                        searchedKeyword = keyword.trim()
                        viewModel.search(keyword)
                    }),
                leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (keyword.isNotBlank()) {
                        IconButton(onClick = { viewModel.onKeywordChanged("") }) {
                            Icon(imageVector = Icons.Filled.Close, contentDescription = "清空关键词")
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                searchedKeyword = keyword.trim()
                viewModel.search(keyword)
            }) { Text(text = "搜索") }
        }

        when {
            // 1) 未输入 → 历史词条
            keyword.isBlank() ->
                HistorySection(
                    history = history,
                    onSearch = viewModel::search,
                    onClear = viewModel::clearHistory,
                )
            // 2) 输入中 → 联想下拉
            keyword != searchedKeyword && suggestions.isNotEmpty() ->
                SuggestionList(
                    suggestions = suggestions,
                    onPick = { word ->
                        searchedKeyword = word
                        viewModel.search(word)
                    },
                )
            // 3) 结果 → 三 Tab
            else ->
                SearchResultArea(
                    tab = tab,
                    state = state,
                    onSetTab = viewModel::setTab,
                    onRetry = { viewModel.search(keyword) },
                    onTopicClick = onTopicClick,
                    onUserClick = onUserClick,
                )
        }
    }
}

/** 搜索历史：流式词条 + 清空（界面规范：点击词条即搜索） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistorySection(
    history: List<String>,
    onSearch: (String) -> Unit,
    onClear: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 15.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "搜索历史",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClear, enabled = history.isNotEmpty()) { Text(text = "清空") }
        }
        if (history.isEmpty()) {
            EmptyState(title = "暂无搜索历史", hint = "搜索过的关键词会出现在这里")
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                history.forEach { word ->
                    SuggestionChip(
                        onClick = { onSearch(word) },
                        label = { Text(text = word, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }
    }
}

/** 联想词下拉列表（B9：点击词条直接搜索） */
@Composable
private fun SuggestionList(
    suggestions: List<String>,
    onPick: (String) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(suggestions, key = { it }) { word ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPick(word) }
                        .padding(horizontal = 15.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = word,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider()
        }
    }
}

/** 三 Tab 结果区（B7 主题 / B8 版块 / U2 用户） */
@Composable
private fun SearchResultArea(
    tab: SearchTab,
    state: UiState<SearchResultData>,
    onSetTab: (SearchTab) -> Unit,
    onRetry: () -> Unit,
    onTopicClick: (Long) -> Unit,
    onUserClick: (Long) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 4.dp)) {
            SearchTab.entries.forEach { t ->
                TextButton(onClick = { onSetTab(t) }) {
                    Text(
                        text = t.label(),
                        color = if (tab == t) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        when (val s = state) {
            is UiState.Loading -> LoadingState(hint = "搜索中…")
            is UiState.Error -> ErrorState(message = s.message, onRetry = onRetry)
            is UiState.Data -> {
                val data = s.value
                when (tab) {
                    SearchTab.TOPIC ->
                        if (data.topics.isEmpty()) {
                            EmptyState(title = "未找到相关主题", hint = "换个关键词试试")
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(data.topics, key = { it.tid }) { subject ->
                                    TopicSearchRow(subject = subject, onClick = { onTopicClick(subject.tid) })
                                }
                            }
                        }
                    SearchTab.FORUM ->
                        if (data.forums.isEmpty()) {
                            EmptyState(title = "未找到相关版块", hint = "换个关键词试试")
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(data.forums, key = { it.fid }) { forum -> ForumSearchRow(forum) }
                            }
                        }
                    SearchTab.USER ->
                        if (data.users.isEmpty()) {
                            EmptyState(title = "未找到相关用户", hint = "换个关键词试试")
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(data.users, key = { it.uid }) { user ->
                                    UserSearchRow(user = user, onClick = { user.uid.toLongOrNull()?.let(onUserClick) })
                                }
                            }
                        }
                }
            }
        }
    }
}

/** 主题结果行（标题 + 作者/回复数，界面规范 两行式） */
@Composable
private fun TopicSearchRow(
    subject: Subject,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 15.dp, vertical = 10.dp),
    ) {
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
    HorizontalDivider()
}

/** 版块结果行（名称 + 简介） */
@Composable
private fun ForumSearchRow(forum: ForumSearchItem) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 10.dp),
    ) {
        Text(text = forum.name, style = MaterialTheme.typography.titleSmall)
        if (forum.info.isNotBlank()) {
            Text(
                text = forum.info,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    HorizontalDivider()
}

/** 用户结果行（头像 + 昵称） */
@Composable
private fun UserSearchRow(
    user: UserSearchItem,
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
        if (user.avatar.isNotBlank()) {
            AsyncImage(
                model = user.avatar,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(30.dp).clip(CircleShape),
            )
        } else {
            Spacer(modifier = Modifier.size(30.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = user.username.ifBlank { "未知用户" },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (user.group.isNotBlank()) {
                Text(
                    text = user.group,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    HorizontalDivider()
}

/** Tab 中文标签 */
private fun SearchTab.label(): String =
    when (this) {
        SearchTab.TOPIC -> "主题"
        SearchTab.FORUM -> "版块"
        SearchTab.USER -> "用户"
    }
