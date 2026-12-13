package com.nga.forumlite.feature.post

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.nga.forumlite.core.bbcode.BbParseCache
import com.nga.forumlite.core.bbcode.BbRenderer
import com.nga.forumlite.core.common.UiState
import com.nga.forumlite.core.common.ui.EmptyState
import com.nga.forumlite.core.common.ui.ErrorState
import com.nga.forumlite.core.common.ui.LoadingState
import com.nga.forumlite.core.common.ui.darkDim
import com.nga.forumlite.core.common.ui.rememberUserColors
import com.nga.forumlite.core.common.ui.userColorOf
import com.nga.forumlite.core.model.Post

/**
 * 帖子详情（界面规范 屏 6）：楼层流 + 楼层卡（五色昵称/荣誉/签名/楼层号）+
 * 图片浏览 + 阅读进度悬浮条 + 楼层菜单（回复/引用/赞踩/举报/复制/只看此人）+ 只看楼主 + 倒序浏览。
 * 下拉刷新：普通模式重载首屏；倒序模式拉取最新楼层前置插入（VM.refresh）。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TopicDetailScreen(
    onOpenPublish: (mode: String, post: Post) -> Unit = { _, _ -> },
    viewModel: TopicDetailViewModel = hiltViewModel(),
) {
    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
    val state by viewModel.state.collectAsState()
    val readPosition by viewModel.readPosition.collectAsState()
    val highlightPid by viewModel.highlightPid.collectAsState()
    val authorOnly by viewModel.authorOnly.collectAsState()
    val reverse by viewModel.reverse.collectAsState()
    val hasMore by viewModel.hasMore.collectAsState()
    val refreshing by viewModel.refreshing.collectAsState()

    var menuPost by remember { mutableStateOf<Post?>(null) }
    var reportPost by remember { mutableStateOf<Post?>(null) }

    // 外层 Box：承载楼层菜单/举报弹窗与回复 FAB（align 需要 BoxScope）
    Box(modifier = Modifier.fillMaxSize()) {
        // 顶层路由无 Scaffold：状态栏留白 + 固定功能栏（只看楼主/倒序）
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = viewModel::toggleAuthorOnly) {
                    Text(
                        text = if (authorOnly) "只看楼主：开" else "只看楼主",
                        color =
                            if (authorOnly) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
                TextButton(onClick = viewModel::toggleReverse) {
                    Text(
                        text = if (reverse) "倒序：开" else "倒序",
                        color =
                            if (reverse) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when (val s = state) {
                        is UiState.Loading -> LoadingState()
                        is UiState.Error -> ErrorState(message = s.message, onRetry = viewModel::loadFirstPage)
                        is UiState.Data -> {
                            if (s.value.posts.isEmpty()) {
                                EmptyState(title = "没有楼层", hint = if (s.value.fromCache) "离线数据（可能已过期）" else null)
                            } else {
                                // 滑到底自动加载更多（与主题列表同策略；倒序模式下加载更早的页）
                                val listState = rememberLazyListState()
                                LaunchedEffect(listState, s.value.posts.size) {
                                    snapshotFlow {
                                        val last =
                                            listState.layoutInfo.visibleItemsInfo
                                                .lastOrNull()
                                                ?.index ?: -1
                                        last >= listState.layoutInfo.totalItemsCount - 2
                                    }.collect { atEnd -> if (atEnd) viewModel.loadMore() }
                                }
                                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                                    items(s.value.posts, key = { it.pid }) { post ->
                                        FloorCard(
                                            post = post,
                                            highlighted = post.pid == highlightPid,
                                            onLongClick = { menuPost = post },
                                            onSeen = { viewModel.saveReadPosition(post.lou.toLong()) },
                                            onRecommend = { value -> viewModel.recommend(post.pid, value) },
                                        )
                                    }
                                    if (s.value.posts.size >= 20 && hasMore) {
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
                // 阅读进度悬浮条（界面规范："上次看到第 N 楼"点击直达）
                readPosition?.let { pid ->
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 16.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .combinedClickable(onClick = { /* 滚动到 pid（LazyColumn state 持有后接） */ })
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(text = "上次看到第 $pid 楼", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // 楼层菜单（长按楼层弹出；自己的楼层有"编辑"入口）
        menuPost?.let { post ->
            FloorMenuSheet(
                post = post,
                onDismiss = { menuPost = null },
                onReply = {
                    viewModel.preparePublish(it)
                    onOpenPublish("reply", it)
                },
                onQuote = {
                    viewModel.preparePublish(it)
                    onOpenPublish("quote", it)
                },
                onEdit = {
                    viewModel.preparePublish(it)
                    onOpenPublish("modify", it)
                },
                isOwnPost = post.author.uid == viewModel.myUid,
                onRecommend = { p, value -> viewModel.recommend(p.pid, value) },
                onReport = { reportPost = it },
                onCopyLink = { p ->
                    clipboardManager.setText(AnnotatedString("https://ngabbs.com/read.php?tid=${viewModel.tid}&pid=${p.pid}"))
                },
                onViewAuthor = { p -> viewModel.viewOnlyAuthor(p.author.uid) },
                onJump = { p -> viewModel.highlightFloor(p.pid) },
            )
        }
        // 回复入口 FAB（与主题列表发帖 FAB 统一，用户反馈）
        val firstPost = (state as? UiState.Data)?.value?.posts?.firstOrNull()
        firstPost?.let { post ->
            FloatingActionButton(
                onClick = { onOpenPublish("reply", post) },
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
            ) {
                Icon(imageVector = Icons.Filled.Edit, contentDescription = "回复")
            }
        }
        // 举报弹窗
        reportPost?.let { post ->
            ReportDialog(
                post = post,
                onDismiss = { reportPost = null },
                onSubmit = { p, reason -> viewModel.report(p.pid, reason) },
            )
        }
    }
}

