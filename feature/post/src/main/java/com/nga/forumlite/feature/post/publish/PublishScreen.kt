package com.nga.forumlite.feature.post.publish

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.nga.forumlite.core.bbcode.BbEmojiRegistry
import java.io.File

/**
 * 发帖页（界面规范 屏 10）：三态页（新主题/回复/编辑）。
 * 用户决策：工具栏只保留 **图片 + 表情**（选图即上传 → 正文插入 [img]url[/img]；
 * 表情面板预览后插入 [s:ng:N]）；引用/回复楼层按标准格式预填 BBCode 块（VM init）；
 * 草稿自动保存/恢复已移除（带来异常现象且实际不需要）。
 */
@Composable
fun PublishScreen(
    onPublished: (pid: Long) -> Unit = {},
    viewModel: PublishViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val attachments by viewModel.attachments.collectAsState()
    val pendingImgInsert by viewModel.pendingImgInsert.collectAsState()
    val context = LocalContext.current
    var subject by remember { mutableStateOf("") }
    // 初始内容读 VM（引用/回复 BBCode 预填在 VM init 完成）
    var content by remember { mutableStateOf(viewModel.content) }
    var showEmojiPanel by remember { mutableStateOf(false) }
    var anony by remember { mutableStateOf(false) }

    // 选图（系统相册 Photo Picker，反馈 GetContent 打开的是文件系统）→ 拷贝到缓存目录 → VM 立即上传附件 → 插入 [img]
    val imagePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
            uri ?: return@rememberLauncherForActivityResult
            val file = copyUriToCache(context, uri) ?: return@rememberLauncherForActivityResult
            viewModel.addAttachments(listOf(uri to file))
        }

    // 上传成功 → 正文插入 [img]url[/img]
    LaunchedEffect(pendingImgInsert) {
        pendingImgInsert?.let { tag ->
            content += tag
            viewModel.onContentChanged(content)
            viewModel.consumeImgInsert()
        }
    }

    // 发布成功 → 回跳帖子页对应楼层
    LaunchedEffect(state) {
        val s = state
        if (s is PublishState.Success) onPublished(s.pid)
    }

    // 顶层路由无 Scaffold：状态栏留白（反馈遮挡修复）
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())) {
        // 标题（仅新主题模式）
        if (viewModel.mode == PublishMode.NEW) {
            OutlinedTextField(
                value = subject,
                onValueChange = {
                    subject = it
                    viewModel.onSubjectChanged(it)
                },
                label = { Text(text = "标题") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp),
            )
        }

        // 工具栏：仅图片 + 表情（用户决策：其余 BBCode 模板按钮移除）
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ToolbarButton(Icons.Filled.Image, "插入图片") {
                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            ToolbarButton(Icons.Filled.Mood, "插入表情") { showEmojiPanel = !showEmojiPanel }
        }

        // 内容输入
        OutlinedTextField(
            value = content,
            onValueChange = {
                content = it
                viewModel.onContentChanged(it)
            },
            placeholder = { Text(text = "说点什么…（支持 BBCode）") },
            minLines = 6,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp),
        )

        // 表情面板（六套：AC娘/AC娘2/NG娘/潘斯特/三人组/恩基鹅——映射表全量）
        if (showEmojiPanel) {
            val groupLabels =
                listOf("ac" to "AC娘", "a2" to "AC娘2", "ng" to "NG娘", "pst" to "潘斯特", "dt" to "三人组", "pg" to "恩基鹅")
            var selectedGroup by remember { mutableStateOf("ac") }
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    groupLabels.forEach { (group, label) ->
                        TextButton(onClick = { selectedGroup = group }) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color =
                                    if (selectedGroup == group) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                            )
                        }
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(7),
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(BbEmojiRegistry.names(selectedGroup)) { name ->
                        val spec = BbEmojiRegistry.resolve(selectedGroup, name)
                        AsyncImage(
                            model = spec?.let { "file:///android_asset/${it.assetPath}" },
                            contentDescription = name,
                            contentScale = ContentScale.Fit,
                            modifier =
                                Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        content += "[s:$selectedGroup:$name]"
                                        viewModel.onContentChanged(content)
                                    },
                        )
                    }
                }
            }
        }

        // 附件九宫格（进度角标 + 删除；选图即传，见 VM.addAttachments）
        if (attachments.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                attachments.take(3).forEachIndexed { index, item ->
                    Column {
                        if (item.localPath != null) {
                            AsyncImage(
                                model = item.localPath,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier =
                                    Modifier
                                        .size(110.dp, 126.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { viewModel.removeAttachment(index) },
                            )
                        }
                        Text(
                            text =
                                when {
                                    item.uploadFailed -> item.errorMsg.ifBlank { "上传失败" }
                                    item.uploaded -> "已上传 ✓"
                                    else -> "上传中…"
                                },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // 匿名开关（用户决策：去掉投票功能）
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text = "匿名", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = anony,
                onCheckedChange = {
                    anony = it
                    viewModel.anony = it
                },
            )
        }

        // 发布按钮状态机（界面规范：预检→上传中(进度)→提交中→成功/失败提示）
        when (val s = state) {
            is PublishState.Idle -> PublishButton(onClick = viewModel::publish)
            is PublishState.Checking -> ProgressRow("风控预检中…")
            is PublishState.Uploading -> ProgressRow("上传附件 ${s.current}/${s.total}…")
            is PublishState.Submitting -> ProgressRow("提交中…")
            is PublishState.Success ->
                Text(
                    text = "发布成功",
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(15.dp),
                )
            is PublishState.Error ->
                Text(
                    text = s.message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(15.dp),
                )
        }
    }
}

@Composable
private fun ToolbarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick) {
        Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(18.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun PublishButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(15.dp).height(44.dp),
    ) { Text(text = "发布") }
}

@Composable
private fun ProgressRow(text: String) {
    Row(
        modifier = Modifier.padding(15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** 相册 Uri → 缓存目录文件（上传需要本地路径）；读取失败按"无文件"处理，由上层提示选择失败 */
@Suppress("SwallowedException")
private fun copyUriToCache(
    context: android.content.Context,
    uri: Uri,
): File? =
    try {
        val name =
            context.contentResolver
                .query(uri, null, null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(cursor.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME))
                    } else {
                        null
                    }
                } ?: "image_${System.currentTimeMillis()}.jpg"
        val file = File(context.cacheDir, "upload_$name")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        if (file.length() > 0) file else null
    } catch (e: Exception) {
        null
    }
