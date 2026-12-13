package com.nga.forumlite.core.model

import kotlin.test.Test
import kotlin.test.assertTrue

/** 主题列表完整响应解析：含 header 元数据、titlefont_api 对象、混合类型 fid 等服务端真实形态。 */
class TopicListParsingTest {
    @Test
    fun `主题列表完整响应解析`() {
        val text = javaClass.getResourceAsStream("/samples/topic_list_full.json")!!.bufferedReader().readText()
        val info = NgaJson.decodeFromString(TopicListInfo.serializer(), text)
        assertTrue(info.data.isNotEmpty(), "主题列表不应为空")
        assertTrue(info.data.all { it.tid > 0 }, "tid 应正常解析")
        assertTrue(info.data.any { it.subject.isNotBlank() }, "主题标题应正常解析")
    }
}
