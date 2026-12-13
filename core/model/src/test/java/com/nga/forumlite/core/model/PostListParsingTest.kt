package com.nga.forumlite.core.model

import kotlinx.serialization.builtins.ListSerializer
import kotlin.test.Test
import kotlin.test.assertTrue

/** 楼层列表完整响应解析：含作者信息、附件、楼中楼、特殊帖型 content 等服务端真实形态。 */
class PostListParsingTest {
    @Test
    fun `楼层列表完整响应解析`() {
        val text = javaClass.getResourceAsStream("/samples/post_list_full.json")!!.bufferedReader().readText()
        val bean = NgaJson.decodeFromString(CommonDataBean.serializer(ListSerializer(Post.serializer())), text)
        val posts = bean.result ?: emptyList()
        assertTrue(posts.isNotEmpty(), "楼层列表不应为空")
        assertTrue(posts.all { it.pid >= 0 }, "pid 应正常解析（主楼 pid=0 属正常）")
        assertTrue(posts.any { it.author.username.isNotBlank() }, "作者名应正常解析")
        assertTrue(posts.any { it.content.isNotBlank() }, "正文应正常解析")
    }
}
