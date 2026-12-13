package com.nga.forumlite.feature.user

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nga.forumlite.core.common.ui.EmptyState

/**
 * 屏蔽词（界面规范 屏 21）：词列表编辑（增删）+ 云同步（BL4/BL5）。
 */
@Composable
fun BlockWordsScreen(
    modifier: Modifier = Modifier,
    viewModel: BlockWordsViewModel = hiltViewModel(),
) {
    val words by viewModel.words.collectAsState()
    val syncing by viewModel.syncing.collectAsState()
    val notice by viewModel.notice.collectAsState()
    var draft by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        // 标题 + 云同步
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 15.dp, end = 4.dp, top = 8.dp),
        ) {
            Text(
                text = "屏蔽词",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = viewModel::saveToCloud, enabled = !syncing) {
                if (syncing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp))
                    Text(text = " 同步中…", modifier = Modifier.padding(start = 4.dp))
                } else {
                    Text(text = "云同步")
                }
            }
        }
        if (notice != null) {
            Text(
                text = notice ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 2.dp),
            )
        }
        // 添加词条
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp),
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text(text = "输入要屏蔽的词") },
            )
            Button(
                onClick = {
                    viewModel.addWord(draft)
                    draft = ""
                },
                enabled = draft.isNotBlank(),
                modifier = Modifier.padding(start = 8.dp),
            ) { Text(text = "添加") }
        }

        if (words.isEmpty()) {
            EmptyState(title = "暂无屏蔽词", hint = "添加词条后点击右上角云同步")
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(words, key = { it }) { word ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(start = 15.dp, end = 4.dp),
                    ) {
                        Text(
                            text = word,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { viewModel.removeWord(word) }) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "删除 $word",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 15.dp))
                }
            }
        }
    }
}
