package com.nga.forumlite.core.bbcode

/** BBCode 解析 AST（界面规范 四阶段流水线；纯 Kotlin，无 Android 依赖） */
sealed interface BbNode {
    data class Text(
        val text: String,
    ) : BbNode

    /** 表情 [s:group:name]（阶段 2） */
    data class Emoji(
        val group: String,
        val name: String,
    ) : BbNode

    /** 图片 [img]url[/img]（阶段 3） */
    data class Image(
        val url: String,
    ) : BbNode

    /** 主题链接 [tid=123]标签[/tid]（阶段 4，点击跳转） */
    data class TopicLink(
        val tid: Long,
        val label: String,
    ) : BbNode

    /** 楼层引用 [pid=456,789]标签[/pid]（阶段 4，点击定位楼层） */
    data class PidLink(
        val pids: List<Long>,
        val label: String,
    ) : BbNode

    /** 刮刮卡 [mask]...[/mask]：默认遮挡，点击揭开（界面规范 MaskText） */
    data class Mask(
        val text: String,
    ) : BbNode

    /** 代码块 [code]...[/code]：等宽块 */
    data class Code(
        val text: String,
    ) : BbNode

    /** 引用块 [quote][pid=...]...[/quote]（>4 行折叠由渲染层处理） */
    data class Quote(
        val author: String?,
        val pid: Long?,
        val tid: Long?,
        val children: List<BbNode>,
        val depth: Int,
    ) : BbNode

    /**
     * 直接回复标记（正文首行 `[b]Reply to [pid=..]Reply[/pid] Post by [uid=..]某人[/uid] (时间):[/b]`）：
     * 不是引用内容，仅作为"回复了谁"的标题行；渲染为单独一行标题，不再与正文之间留空行。
     */
    data class ReplyHeader(
        val author: String?,
    ) : BbNode

    /** 样式包裹（b/i/u/del/color/size） */
    data class Styled(
        val style: Style,
        val children: List<BbNode>,
    ) : BbNode

    /** 链接 [url=...]...[/url] 或 [url]...[/url] */
    data class UrlLink(
        val url: String?,
        val children: List<BbNode>,
    ) : BbNode

    /** 列表 [list]/[*] 项；ordered 表示 [list=1] */
    data class ListBlock(
        val ordered: Boolean,
        val items: List<List<BbNode>>,
    ) : BbNode

    /** 对齐 [align=left|center|right] */
    data class Align(
        val alignment: Alignment,
        val children: List<BbNode>,
    ) : BbNode

    enum class Alignment { LEFT, CENTER, RIGHT }

    /** 未知标签降级：原文保留（界面规范） */
    data class Raw(
        val text: String,
    ) : BbNode

    data class Style(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strikethrough: Boolean = false,
        val color: String? = null,
        val size: Int? = null,
    ) {
        fun isEmpty() = !bold && !italic && !underline && !strikethrough && color == null && size == null
    }
}

/**
 * AST → 纯文本（通知/系统消息/摘要等轻量场景）：
 * 剥离 BBCode/HTML 标签（解析器已做 HTML 映射与实体解码），表情/图片降级为可读占位。
 */
fun List<BbNode>.plainText(): String =
    buildString {
        for (node in this@plainText) {
            appendNodeText(node)
        }
    }

private fun StringBuilder.appendNodeText(node: BbNode) {
    when (node) {
        is BbNode.Text -> append(node.text)
        is BbNode.Emoji -> append("[${node.group}:${node.name}]")
        is BbNode.Image -> append("[图片]")
        is BbNode.TopicLink -> append(node.label)
        is BbNode.PidLink -> append(node.label)
        is BbNode.Mask -> append(node.text)
        is BbNode.Code -> append(node.text)
        is BbNode.ReplyHeader -> append(if (node.author != null) "回复 ${node.author}：" else "回复")
        is BbNode.ListBlock ->
            node.items.forEach { item ->
                append("· ")
                item.forEach { appendNodeText(it) }
                append(" ")
            }
        is BbNode.Raw -> append(node.text)
        else -> node.nestedChildren()?.forEach { appendNodeText(it) }
    }
}

/** 容器型节点的子节点（Quote/Styled/UrlLink/Align 在纯文本场景一律递归展开） */
private fun BbNode.nestedChildren(): List<BbNode>? =
    when (this) {
        is BbNode.Quote -> children
        is BbNode.Styled -> children
        is BbNode.UrlLink -> children
        is BbNode.Align -> children
        else -> null
    }
