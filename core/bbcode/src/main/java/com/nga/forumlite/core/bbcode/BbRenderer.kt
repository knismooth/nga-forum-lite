package com.nga.forumlite.core.bbcode

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Compose 渲染器：AST → AnnotatedString + InlineTextContent（图片/表情）。
 * 链接：渲染层只做协议白名单 + 地址规范化（[normalizeUrl]），点击动作交给 UI 层回调
 * （帖子页 = 系统浏览器打开；见 TopicDetailScreen 的 ClickHandler）。
 */
object BbRenderer {
    /** 渲染回调（点击跳转交给 UI 层；帖子页把 onUrlClick 接到系统浏览器） */
    data class ClickHandler(
        val onPidClick: (pid: Long, tid: Long) -> Unit = { _, _ -> },
        val onTopicClick: (tid: Long) -> Unit = {},
        val onUrlClick: (url: String) -> Unit = {},
    )

    /** 图片内联占位（阶段 3：Coil InlineTextContent 由 UI 层按 ImageSpec 组装） */
    data class ImageSpec(
        val id: String,
        val url: String,
    )

    /** 表情内联占位 */
    data class EmojiPlaceholder(
        val id: String,
        val spec: EmojiSpec,
    )

    data class RenderResult(
        val annotated: AnnotatedString,
        val images: List<ImageSpec>,
        val emojis: List<EmojiPlaceholder>,
    )

    /** 掩码（刮刮卡）状态：默认遮挡，点击揭开（界面规范 MaskText） */
    @Composable
    fun rememberMaskState(): androidx.compose.runtime.MutableState<Boolean> = remember { mutableStateOf(false) }

    fun render(
        nodes: List<BbNode>,
        baseColor: Color,
        fontSize: TextUnit = 15.sp,
        linkColor: Color = Color(0xFF1D2A63),
        clickHandler: ClickHandler? = null,
        maskText: String = "点击查看隐藏内容",
        // 引用块整体降淡（比正文更浅）——浅色/深色主题下都约等于次级文字色
        quoteColor: Color = baseColor.copy(alpha = 0.62f),
    ): RenderResult =
        RenderContext(baseColor, fontSize, linkColor, clickHandler, maskText, quoteColor).run {
            builder.withStyle(SpanStyle(color = baseColor)) {
                appendNodes(nodes, BbNode.Style())
            }
            RenderResult(builder.toAnnotatedString().trimEndNewlines(), images, emojis)
        }

    /**
     * 轻量渲染（通知列表/私信气泡等场景）：表情/图片降级为文本占位（[名字]/[图片]），
     * 其余 BBCode/HTML 样式（加粗/斜体/引用/链接/颜色等）正常渲染——无需 inlineContent。
     */
    fun renderWithTextPlaceholders(
        nodes: List<BbNode>,
        baseColor: Color,
        fontSize: TextUnit = 15.sp,
        linkColor: Color = Color(0xFF1D2A63),
        clickHandler: ClickHandler? = null,
        maskText: String = "点击查看隐藏内容",
        quoteColor: Color = baseColor.copy(alpha = 0.62f),
    ): RenderResult = render(mapPlaceholders(nodes), baseColor, fontSize, linkColor, clickHandler, maskText, quoteColor)

    /** 递归替换 Emoji/Image 节点为文本占位 */
    private fun mapPlaceholders(nodes: List<BbNode>): List<BbNode> =
        nodes.map { node ->
            when (node) {
                is BbNode.Emoji -> BbNode.Text("[${node.name}]")
                is BbNode.Image -> BbNode.Text("[图片]")
                is BbNode.Quote -> node.copy(children = mapPlaceholders(node.children))
                is BbNode.Styled -> node.copy(children = mapPlaceholders(node.children))
                is BbNode.UrlLink -> node.copy(children = mapPlaceholders(node.children))
                is BbNode.Align -> node.copy(children = mapPlaceholders(node.children))
                is BbNode.ListBlock -> node.copy(items = node.items.map { mapPlaceholders(it) })
                else -> node
            }
        }

