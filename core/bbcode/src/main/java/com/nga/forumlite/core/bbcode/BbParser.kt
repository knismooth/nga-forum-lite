package com.nga.forumlite.core.bbcode

/**
 * BBCode 四阶段解析器（界面规范）。
 * 阶段 1 词法/语法：标签栈 → AST；阶段 2 表情；阶段 3 图片；阶段 4 特殊标签——全部在此统一产出。
 * 未知标签降级为原文 [Raw]（界面规范 降级策略）。
 */
object BbParser {
    /** 表情正则（六组分组：ac/a2/dt/pst/pg/ng；表情名含中文，取非括号字符） */
    private val EMOJI_REGEX = Regex("""\[s:(ac|a2|dt|pst|pg|ng):([^\]\[]+)]""")
    private val IMG_TAG = Regex("""\[img]([\s\S]*?)\[/img]""")
    private val TID_TAG = Regex("""\[tid=(\d+)]([\s\S]*?)\[/tid]""")
    private val PID_TAG = Regex("""\[pid=([\d,]+)]([\s\S]*?)\[/pid]""")
    private val MASK_TAG = Regex("""\[mask]([\s\S]*?)\[/mask]""")
    private val CODE_TAG = Regex("""\[code]([\s\S]*?)\[/code]""")
    private val COLOR_TAG = Regex("""\[color=([^\]]+)]([\s\S]*?)\[/color]""")
    private val SIZE_TAG = Regex("""\[size=(\d+)%?]([\s\S]*?)\[/size]""")
    private val URL_TAG = Regex("""\[url=([^\]]+)]([\s\S]*?)\[/url]""")
    private val URL_TAG_PLAIN = Regex("""\[url]([\s\S]*?)\[/url]""")
    private val UID_TAG = Regex("""\[uid=(\d+)]([\s\S]*?)\[/uid]""")
    private val SIMPLE_TAGS =
        mapOf(
            "b" to BbNode.Style(bold = true),
            "i" to BbNode.Style(italic = true),
            "u" to BbNode.Style(underline = true),
            "del" to BbNode.Style(strikethrough = true),
            "s" to BbNode.Style(strikethrough = true),
        )
    private val ALIGN_TAG = Regex("""\[align=(left|center|right)]([\s\S]*?)\[/align]""")
    private val LIST_ITEM = Regex("""\[\*]([\s\S]*?)(?=\[\*]|\[/list]|$)""")
    private val LIST_OPEN = Regex("""\[list(=1)?]\s*""")

    /**
     * 引用/回复头行（服务端返回两种形态）：
     * 1) 引用块：`[quote][pid=pid,tid,lou]Reply[/pid] [b]Post by [uid=x]名字[/uid] ( 21:44):[/b]`
     * 2) 回复标记：`[b]Reply to [pid=pid,tid,lou]Reply[/pid] [b]Post by [uid=x]名字[/uid] ( 21:44):[/b][/b]`
     * 匹配后整行消费（含行尾空行），作者名取"Post by"之后的名字；头行与正文的空行由渲染层统一控制。
     */
    private val REPLY_HEADER =
        Regex(
            """^\s*\[b](?:Reply to\s+)?(?:\[pid=[\d,]+][\s\S]*?\[/pid]\s*)?(?:\[b])*Post by\s+(?:\[uid=\d+])?([^\[\]()\n]+?)(?:\[/uid])?\s*(?:\([^)]*\))?\s*:?(?:\[/b])+\s*""",
            RegexOption.IGNORE_CASE,
        )

    /** 解析入口；depth 为引用嵌套层级（折叠渲染用） */
    fun parse(input: String): List<BbNode> {
        val text = preprocess(input)
        // 正文首行的直接回复标记 → 独立标题节点（标题与正文之间不留空行）
        val replyHeader = REPLY_HEADER.find(text)
        if (replyHeader != null && replyHeader.range.first == 0) {
            return listOf(BbNode.ReplyHeader(headerAuthor(replyHeader.groupValues[1]))) +
                parseChildren(text.substring(replyHeader.range.last + 1), depth = 0)
        }
        return parseChildren(text, depth = 0)
    }

