package com.nga.forumlite.feature.post

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.nga.forumlite.core.network.spec.SpecRegistry

/** 投票配置（与 PublishViewModel.NewVoteParams 等价，可直接转换提交） */
data class VoteConfig(
    val options: List<String> = emptyList(),
    val maxChoices: Int = 1,
    val durationDays: Int = 7,
) {
    /** 转 SpecRegistry.NewVoteParams（newvote* 参数） */
    fun toNewVoteParams(): SpecRegistry.NewVoteParams =
        SpecRegistry.NewVoteParams(options, maxChoices = maxChoices, durationDays = durationDays)
}

/**
 * 投票编辑弹窗：选项动态列表输入（≥2 项）+ 多选上限选择 + 时长选择（1/3/7/30 天）。
 * 确认回调返回 [VoteConfig]；PublishScreen 经 showVoteEditor 接入。
 */
@Composable
fun VoteEditorDialog(
    onDismiss: () -> Unit,
    onConfirm: (VoteConfig) -> Unit,
    initial: VoteConfig = VoteConfig(),
) {
    val options =
        remember {
            mutableStateListOf<String>().apply {
                addAll(initial.options.takeIf { it.isNotEmpty() } ?: listOf("", ""))
            }
        }
    var maxChoices by remember { mutableStateOf(initial.maxChoices) }
    var durationDays by remember { mutableStateOf(initial.durationDays) }

    val validOptions = options.map { it.trim() }.filter { it.isNotBlank() }
    val validCount = validOptions.size
    // 多选上限随有效选项数收敛
    val effectiveMax = maxChoices.coerceIn(1, validCount.coerceAtLeast(1))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "发起投票") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // 选项动态列表（≥2 项，删除按钮保证至少留 2 行）
                options.forEachIndexed { index, text ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { options[index] = it },
                            label = { Text(text = "选项 ${index + 1}") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        if (options.size > 2) {
                            IconButton(onClick = { options.removeAt(index) }) {
                                Icon(imageVector = Icons.Filled.Close, contentDescription = "删除选项")
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { if (options.size < 20) options.add("") },
                    enabled = options.size < 20,
                ) {
                    Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                    Text(text = "添加选项")
                }

                // 多选上限（最多可选 N 项）
                Text(
                    text = "多选上限",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (n in 1..validCount.coerceAtLeast(1).coerceAtMost(8)) {
                        FilterChip(
                            selected = effectiveMax == n,
                            onClick = { maxChoices = n },
                            label = { Text(text = "$n 项") },
                        )
                    }
                }

                // 投票时长（1/3/7/30 天）
                Text(
                    text = "投票时长",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 3, 7, 30).forEach { days ->
                        FilterChip(
                            selected = durationDays == days,
                            onClick = { durationDays = days },
                            label = { Text(text = "$days 天") },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        VoteConfig(
                            options = validOptions,
                            maxChoices = effectiveMax,
                            durationDays = durationDays,
                        ),
                    )
                },
                enabled = validCount >= 2,
            ) { Text(text = "确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(text = "取消") } },
    )
}

/**
 * 投票选项行：已投状态展示 + 投票入口。
 * canMulti=true 勾选式（Checkbox），false 单选式（RadioButton）；点击整行触发 onVote。
 */
@Composable
fun VoteOptionRow(
    voteId: Long,
    optionText: String,
    voted: Boolean,
    canMulti: Boolean,
    onVote: (Long) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (voted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .border(
                    width = if (voted) 1.dp else 0.dp,
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(10.dp),
                ).clickable(onClick = { onVote(voteId) }),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canMulti) {
                Checkbox(checked = voted, onCheckedChange = { onVote(voteId) })
            } else {
                RadioButton(selected = voted, onClick = { onVote(voteId) })
            }
            Text(
                text = optionText,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(vertical = 6.dp),
            )
            if (voted) {
                Text(
                    text = "已投",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}
