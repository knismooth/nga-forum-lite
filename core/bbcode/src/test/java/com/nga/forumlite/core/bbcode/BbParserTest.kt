package com.nga.forumlite.core.bbcode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验收：四阶段解析器覆盖 b/i/u/color/size/quote/pid 跳转/mask 刮刮卡/嵌套引用折叠/图片/表情/未知标签降级
 * （界面规范）。
 */
class BbParserTest {
    @Test
    fun `加粗斜体下划线删除线`() {
        val nodes = BbParser.parse("[b]加粗[/b][i]斜体[/i][u]下划线[/u][del]删除[/del]")
        val styles = nodes.filterIsInstance<BbNode.Styled>()
        assertEquals(4, styles.size)
        assertTrue(styles[0].style.bold)
        assertTrue(styles[1].style.italic)
        assertTrue(styles[2].style.underline)
        assertTrue(styles[3].style.strikethrough)
    }

    @Test
    fun `color 与 size`() {
        val nodes = BbParser.parse("[color=red]红字[/color][size=150%]大字[/size]")
        val styles = nodes.filterIsInstance<BbNode.Styled>()
        assertEquals("red", styles[0].style.color)
        assertEquals(150, styles[1].style.size)
    }

    @Test
    fun `quote 带 pid 头 - 提取 author pid tid`() {
        val nodes =
            BbParser.parse(
                "[quote][pid=20001,1001]原帖标题[/pid][b]Reply to [pid=20001]Reply[/pid] Post by [uid=12345]张三[/uid][/b]引用内容[/quote]",
            )
        val quote = nodes.filterIsInstance<BbNode.Quote>().first()
        assertEquals(20001L, quote.pid)
        assertEquals(1001L, quote.tid)
        assertEquals("张三", quote.author)
        assertTrue(quote.children.filterIsInstance<BbNode.Text>().any { it.text.contains("引用内容") })
    }

    @Test
    fun `quote 三段 pid 头 - 提取 author 并吃掉头行空行`() {
        val nodes =
            BbParser.parse(
                "[quote][pid=878560442,47379483,1]Reply[/pid] [b]Post by [uid=66811714]测试用户[/uid] " +
                    "(2026-08-15 21:44):[/b]\n\n引用内容。[/quote]正文",
            )
        val quote = nodes.filterIsInstance<BbNode.Quote>().first()
        assertEquals(878560442L, quote.pid)
        assertEquals(47379483L, quote.tid)
        assertEquals("测试用户", quote.author)
        val quoted = quote.children.filterIsInstance<BbNode.Text>().joinToString("") { it.text }
        assertTrue("头行不应留在引用内容里", !quoted.contains("Post by"))
        assertTrue("引用内容不应以空行开头", !quoted.startsWith("\n"))
        assertEquals("引用块后的正文紧跟其后（换行交给渲染层）", "正文", (nodes.last() as BbNode.Text).text)
    }

    @Test
    fun `直接回复标记 - 首行头转独立标题且不留空行`() {
        val nodes =
            BbParser.parse(
                "[b]Reply to [pid=878611620,47382560,8]Reply[/pid] [b]Post by [uid=38718446]测试用户[/uid] " +
                    "(2026-08-16 14:27):[/b][/b]\n[s:ac:哭笑]正文内容",
            )
        val header = nodes.filterIsInstance<BbNode.ReplyHeader>().first()
        assertEquals("测试用户", header.author)
        val body = nodes.filterIsInstance<BbNode.Text>().joinToString("") { it.text }
        assertTrue("标题不应重复出现在正文", !body.contains("Post by"))
        assertTrue("标题与正文之间不留空行", !body.startsWith("\n"))
        assertTrue(body.contains("正文内容"))
    }

    @Test
    fun `嵌套引用 - 深度递增（折叠渲染依据）`() {
        val nodes = BbParser.parse("[quote]外层[quote]内层[/quote]尾部[/quote]")
        val outer = nodes.filterIsInstance<BbNode.Quote>().first()
        assertEquals(0, outer.depth)
        val inner = outer.children.filterIsInstance<BbNode.Quote>().first()
        assertEquals(1, inner.depth)
    }

