package com.nga.forumlite.core.bbcode

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** 验收（BBCode 解析缓存命中率检查）：同内容返回同一 AST 实例，命中率正确。 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BbParseCacheTest {
    @Test
    fun `同内容命中同一 AST 实例`() {
        BbParseCache.clear()
        val content = "[b]加粗[/b][s:ng:1]内容"
        val first = BbParseCache.parse(content)
        val second = BbParseCache.parse(content)
        assertSame("缓存命中返回同一实例", first, second)
    }

    @Test
    fun `不同内容不串缓存`() {
        BbParseCache.clear()
        val a = BbParseCache.parse("[b]a[/b]")
        val b = BbParseCache.parse("[i]b[/i]")
        assertEquals("a", (a[0] as BbNode.Styled).let { (it.children[0] as BbNode.Text).text })
        assertEquals("b", (b[0] as BbNode.Styled).let { (it.children[0] as BbNode.Text).text })
    }

    @Test
    fun `命中率统计`() {
        BbParseCache.clear()
        val h0 = BbParseCache.hitCount()
        val m0 = BbParseCache.missCount()
        BbParseCache.parse("[b]1[/b]")
        BbParseCache.parse("[b]1[/b]")
        BbParseCache.parse("[b]2[/b]")
        val hits = BbParseCache.hitCount() - h0
        val misses = BbParseCache.missCount() - m0
        assertEquals(1, hits)
        assertEquals(2, misses)
    }
}
