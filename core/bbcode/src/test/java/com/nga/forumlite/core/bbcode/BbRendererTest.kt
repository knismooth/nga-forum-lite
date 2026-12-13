package com.nga.forumlite.core.bbcode

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 楼层正文渲染验收：
 * ① 引用/回复块标题与内容之间不留空行，引用内容与正文之间空一行；
 * ② 引用块整体降淡；
 * ③ 超链接（[url] 标签 / 裸网址）生成可点链接，点击回调拿到规范化后的浏览器地址。
 */
class BbRendererTest {
    private val base = Color(0xFF121212)

    private fun renderText(
        content: String,
        onClick: (String) -> Unit = {},
    ): String =
        BbRenderer
            .render(
                nodes = BbParser.parse(content),
                baseColor = base,
                clickHandler = BbRenderer.ClickHandler(onUrlClick = onClick),
            ).annotated.text

    @Test
    fun `引用块 - 标题与内容紧贴且与正文空一行`() {
        val text =
            renderText(
                "[quote][pid=878560442,47379483,1]Reply[/pid] [b]Post by [uid=66811714]测试用户[/uid] " +
                    "(2026-08-15 21:44):[/b]\n\n引用内容。[/quote]正文",
            )
        assertEquals("引用自 测试用户：\n引用内容。\n\n正文", text)
    }

    @Test
    fun `引用块结尾 - 没有正文时不留空行`() {
        val text =
            renderText(
                "[quote][pid=1,2,3]Reply[/pid] [b]Post by [uid=9]张三[/uid] (2026-08-15 21:44):[/b]\n\n引用内容[/quote]",
            )
        assertEquals("引用自 张三：\n引用内容", text)
    }

    @Test
    fun `回复标记 - 标题单独一行且与正文无空行`() {
        val text =
            renderText(
                "[b]Reply to [pid=878611620,47382560,8]Reply[/pid] [b]Post by [uid=38718446]李四[/uid] " +
                    "(2026-08-16 14:27):[/b][/b]\n正文",
            )
        assertEquals("回复 李四：\n正文", text)
    }

    @Test
    fun `引用块 - 整块文字降淡`() {
        val annotated = BbRenderer.render(BbParser.parse("[quote]引用内容[/quote]正文"), base).annotated
        val quoteSpan = annotated.spanStyles.firstOrNull { it.start == 0 && it.end < annotated.length }
        assertNotNull("引用块应有独立的淡化样式", quoteSpan)
        assertTrue("引用块用色应比正文浅", quoteSpan!!.item.color.alpha < 0.9f)
    }

    @Test
    fun `url 标签 - 补全协议并可点击`() {
        var clicked: String? = null
        val annotated =
            BbRenderer
                .render(
                    nodes = BbParser.parse("[url=www.example.com/a?b=1]示例[/url]"),
                    baseColor = base,
                    clickHandler = BbRenderer.ClickHandler(onUrlClick = { clicked = it }),
                ).annotated
        assertEquals("示例", annotated.text)
        val link = annotated.getLinkAnnotations(0, annotated.length).firstOrNull()
        assertNotNull("应生成可点链接", link)
        val item = link!!.item as LinkAnnotation.Clickable
        item.linkInteractionListener?.onClick(item)
        assertEquals("https://www.example.com/a?b=1", clicked)
    }

    @Test
    fun `裸网址 - 自动识别并可点击`() {
        var clicked: String? = null
        val annotated =
            BbRenderer
                .render(
                    nodes = BbParser.parse("看这个 https://example.com/a 谢谢"),
                    baseColor = base,
                    clickHandler = BbRenderer.ClickHandler(onUrlClick = { clicked = it }),
                ).annotated
        assertEquals("看这个 https://example.com/a 谢谢", annotated.text)
        val link = annotated.getLinkAnnotations(0, annotated.length).firstOrNull()
        assertNotNull("裸网址应生成可点链接", link)
        val item = link!!.item as LinkAnnotation.Clickable
        item.linkInteractionListener?.onClick(item)
        assertEquals("https://example.com/a", clicked)
    }

    @Test
    fun `危险协议 - 不生成链接`() {
        val annotated =
            BbRenderer
                .render(
                    nodes = BbParser.parse("[url=javascript:alert(1)]点我[/url]"),
                    baseColor = base,
                    clickHandler = BbRenderer.ClickHandler(),
                ).annotated
        assertEquals("点我", annotated.text)
        assertTrue(annotated.getLinkAnnotations(0, annotated.length).isEmpty())
    }

    @Test
    fun `normalizeUrl - 协议与站内相对地址`() {
        assertEquals("https://a.com/x", BbRenderer.normalizeUrl("https://a.com/x"))
        assertEquals("http://a.com/x", BbRenderer.normalizeUrl("http://a.com/x"))
        assertEquals("https://a.com/x", BbRenderer.normalizeUrl("//a.com/x"))
        assertEquals("https://ngabbs.com/read.php?tid=1", BbRenderer.normalizeUrl("/read.php?tid=1"))
        assertEquals("https://www.a.com", BbRenderer.normalizeUrl("www.a.com"))
        assertNull(BbRenderer.normalizeUrl("javascript:alert(1)"))
        assertNull(BbRenderer.normalizeUrl("   "))
    }

    @Test
    fun `url 标签标签文字不重复生成链接`() {
        val annotated =
            BbRenderer
                .render(
                    nodes = BbParser.parse("[url]https://example.com/a[/url]"),
                    baseColor = base,
                    clickHandler = BbRenderer.ClickHandler(),
                ).annotated
        assertEquals(1, annotated.getLinkAnnotations(0, annotated.length).size)
    }
}