    /** 渲染上下文（成员函数无局部声明前向引用问题） */
    private class RenderContext(
        private val baseColor: Color,
        private val fontSize: TextUnit,
        private val linkColor: Color,
        private val clickHandler: ClickHandler?,
        private val maskText: String,
        private val quoteColor: Color,
    ) {
        val images = mutableListOf<ImageSpec>()
        val emojis = mutableListOf<EmojiPlaceholder>()
        val builder = AnnotatedString.Builder()

        fun appendNodes(
            list: List<BbNode>,
            inherited: BbNode.Style,
            autoLink: Boolean = true,
        ) {
            list.forEach { node -> appendNode(node, inherited, autoLink) }
        }

        fun appendNode(
            node: BbNode,
            inherited: BbNode.Style,
            autoLink: Boolean = true,
        ) {
            when (node) {
                is BbNode.Text -> appendText(node.text, autoLink)
                is BbNode.Raw -> builder.append(node.text)
                is BbNode.Emoji -> {
                    val spec = BbEmojiRegistry.resolve(node.group, node.name)
                    if (spec == null) {
                        // 未知表情降级原文（界面规范）
                        builder.append("[s:${node.group}:${node.name}]")
                    } else {
                        val id = "emoji_${emojis.size}"
                        emojis += EmojiPlaceholder(id, spec)
                        // 必须用 appendInlineContent：同时写入占位符与 ID 注解（裸 append 字符则映射永不命中）
                        builder.appendInlineContent(id = id)
                    }
                }
                is BbNode.Image -> {
                    val id = "img_${images.size}"
                    images += ImageSpec(id, node.url)
                    builder.appendInlineContent(id = id)
                }
                is BbNode.TopicLink -> {
                    val label = node.label.ifBlank { "主题 ${node.tid}" }
                    if (clickHandler != null) {
                        builder.withLink(
                            LinkAnnotation.Clickable(
                                tag = "tid:${node.tid}",
                                styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                            ) { clickHandler.onTopicClick(node.tid) },
                        ) { builder.append(label) }
                    } else {
                        builder.append(label)
                    }
                }
                is BbNode.PidLink -> {
                    val label = node.label.ifBlank { node.pids.joinToString(",") { "第 $it 楼" } }
                    if (clickHandler != null && node.pids.isNotEmpty()) {
                        builder.withLink(
                            LinkAnnotation.Clickable(
                                tag = "pid:${node.pids.first()}",
                                styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                            ) { clickHandler.onPidClick(node.pids.first(), 0L) },
                        ) { builder.append(label) }
                    } else {
                        builder.append(label)
                    }
                }
                is BbNode.Mask -> builder.append(maskText)
                is BbNode.Code ->
                    builder.withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x1A000000))) {
                        builder.append(node.text)
                    }
                is BbNode.Quote -> {
                    // 引用块：① 标题行（引用自 xxx）与引用内容紧贴，不留空行；
                    // ② 引用内容与正文之间空一行；③ 整块文字降淡，提示这是引用内容。>4 行折叠由 UI 层处理。
                    builder.withStyle(SpanStyle(color = quoteColor)) {
                        node.author?.takeIf { it.isNotBlank() }?.let { author ->
                            builder.withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                builder.append("引用自 $author：")
                            }
                            builder.append("\n")
                        }
                        appendNodes(node.children, inherited)
                        // 嵌套引用收紧为单换行，避免层层叠空行
                        builder.append(if (node.depth == 0) "\n\n" else "\n")
                    }
                }
                is BbNode.ReplyHeader -> {
                    // 直接回复标记：单独一行标题，与正文紧贴（不再留空行），降淡区分于正文
                    builder.withStyle(SpanStyle(color = quoteColor, fontWeight = FontWeight.Bold)) {
                        builder.append(if (node.author != null) "回复 ${node.author}：" else "回复")
                    }
                    builder.append("\n")
                }
                is BbNode.Styled -> {
                    val style = BbRenderer.merge(inherited, node.style)
                    val span =
                        SpanStyle(
                            fontWeight = if (style.bold) FontWeight.Bold else null,
                            fontStyle = if (style.italic) FontStyle.Italic else null,
                            textDecoration =
                                when {
                                    style.underline -> TextDecoration.Underline
                                    style.strikethrough -> TextDecoration.LineThrough
                                    else -> null
                                },
                            color = style.color?.let { BbRenderer.parseColor(it) ?: BbRenderer.colorByName(it) } ?: Color.Unspecified,
                            fontSize = style.size?.let { it.sp } ?: fontSize,
                        )
                    builder.withStyle(span) { appendNodes(node.children, style, autoLink) }
                }
                is BbNode.UrlLink -> {
                    val raw = node.url ?: node.children.filterIsInstance<BbNode.Text>().joinToString("") { it.text }
                    val url = normalizeUrl(raw)
                    if (clickHandler != null && url != null) {
                        builder.withLink(
                            LinkAnnotation.Clickable(
                                tag = "url:$url",
                                styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                            ) { clickHandler.onUrlClick(url) },
                        ) { appendNodes(node.children, inherited, autoLink = false) }
                    } else {
                        // 非法/不支持的链接协议：只显示文字，不生成可点链接
                        appendNodes(node.children, inherited, autoLink = false)
                    }
                }
                is BbNode.ListBlock -> {
                    node.items.forEachIndexed { index, item ->
                        builder.append(if (node.ordered) "${index + 1}. " else "• ")
                        appendNodes(item, inherited, autoLink)
                        builder.append("\n")
                    }
                }
                is BbNode.Align -> {
                    val align =
                        when (node.alignment) {
                            BbNode.Alignment.LEFT -> TextAlign.Left
                            BbNode.Alignment.CENTER -> TextAlign.Center
                            BbNode.Alignment.RIGHT -> TextAlign.Right
                        }
                    builder.withStyle(ParagraphStyle(textAlign = align)) { appendNodes(node.children, inherited, autoLink) }
                }
            }
        }

        /**
         * 纯文本节点：识别裸链接（"https://…"/"www.…"）并生成可点链接——正文里直接粘贴的
         * 网址同样需要能点开浏览器。已在 [BbNode.UrlLink] 内的文本关闭自动识别，避免嵌套链接。
         */
        private fun appendText(
            text: String,
            autoLink: Boolean,
        ) {
            val handler = clickHandler
            if (!autoLink || handler == null) {
                builder.append(text)
                return
            }
            var index = 0
            BARE_URL.findAll(text).forEach { match ->
                if (match.range.first > index) builder.append(text.substring(index, match.range.first))
                val candidate = trimUrlTail(match.value)
                val url = normalizeUrl(candidate)
                if (url != null) {
                    builder.withLink(
                        LinkAnnotation.Clickable(
                            tag = "url:$url",
                            styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                        ) { handler.onUrlClick(url) },
                    ) { builder.append(candidate) }
                    // 被剔除的句末标点原样保留
                    if (match.value.length > candidate.length) builder.append(match.value.substring(candidate.length))
                } else {
                    builder.append(match.value)
                }
                index = match.range.last + 1
            }
            if (index < text.length) builder.append(text.substring(index))
        }
    }

    /** 正文裸链接识别（正文中直接粘贴的网址；不含 [url] 标签内的文本） */
    private val BARE_URL =
        Regex(
            """(?:https?://|www\.)[^\s<>"'\[\]（）【】「」《》，。；：！？、]+""",
            RegexOption.IGNORE_CASE,
        )

    /** 链接末尾常被句读粘连，去掉这些字符（按需保留前面的内容） */
    private const val URL_TAIL_TRIM = ".,;:!?'\"()[]{}<>，。；：！？、）】》」"

    /** 链接协议识别（http/https 之外一律不生成可点链接） */
    private val URL_SCHEME = Regex("""^([a-zA-Z][a-zA-Z0-9+.-]*):""")

    private fun trimUrlTail(raw: String): String = raw.trimEnd { it in URL_TAIL_TRIM }

    /** 去掉结果末尾多余换行（引用块结尾的空行只在后面还有正文时才需要） */
    private fun AnnotatedString.trimEndNewlines(): AnnotatedString {
        var end = length
        while (end > 0 && (this[end - 1] == '\n' || this[end - 1] == '\r')) end--
        return if (end == length) this else subSequence(0, end)
    }

    /**
     * 链接规范化（点击前统一）：仅允许 http/https（阻断 javascript:/intent: 等协议）。
     * - 已带 http(s) 协议：原样
     * - `//host/path` → `https://host/path`
     * - `/read.php?...`（站内相对路径）→ `https://ngabbs.com/...`
     * - 其余（`www.xxx`、`xxx.com`）→ 补 `https://`
     */
    internal fun normalizeUrl(raw: String): String? {
        val url = raw.trim()
        if (url.isEmpty()) return null
        val match = URL_SCHEME.find(url)
        val scheme = match?.groupValues?.get(1)?.lowercase()
        if (scheme != null) {
            return if (scheme == "http" || scheme == "https") url else null
        }
        return when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("/") -> "https://ngabbs.com$url"
            else -> "https://$url"
        }
    }

    internal fun merge(
        base: BbNode.Style,
        extra: BbNode.Style,
    ): BbNode.Style =
        BbNode.Style(
            bold = base.bold || extra.bold,
            italic = base.italic || extra.italic,
            underline = base.underline || extra.underline,
            strikethrough = base.strikethrough || extra.strikethrough,
            color = extra.color ?: base.color,
            size = extra.size ?: base.size,
        )

    internal fun parseColor(value: String): Color? =
        runCatching {
            when {
                value.matches(Regex("#[0-9a-fA-F]{6}")) -> Color(("FF" + value.removePrefix("#")).toLong(16))
                value.matches(Regex("#[0-9a-fA-F]{8}")) -> Color(value.removePrefix("#").toLong(16))
                else -> null
            }
        }.getOrNull()

    /** NGA BBCode 常用颜色名（支持 color=red 等） */
    fun colorByName(name: String): Color? =
        when (name.lowercase()) {
            "red" -> Color(0xFFE8382F)
            "blue" -> Color(0xFF1D2A63)
            "green" -> Color(0xFF3B9B32)
            "orange" -> Color(0xFFE87C1E)
            "gray", "grey" -> Color(0xFF8C8C8C)
            "black" -> Color(0xFF121212)
            "white" -> Color(0xFFFFFFFF)
            "purple" -> Color(0xFF9B59B6)
            "brown" -> Color(0xFF795548)
            "silver" -> Color(0xFF8C8C8C)
            "chocolate" -> Color(0xFFD2691E)
            "crimson" -> Color(0xFFDC143C)
            "darkblue" -> Color(0xFF00008B)
            "darkgreen" -> Color(0xFF006400)
            "darkred" -> Color(0xFF8B0000)
            "gold" -> Color(0xFFFFD700)
            "indigo" -> Color(0xFF4B0082)
            "lime" -> Color(0xFF00FF00)
            "maroon" -> Color(0xFF800000)
            "navy" -> Color(0xFF000080)
            "olive" -> Color(0xFF808000)
            "pink" -> Color(0xFFFFC0CB)
            "sandybrown" -> Color(0xFFF4A460)
            "skyblue" -> Color(0xFF87CEEB)
            "teal" -> Color(0xFF008080)
            "tomato" -> Color(0xFFFF6347)
            "violet" -> Color(0xFFEE82EE)
            "yellow" -> Color(0xFFFFFF00)
            else -> null
        }
}