    @Test
    fun `pid 链接 - 多 pid 逗号分隔（跳楼定位）`() {
        val nodes = BbParser.parse("[pid=456,789]引用楼[/pid]")
        val link = nodes.filterIsInstance<BbNode.PidLink>().first()
        assertEquals(listOf(456L, 789L), link.pids)
        assertEquals("引用楼", link.label)
    }

    @Test
    fun `tid 链接 - 主题跳转`() {
        val nodes = BbParser.parse("[tid=10086]主题标题[/tid]")
        val link = nodes.filterIsInstance<BbNode.TopicLink>().first()
        assertEquals(10086L, link.tid)
        assertEquals("主题标题", link.label)
    }

    @Test
    fun `mask 刮刮卡`() {
        val nodes = BbParser.parse("[mask]剧透内容[/mask]")
        val mask = nodes.filterIsInstance<BbNode.Mask>().first()
        assertEquals("剧透内容", mask.text)
    }

    @Test
    fun `code 块`() {
        val nodes = BbParser.parse("[code]val x = 1[/code]")
        assertEquals("val x = 1", nodes.filterIsInstance<BbNode.Code>().first().text)
    }

    @Test
    fun `图片 img 标签`() {
        val nodes = BbParser.parse("[img]http://img.nga.178.com/attachments/mon_202401/01/-7Q2t.jpg[/img]")
        val img = nodes.filterIsInstance<BbNode.Image>().first()
        assertEquals("http://img.nga.178.com/attachments/mon_202401/01/-7Q2t.jpg", img.url)
    }

    @Test
    fun `表情 - 六组正则`() {
        val nodes = BbParser.parse("[s:ac:偷笑][s:a2:04][s:dt:1][s:pst:1][s:pg:1][s:ng:1]")
        val emojis = nodes.filterIsInstance<BbNode.Emoji>()
        assertEquals(6, emojis.size)
        assertEquals(listOf("ac", "a2", "dt", "pst", "pg", "ng"), emojis.map { it.group })
    }

    @Test
    fun `未知标签降级为原文`() {
        val nodes = BbParser.parse("开头[unknown=1]内容[/unknown]结尾")
        val text = nodes.filterIsInstance<BbNode.Text>().joinToString("") { it.text }
        val raw = nodes.filterIsInstance<BbNode.Raw>().joinToString("") { it.text }
        assertTrue("未知标签不丢内容", (text + raw).contains("[unknown=1]"))
        assertTrue((text + raw).contains("结尾"))
    }

    @Test
    fun `url 链接 - 带参数与不带参数`() {
        val nodes = BbParser.parse("[url=https://nga.178.com/read.php?tid=1]文章[/url][url]https://bbs.nga.cn[/url]")
        val links = nodes.filterIsInstance<BbNode.UrlLink>()
        assertEquals("https://nga.178.com/read.php?tid=1", links[0].url)
        assertEquals(null, links[1].url)
    }

    @Test
    fun `list 列表 - 无序与有序`() {
        val nodes = BbParser.parse("[list][*]甲[*]乙[/list][list=1][*]一[*]二[/list]")
        val lists = nodes.filterIsInstance<BbNode.ListBlock>()
        assertEquals(2, lists.size)
        assertTrue(!lists[0].ordered)
        assertTrue(lists[1].ordered)
        assertEquals(2, lists[0].items.size)
    }

    @Test
    fun `align 对齐`() {
        val nodes = BbParser.parse("[align=center]居中[/align]")
        val align = nodes.filterIsInstance<BbNode.Align>().first()
        assertEquals(BbNode.Alignment.CENTER, align.alignment)
    }

    @Test
    fun `纯文本无标签`() {
        val nodes = BbParser.parse("普通文本")
        assertEquals(1, nodes.size)
        assertEquals("普通文本", (nodes[0] as BbNode.Text).text)
    }
}