/** 楼层正文块：图片单独成块（高度按图比例自适应），其余节点合为文本段 */
private sealed interface ContentBlock {
    data class TextBlock(
        val nodes: List<com.nga.forumlite.core.bbcode.BbNode>,
    ) : ContentBlock

    data class ImageBlock(
        val url: String,
    ) : ContentBlock
}

private fun splitBlocks(nodes: List<com.nga.forumlite.core.bbcode.BbNode>): List<ContentBlock> {
    val blocks = mutableListOf<ContentBlock>()
    val pending = mutableListOf<com.nga.forumlite.core.bbcode.BbNode>()
    nodes.forEach { node ->
        if (node is com.nga.forumlite.core.bbcode.BbNode.Image) {
            if (pending.isNotEmpty()) {
                blocks += ContentBlock.TextBlock(pending.toList())
                pending.clear()
            }
            blocks += ContentBlock.ImageBlock(node.url)
        } else {
            pending += node
        }
    }
    if (pending.isNotEmpty()) blocks += ContentBlock.TextBlock(pending)
    return blocks
}

/** 楼层卡（界面规范 PostFloorCard；尺寸体系 §5.5：头像 30dp/边距 15dp/内边距 10dp） */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FloorCard(
    post: Post,
    highlighted: Boolean,
    onLongClick: () -> Unit,
    onSeen: () -> Unit,
    onRecommend: (Int) -> Unit,
) {
    val userColors = rememberUserColors()
    var fullScreenImage by remember { mutableStateOf<String?>(null) }
    // 块级渲染：图片单独成块（自适应高度），文本段走 BbRenderer（表情/样式内联）
    val contentColor = MaterialTheme.colorScheme.onSurface
    // 正文/签名中的超链接：点击交给系统浏览器（[url] 标签与裸网址都生成可点链接）
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val linkClickHandler =
        remember(uriHandler, context) {
            BbRenderer.ClickHandler(
                onUrlClick = { url ->
                    runCatching { uriHandler.openUri(url) }
                        .onFailure { Toast.makeText(context, "无法打开链接：$url", Toast.LENGTH_SHORT).show() }
                },
            )
        }
    val blocks = remember(post.pid) { splitBlocks(BbParseCache.parse(post.content)) }
    // 链接色跟主题走（浅色=深蓝，深色=提亮蓝），否则深色主题下深蓝链接几乎看不见
    val linkColor = MaterialTheme.colorScheme.secondary
    val textRenders =
        remember(post.pid) {
            blocks
                .filterIsInstance<ContentBlock.TextBlock>()
                .associateWith { block ->
                    BbRenderer.render(
                        nodes = block.nodes,
                        baseColor = contentColor,
                        linkColor = linkColor,
                        clickHandler = linkClickHandler,
                    )
                }
        }
    val signatureRender =
        if (post.author.signature.isNotBlank()) {
            BbRenderer.render(
                nodes = BbParseCache.parse(post.author.signature),
                baseColor = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                linkColor = linkColor,
                clickHandler = linkClickHandler,
            )
        } else {
            null
        }
    // 图片/表情 InlineTextContent（渲染器在 AnnotatedString 中留了对象替换符占位）
    val inlineContent =
        remember(post.pid) {
            buildMap {
                fun putEmojis(r: BbRenderer.RenderResult) {
                    r.emojis.forEach { emoji ->
                        val model =
                            "file:///android_asset/${emoji.spec.assetPath}"
                        put(
                            emoji.id,
                            InlineTextContent(
                                // 表情固定两倍字高（占两行高度）
                                Placeholder(
                                    width = 32.sp,
                                    height = 32.sp,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                                ),
                            ) {
                                AsyncImage(
                                    model = model,
                                    contentDescription = emoji.spec.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            },
                        )
                    }
                }
                textRenders.values.forEach { putEmojis(it) }
                signatureRender?.let { putEmojis(it) }
            }
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .let { m ->
                    if (highlighted) {
                        m.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                    } else {
                        m
                    }
                }.combinedClickable(onClick = onSeen, onLongClick = onLongClick)
                .padding(horizontal = 15.dp, vertical = 10.dp),
    ) {
        // 头行两行式（用户方案）：
        // 第一行：头像（如有）+ 用户名（五色，防挤压省略）+ 楼层号/发言时间（右）
        // 第二行：获得日期 + 称号（honor 字段含 epoch 数字前缀，转为具体日期；无称号则不显示）。
        // 标题区最低高度与赞踩按钮行一致（40dp，Material3 TextButton 默认高）——区分正文（用户反馈无间隔）。
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 40.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (post.author.avatar.isNotBlank()) {
                    AsyncImage(
                        model = post.author.avatar,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = post.author.username.ifBlank { "匿名" },
                    style = MaterialTheme.typography.titleSmall,
                    color = userColor(post.author.bit, userColors),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${post.lou} 楼 · ${formatTime(post.postdate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            parseHonor(post.author.honor)?.let { (date, title) ->
                Text(
                    text = listOfNotNull(date, title).joinToString(" "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    // 与用户名左对齐：有头像缩进 38dp（30 头像 + 8 间距），无头像不缩进
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(
                                start = if (post.author.avatar.isNotBlank()) 38.dp else 0.dp,
                                top = 2.dp,
                            ),
                )
            }
        }
        // 正文块级渲染：文本段（表情内联）+ 图片块（高度自适应、点击全屏）
        Column(modifier = Modifier.padding(top = 6.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is ContentBlock.TextBlock -> {
                        val r = textRenders[block] ?: return@forEach
                        Text(
                            text = r.annotated,
                            inlineContent = inlineContent,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    is ContentBlock.ImageBlock -> {
                        // Fit 语义：原宽小于屏幕宽不放大（原尺寸），大图缩到屏宽
                        AsyncImage(
                            model = block.url,
                            contentDescription = "点击查看原图",
                            contentScale = ContentScale.Fit,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { fullScreenImage = block.url }
                                    .padding(vertical = 4.dp),
                        )
                    }
                }
            }
        }
        // 图片九宫格（单图 280×126dp；九宫格行高 126dp，界面规范）
        val images = post.attachImageUrls()
        if (images.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                images.take(3).forEach { url ->
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .size(if (images.size == 1) 280.dp else 110.dp, 126.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .darkDim(isSystemInDarkTheme()),
                    )
                }
            }
        }
        // 正文与操作行之间的淡色分割线（恒有：无签名=正文-分割线-赞踩；有签名=正文-分割线-签名-赞踩，用户指定）
        HorizontalDivider(
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
        )
        // 签名行（走 BBCode 解析，修复 HTML 标签未解析问题）
        if (signatureRender != null) {
            Text(
                text = signatureRender.annotated,
                inlineContent = inlineContent,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        fullScreenImage?.let { imageUrl ->
            FullScreenImageDialog(url = imageUrl, onDismiss = { fullScreenImage = null })
        }
        // 操作行：赞/踩每层楼恒显示（计数为 0 也展示——反馈"有的楼层没有按钮"；乐观更新）；
        // 右对齐（用户反馈左对齐不便操作）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        ) {
            TextButton(onClick = { onRecommend(1) }, contentPadding = PaddingValues(0.dp)) {
                Text(
                    text = "赞 ${post.voteGood}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            TextButton(onClick = { onRecommend(-1) }, contentPadding = PaddingValues(0.dp)) {
                Text(
                    text = "踩 ${post.voteBad}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    HorizontalDivider()
}

/** 五色昵称（界面规范：mask 位映射 1=红 2=蓝 4=绿 8=橙 16=银） */
@Composable
private fun userColor(
    mask: Int,
    colors: com.nga.forumlite.core.common.ui.UserColorSet,
) = userColorOf(mask, colors) ?: MaterialTheme.colorScheme.onSurface

/** 时间格式化：postdate 为字符串 "yyyy-MM-dd HH:mm"（标准格式），直接展示 */
private fun formatTime(postdate: String): String = postdate

/**
 * 解析 honor 称号字段（格式：`[空格] + epoch秒 + [空格] + 称号`，如 ` 1567530942 烈焰红唇的崩裂咸鱼`；
 * 也有无数字前缀的纯称号）。返回（获得日期 yyyy-MM-dd 或 null, 称号）。
 */
private fun parseHonor(honor: String): Pair<String?, String>? {
    val trimmed = honor.trim()
    if (trimmed.isEmpty()) return null
    val parts = trimmed.split(Regex("\\s+"), limit = 2)
    val epoch = parts[0].toLongOrNull()
    return if (parts.size == 2 && epoch != null && epoch in 1_000_000_000L..9_999_999_999L) {
        val date =
            java.text
                .SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                .format(java.util.Date(epoch * 1000))
        date to parts[1].trim()
    } else {
        null to trimmed
    }
}

/** 全屏图片查看器（界面规范 屏 7）：点击缩略图进入，双指缩放 + 拖动 */
@Composable
fun FullScreenImageDialog(
    url: String,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableStateOf(1f) }
    var offsetX by remember { mutableStateOf(0f) }
    var offsetY by remember { mutableStateOf(0f) }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties =
            androidx.compose.ui.window
                .DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            offsetX += pan.x
                            offsetY += pan.y
                            if (scale <= 1f) {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }
                    },
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = url,
                contentDescription = "原图",
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offsetX,
                            translationY = offsetY,
                        ).clickable { onDismiss() },
            )
        }
    }
}
