package com.nga.forumlite.feature.user

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BL4/BL5 data 格式转换单测（纯 JUnit4，无 Android/Robolectric 依赖）。
 * 格式：`1\n词\t词\t\n...`，第一行固定 "1"，词条 \t 分隔、行尾 \t\n 收尾。
 */
class BlockWordFormatTest {
    @Test
    fun `解析 - 单行词条`() {
        assertEquals(listOf("词1", "词2"), BlockWordFormat.parse("1\n词1\t词2\t\n"))
    }

    @Test
    fun `解析 - 多行词条`() {
        assertEquals(listOf("a", "b", "c"), BlockWordFormat.parse("1\na\tb\t\nc\t\n"))
    }

    @Test
    fun `解析 - 无词条`() {
        assertTrue(BlockWordFormat.parse("").isEmpty())
        assertTrue(BlockWordFormat.parse("1").isEmpty())
        assertTrue(BlockWordFormat.parse("1\n\t\t\n").isEmpty())
        assertTrue(BlockWordFormat.parse("1\n \t \t \n").isEmpty())
    }

    @Test
    fun `解析 - 去重`() {
        assertEquals(listOf("a", "b"), BlockWordFormat.parse("1\na\tb\ta\t\n"))
    }

    @Test
    fun `解析 - 去空白`() {
        assertEquals(listOf("a", "b"), BlockWordFormat.parse("1\n a \t b \t\n"))
    }

    @Test
    fun `序列化 - 单行词条`() {
        assertEquals("1\n词1\t词2\t\n", BlockWordFormat.serialize(listOf("词1", "词2")))
    }

    @Test
    fun `序列化 - 去重与去空白`() {
        assertEquals("1\na\tb\t\n", BlockWordFormat.serialize(listOf("a", "a", " b ", "")))
    }

    @Test
    fun `序列化 - 空列表`() {
        assertEquals("1\n\t\n", BlockWordFormat.serialize(emptyList()))
    }

    @Test
    fun `往返一致`() {
        val words = listOf("a", "b", "c")
        assertEquals(words, BlockWordFormat.parse(BlockWordFormat.serialize(words)))
    }

    @Test
    fun `序列化结果首行固定 1`() {
        val data = BlockWordFormat.serialize(listOf("x"))
        assertTrue(data.startsWith("1\n"))
        assertEquals("1", data.substringBefore('\n'))
    }
}