    /**
     * 预处理：NGA 正文混用 HTML 标签与实体。
     * - <br/> / <br> / <br /> → 换行（正文大量使用，不处理则内容连成一片）
     * - HTML 实体解码（&amp; &lt; &gt; &quot; &#39; &nbsp;）
     */
    private fun preprocess(input: String): String {
        var text = input
        // HTML 标签 → BBCode 语义映射（楼中楼/签名混用 <b>/<del>/<div> 等）
        val replacements =
            listOf(
                Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE) to "\n",
                Regex("""<div[^>]*>""", RegexOption.IGNORE_CASE) to "\n",
                Regex("""</div>""", RegexOption.IGNORE_CASE) to "\n",
                Regex("""<p[^>]*>""", RegexOption.IGNORE_CASE) to "\n",
                Regex("""</p>""", RegexOption.IGNORE_CASE) to "\n",
                Regex("""<b>""", RegexOption.IGNORE_CASE) to "[b]",
                Regex("""</b>""", RegexOption.IGNORE_CASE) to "[/b]",
                Regex("""<strong>""", RegexOption.IGNORE_CASE) to "[b]",
                Regex("""</strong>""", RegexOption.IGNORE_CASE) to "[/b]",
                Regex("""<i>""", RegexOption.IGNORE_CASE) to "[i]",
                Regex("""</i>""", RegexOption.IGNORE_CASE) to "[/i]",
                Regex("""<em>""", RegexOption.IGNORE_CASE) to "[i]",
                Regex("""</em>""", RegexOption.IGNORE_CASE) to "[/i]",
                Regex("""<u>""", RegexOption.IGNORE_CASE) to "[u]",
                Regex("""</u>""", RegexOption.IGNORE_CASE) to "[/u]",
                Regex("""<del>""", RegexOption.IGNORE_CASE) to "[del]",
                Regex("""</del>""", RegexOption.IGNORE_CASE) to "[/del]",
                Regex("""<s>""", RegexOption.IGNORE_CASE) to "[del]",
                Regex("""</s>""", RegexOption.IGNORE_CASE) to "[/del]",
                Regex("""<strike>""", RegexOption.IGNORE_CASE) to "[del]",
                Regex("""</strike>""", RegexOption.IGNORE_CASE) to "[/del]",
            )
        replacements.forEach { (regex, replacement) ->
            text = text.replace(regex, replacement)
        }
        // 残余未知 HTML 标签剥离（保留内容）
        text = text.replace(Regex("""</?[a-zA-Z][^>]*>"""), "")
        // HTML 实体解码
        return text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
    }

    private fun parseChildren(
        input: String,
        depth: Int,
    ): List<BbNode> {
        val nodes = mutableListOf<BbNode>()
        var rest = input

        while (rest.isNotEmpty()) {
            val quoteOpen = rest.indexOf("[quote]", ignoreCase = true)
            if (quoteOpen == 0) {
                val (quote, remainder) = parseQuote(rest, depth)
                nodes += quote
                // 引用块与正文之间的空行由渲染层统一补（见 BbRenderer Quote 分支），
                // 这里吃掉紧跟 [/quote] 的换行，避免正文前多出空行。
                rest = remainder.trimStart('\n', '\r')
                continue
            }

            // 按标签优先级依次尝试（阶段 2/3/4 正则）
            when {
                EMOJI_REGEX.containsMatchIn(rest) && EMOJI_REGEX.find(rest)!!.range.first == 0 -> {
                    val m = EMOJI_REGEX.find(rest)!!
                    nodes += BbNode.Emoji(m.groupValues[1], m.groupValues[2])
                    rest = rest.substring(m.range.last + 1)
                }
                IMG_TAG.containsMatchIn(rest) && IMG_TAG.find(rest)!!.range.first == 0 -> {
                    val m = IMG_TAG.find(rest)!!
                    nodes += BbNode.Image(m.groupValues[1])
                    rest = rest.substring(m.range.last + 1)
                }
                TID_TAG.containsMatchIn(rest) && TID_TAG.find(rest)!!.range.first == 0 -> {
                    val m = TID_TAG.find(rest)!!
                    nodes += BbNode.TopicLink(m.groupValues[1].toLongOrNull() ?: 0L, m.groupValues[2])
                    rest = rest.substring(m.range.last + 1)
                }
                UID_TAG.containsMatchIn(rest) && UID_TAG.find(rest)!!.range.first == 0 -> {
                    // 楼中楼 [uid=123]名字[/uid]：显示名字（点击跳转留待后续）
                    val m = UID_TAG.find(rest)!!
                    nodes += BbNode.Text(m.groupValues[2])
                    rest = rest.substring(m.range.last + 1)
                }
                PID_TAG.containsMatchIn(rest) && PID_TAG.find(rest)!!.range.first == 0 -> {
                    val m = PID_TAG.find(rest)!!
                    val pids = m.groupValues[1].split(",").mapNotNull { it.trim().toLongOrNull() }
                    nodes += BbNode.PidLink(pids, m.groupValues[2])
                    rest = rest.substring(m.range.last + 1)
                }
                MASK_TAG.containsMatchIn(rest) && MASK_TAG.find(rest)!!.range.first == 0 -> {
                    val m = MASK_TAG.find(rest)!!
                    nodes += BbNode.Mask(m.groupValues[1])
                    rest = rest.substring(m.range.last + 1)
                }
                CODE_TAG.containsMatchIn(rest) && CODE_TAG.find(rest)!!.range.first == 0 -> {
                    val m = CODE_TAG.find(rest)!!
                    nodes += BbNode.Code(m.groupValues[1])
                    rest = rest.substring(m.range.last + 1)
                }
                COLOR_TAG.containsMatchIn(rest) && COLOR_TAG.find(rest)!!.range.first == 0 -> {
                    val m = COLOR_TAG.find(rest)!!
                    nodes += BbNode.Styled(BbNode.Style(color = m.groupValues[1]), parseChildren(m.groupValues[2], depth))
                    rest = rest.substring(m.range.last + 1)
                }
                SIZE_TAG.containsMatchIn(rest) && SIZE_TAG.find(rest)!!.range.first == 0 -> {
                    val m = SIZE_TAG.find(rest)!!
                    nodes +=
                        BbNode.Styled(
                            BbNode.Style(size = m.groupValues[1].toIntOrNull()),
                            parseChildren(m.groupValues[2], depth),
                        )
                    rest = rest.substring(m.range.last + 1)
                }
                URL_TAG.containsMatchIn(rest) && URL_TAG.find(rest)!!.range.first == 0 -> {
                    val m = URL_TAG.find(rest)!!
                    nodes += BbNode.UrlLink(m.groupValues[1], parseChildren(m.groupValues[2], depth))
                    rest = rest.substring(m.range.last + 1)
                }
                URL_TAG_PLAIN.containsMatchIn(rest) && URL_TAG_PLAIN.find(rest)!!.range.first == 0 -> {
                    val m = URL_TAG_PLAIN.find(rest)!!
                    nodes += BbNode.UrlLink(null, parseChildren(m.groupValues[1], depth))
                    rest = rest.substring(m.range.last + 1)
                }
                ALIGN_TAG.containsMatchIn(rest) && ALIGN_TAG.find(rest)!!.range.first == 0 -> {
                    val m = ALIGN_TAG.find(rest)!!
                    val alignment = BbNode.Alignment.valueOf(m.groupValues[1].uppercase())
                    nodes += BbNode.Align(alignment, parseChildren(m.groupValues[2], depth))
                    rest = rest.substring(m.range.last + 1)
                }
                LIST_OPEN.containsMatchIn(rest) && LIST_OPEN.find(rest)!!.range.first == 0 -> {
                    val ordered = LIST_OPEN.find(rest)!!.groupValues[1].isNotEmpty()
                    val listEnd = rest.indexOf("[/list]")
                    if (listEnd == -1) {
                        // 未闭合 list：降级原文
                        nodes += BbNode.Raw(rest.substring(0, rest.length.coerceAtMost(10)))
                        rest = rest.substring(rest.length.coerceAtMost(10))
                    } else {
                        val inner = rest.substring(rest.indexOf("]", ignoreCase = true) + 1, listEnd)
                        val items = LIST_ITEM.findAll(inner).map { parseChildren(it.groupValues[1].trim(), depth) }.toList()
                        nodes += BbNode.ListBlock(ordered, items)
                        rest = rest.substring(listEnd + "[/list]".length)
                    }
                }
                else -> {
                    // 简单样式标签 [b]...[/b] 等（阶段 1）
                    val simple =
                        SIMPLE_TAGS.keys.firstOrNull {
                            rest.startsWith("[$it]", ignoreCase = true)
                        }
                    if (simple != null) {
                        val closeTag = "[/$simple]"
                        val openEnd = rest.indexOf("]") + 1
                        val closeIndex = rest.indexOf(closeTag, startIndex = openEnd, ignoreCase = true)
                        if (closeIndex == -1) {
                            nodes += BbNode.Raw(rest.substring(0, openEnd))
                            rest = rest.substring(openEnd)
                        } else {
                            val inner = rest.substring(openEnd, closeIndex)
                            nodes += BbNode.Styled(SIMPLE_TAGS.getValue(simple), parseChildren(inner, depth))
                            rest = rest.substring(closeIndex + closeTag.length)
                        }
                    } else {
                        // 未匹配任何标签：推进一个字符（未知标签自然降级为原文）
                        val nextTag = rest.indexOf('[', startIndex = 1)
                        val chunk = if (nextTag == -1) rest else rest.substring(0, nextTag)
                        if (chunk.isEmpty()) {
                            nodes += BbNode.Raw(rest.substring(0, 1))
                            rest = rest.substring(1)
                        } else {
                            nodes += BbNode.Text(chunk)
                            rest = rest.substring(chunk.length)
                        }
                    }
                }
            }
        }
        return nodes
    }

    /** 引用块（阶段 4）：[quote] 支持嵌套；提取 [pid=..,..,..] 头 + "Post by xxx" 头行（author/pid/tid 标记） */
    private fun parseQuote(
        input: String,
        depth: Int,
    ): Pair<BbNode.Quote, String> {
        var rest = input.substring("[quote]".length)
        var author: String? = null
        var pid: Long? = null
        var tid: Long? = null

        // 头行前缀：[pid=pid,tid] 或 [pid=pid,tid,lou]（只认两段会漏掉三段形态，导致头行整行降级进正文）
        val pidHead = Regex("""^\[pid=(\d+)(?:,(\d+))?(?:,(\d+))?]([\s\S]*?)\[/pid]""").find(rest)
        if (pidHead != null) {
            pid = pidHead.groupValues[1].toLongOrNull()
            tid = pidHead.groupValues[2].toLongOrNull()
            rest = rest.substring(pidHead.range.last + 1)
        }
        // 头行 "Post by [uid=..]名字[/uid] (时间):"（含行尾空行）→ 提取作者并整行消费，
        // 避免"标题—引用内容"之间出现空行；头行不匹配（如正文普通加粗句）时原样保留。
        val afterHead = rest.trimStart(' ', '\n', '\r', '\t')
        val header = REPLY_HEADER.find(afterHead)
        if (header != null) {
            author = headerAuthor(header.groupValues[1])
            rest = afterHead.substring(header.range.last + 1)
        } else {
            rest = afterHead
        }

        // 找匹配的 [/quote]（支持嵌套：遇 [quote] 递归消费）
        val children = mutableListOf<BbNode>()
        var i = 0
        while (i < rest.length) {
            when {
                rest.startsWith("[quote]", i, ignoreCase = true) -> {
                    if (i > 0) children += parseChildren(rest.substring(0, i), depth)
                    val (nested, remainder) = parseQuote(rest.substring(i), depth + 1)
                    children += nested
                    rest = remainder
                    i = 0
                }
                rest.startsWith("[/quote]", i, ignoreCase = true) -> {
                    if (i > 0) children += parseChildren(rest.substring(0, i), depth)
                    return BbNode.Quote(author, pid, tid, trimOuterNewlines(children), depth) to
                        rest.substring(i + "[/quote]".length)
                }
                else -> i++
            }
        }
        // 未闭合：全部按内容处理
        children += parseChildren(rest, depth)
        return BbNode.Quote(author, pid, tid, trimOuterNewlines(children), depth) to ""
    }

    /** 头行作者名清理（去掉可能的冒号，避免"张三："里再拼一个冒号） */
    private fun headerAuthor(raw: String): String? =
        raw
            .trim()
            .trim(':', '：')
            .trim()
            .ifBlank { null }

    /** 去掉引用内容首尾的空行（头行已单独渲染，正文前后留白由渲染层统一控制） */
    private fun trimOuterNewlines(nodes: List<BbNode>): List<BbNode> = trimTrailingNewlines(trimLeadingNewlines(nodes))

    private fun trimLeadingNewlines(nodes: List<BbNode>): List<BbNode> {
        val index = nodes.indexOfFirst { it.isNotBlankText() }
        if (index == -1) return emptyList()
        if (index > 0) return nodes.drop(index)
        val first = nodes.first() as? BbNode.Text ?: return nodes
        val trimmed = first.text.trimStart('\n', '\r')
        return if (trimmed == first.text) nodes else listOf(BbNode.Text(trimmed)) + nodes.drop(1)
    }

    private fun trimTrailingNewlines(nodes: List<BbNode>): List<BbNode> {
        val index = nodes.indexOfLast { it.isNotBlankText() }
        if (index == -1) return emptyList()
        if (index < nodes.lastIndex) return nodes.take(index + 1)
        val last = nodes.last() as? BbNode.Text ?: return nodes
        val trimmed = last.text.trimEnd('\n', '\r')
        return if (trimmed == last.text) nodes else nodes.dropLast(1) + BbNode.Text(trimmed)
    }

    /** 非"纯空行文本"节点（用于边界空行裁剪） */
    private fun BbNode.isNotBlankText(): Boolean = this !is BbNode.Text || text.any { it != '\n' && it != '\r' }
}
