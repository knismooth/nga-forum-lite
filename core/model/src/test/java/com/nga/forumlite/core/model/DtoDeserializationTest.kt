package com.nga.forumlite.core.model

import kotlinx.serialization.builtins.ListSerializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * DTO 反序列化测试：用匿名化的响应样本覆盖登录、版块树、主题列表、楼层、私信、通知、搜索等结构，
 * 并验证未知字段/缺省字段的容忍行为（服务端字段会随版本增减）。
 */
class DtoDeserializationTest {
    private fun <T> parse(
        resource: String,
        serializer: kotlinx.serialization.DeserializationStrategy<T>,
    ): T {
        val text = javaClass.getResourceAsStream("/samples/$resource")!!.bufferedReader().readText()
        return NgaJson.decodeFromString(serializer, text)
    }

    @Test
    fun `登录响应 LoginDataBean`() {
        val bean = parse("login.json", CommonDataBean.serializer(ListSerializer(LoginDataBean.serializer())))
        val login = bean.result!!.first()
        assertEquals("12345", login.uid)
        assertEquals("tok-abc", login.token)
        assertEquals("张三", login.username)
        assertEquals("a@example.com", login.email)
    }

    @Test
    fun `版块树 Category Forum Group（版块在 groups 内）`() {
        val bean = parse("category.json", BoardTreeResponse.serializer())
        val cats = bean.allCategories()
        assertEquals(3, cats.size, "推荐分类 + result 两个分类")
        assertEquals("推荐版块", cats[0].name)
        val cat = cats[1]
        assertEquals("网事杂谈", cat.name)
        assertEquals("other", cat.categoryId)
        assertEquals(3, cat.allForums().size)
        assertEquals("-7", cat.allForums()[0].fid, "fid int 负值统一转 String")
        assertEquals("晴风村", cat.allForums()[1].name)
        assertEquals("议事厅", cats[2].allForums()[0].nameshort)
    }

    @Test
    fun `主题列表 TopicListInfo - 位掩码标签`() {
        val bean = parse("topic_list.json", CommonDataBean.serializer(TopicListInfo.serializer()))
        val info = bean.result!!
        assertEquals(2, info.data.size)
        val locked = info.data[0]
        assertTrue(locked.isLocked, "type=1024 → 锁定")
        assertTrue(!info.data[1].isLocked)
        assertEquals(42, locked.replies)
    }

    @Test
    fun `楼层列表 Post - 附件 URL 解析 - 楼中楼`() {
        val bean = parse("post_list.json", CommonDataBean.serializer(ListSerializer(Post.serializer())))
        val posts = bean.result!!
        assertEquals(2, posts.size)
        val p = posts[0]
        assertEquals(20001, p.pid)
        assertEquals("张三", p.author.username)
        assertTrue(p.content.startsWith("[b]正文[/b]"))
        assertEquals(1, p.attachImageUrls().size)
        assertTrue(p.attachImageUrls()[0].contains("mon_202401"))
        assertEquals(1, posts[1].replys.size)
        assertEquals(20003, posts[1].replys[0].pid)
    }

    @Test
    fun `私信会话 Dialogue`() {
        val bean = parse("dialogue_list.json", CommonDataBean.serializer(ListSerializer(Dialogue.serializer())))
        val d = bean.result!!.first()
        assertEquals(5001, d.did)
        assertEquals("发信人", d.fromUsername)
        assertEquals(3, d.postsNum)
    }

    @Test
    fun `私信详情 MessageDetail - uid 0 为系统消息`() {
        val bean = parse("message_detail.json", CommonDataBean.serializer(ListSerializer(MessageDetail.serializer())))
        val list = bean.result!!
        assertEquals(2, list.size)
        assertEquals("111", list[0].user.uid)
        assertEquals("0", list[1].user.uid)
    }

    @Test
    fun `系统通知 NotificationObj - 模板号与已读`() {
        val bean = parse("notification.json", CommonDataBean.serializer(ListSerializer(NotificationObj.serializer())))
        val list = bean.result!!
        assertEquals("1", list[0].type)
        assertTrue(!list[0].read)
        assertTrue(list[1].read)
        assertEquals("张三", list[0].fromUname)
    }

    @Test
    fun `搜索联想 SearchRecommend - 字符串与对象混合`() {
        val bean = parse("search_recommend.json", CommonDataBean.serializer(SearchRecommend.serializer()))
        val words = bean.result!!.words()
        assertEquals(4, words.size)
        assertEquals("明日方舟", words[3])
    }

    @Test
    fun `未知字段与缺省字段容忍`() {
        val bean = parse("category.json", BoardTreeResponse.serializer())
        // 未携带的可选字段走缺省兜底，不抛异常
        assertEquals("", bean.result[0].allForums()[0].icon)
    }
}
