package com.nga.forumlite.feature.user

/**
 * 屏蔽词 data 格式转换（BL4/BL5，接口参考）。
 *
 * 云端 data 结构：`1\n词\t词\t\n...` —— 第一行固定 "1"（头），
 * 其余行词条以 \t 分隔、行尾以 \t\n 收尾（服务端 ShieldKeyword 云端同步格式）。
 * 纯函数实现，便于 JUnit4 单测。
 */
object BlockWordFormat {
    private const val HEADER_LINE = "1"

    /** 云端 data → 词列表（丢弃头行，按 \t 拆分，去空白、去重） */
    fun parse(data: String): List<String> =
        data
            .split('\n')
            .drop(1) // 第一行固定 "1"
            .flatMap { line -> line.split('\t') }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    /** 词列表 → 云端 data（`1\n` + 词以 \t 连接 + `\t\n` 收尾；去空白、去重；
     * 词内 \t/\n 清洗为空格——避免破坏服务端分隔格式报 code=1） */
    fun serialize(words: List<String>): String {
        val clean =
            words
                .map { it.trim().replace('\t', ' ').replace('\n', ' ') }
                .filter { it.isNotBlank() }
                .distinct()
        return buildString {
            append(HEADER_LINE).append('\n')
            clean.forEachIndexed { index, word ->
                if (index > 0) append('\t')
                append(word)
            }
            append("\t\n")
        }
    }
}
