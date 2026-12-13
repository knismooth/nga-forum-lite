package com.nga.forumlite.core.network.spec

import com.nga.forumlite.core.network.spec.RequestSpec.HttpMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * spec 生成器测试：每个端点的网关、参数、签名值顺序、checksum 标记。
 */
class SpecRegistryTest {
    @Test
    fun `B1 版块树 - 无签名值 - GET app_api`() {
        val spec = SpecRegistry.boardCategory()
        assertEquals(Endpoint.AppApi("home", "category"), spec.endpoint)
        assertEquals(listOf<String>(), spec.signValues)
        assertFalse(spec.needChecksum)
        assertEquals(HttpMethod.POST, spec.method)
    }

    @Test
    fun `B3 主题列表 - 签名值 fid - fid 356 改写 323`() {
        val spec = SpecRegistry.topicList("356", stid = "5", page = 2, recommend = 1)
        assertEquals("323", spec.params["fid"], "fid==356 时服务端要求改写为 323")
        assertEquals(listOf("323"), spec.signValues, "签名值取改写后的 fid")
        assertEquals("2", spec.params["page"])
        assertEquals("1", spec.params["recommend"])
    }

    @Test
    fun `B4 排序参数 order_by 注入`() {
        val spec = SpecRegistry.topicList("123", orderBy = "lastpostdesc")
        assertEquals("lastpostdesc", spec.params["order_by"])
    }

    @Test
    fun `P1 楼层列表 - 签名值顺序 tid pid giftId authorUid authorName`() {
        val spec = SpecRegistry.postList(tid = 123, page = 1, pid = 456, giftId = "", authorUid = "789", authorName = "张三")
        assertEquals(listOf("123", "", "", "789", "张三"), spec.signValues)
        assertEquals(HttpMethod.POST, spec.method)
    }

    @Test
    fun `P1 通知定位 opt=64`() {
        val spec = SpecRegistry.postList(tid = 1, isNotification = true)
        assertEquals("64", spec.params["opt"])
    }

    @Test
    fun `P2 发主题 - 签名值 fid subject content - CK`() {
        val spec = SpecRegistry.newTopic(fid = "335", subject = "标题", content = "正文")
        assertEquals(listOf("335", "标题", "正文"), spec.signValues)
        assertTrue(spec.needChecksum)
        assertEquals(HttpMethod.POST, spec.method)
    }

    @Test
    fun `P2 投票参数 newvote 系列`() {
        val spec =
            SpecRegistry.newTopic(
                fid = "335",
                subject = "投票帖",
                content = "正文",
                vote = SpecRegistry.NewVoteParams(options = listOf("选项A", "选项B"), maxChoices = 2, durationDays = 3),
            )
        assertEquals("选项A\t选项B", spec.params["newvote"])
        assertEquals("0", spec.params["newvote_type"])
        assertEquals("2", spec.params["newvote_max"])
        assertEquals("3", spec.params["newvote_end"])
    }

    @Test
    fun `P3 回复 - 签名值 tid content（无 pid）- CK`() {
        val spec =
            SpecRegistry.replyOrQuoteOrModify(
                act = SpecRegistry.PostAct.REPLY,
                tid = 100,
                pid = 200,
                fid = "335",
                content = "回复内容",
            )
        assertEquals(listOf("100", "回复内容"), spec.signValues)
        assertEquals("200", spec.params["pid"]) // pid 是业务参数但不参与签名
        assertEquals("0", spec.params["anony"])
        assertEquals("false", spec.params["mention"])
        assertTrue(spec.needChecksum)
        assertEquals(Endpoint.AppApi("post", "reply"), spec.endpoint)
    }

    @Test
    fun `P10 赞踩 - 签名值 tid pid value`() {
        val spec = SpecRegistry.recommend(tid = 100, pid = 200, value = 1, atPage = 1)
        assertEquals(listOf("100", "200", "1"), spec.signValues)
        assertEquals(HttpMethod.POST, spec.method)
    }

    @Test
    fun `P6 贴条 - 签名值 tid content - CK`() {
        val spec = SpecRegistry.tieTiao(100, "贴条")
        assertEquals(listOf("100", "贴条"), spec.signValues)
        assertTrue(spec.needChecksum)
    }

    @Test
    fun `P7 风控预检 - 签名值 tid content`() {
        val spec = SpecRegistry.postCheck(tid = 100, action = "reply")
        assertEquals(listOf("reply"), spec.signValues)
        assertFalse(spec.needChecksum)
    }

    @Test
    fun `M6 通知列表 - 签名值 time_limit - CK`() {
        val spec = SpecRegistry.notificationList(get = "111", timeLimit = "1752600000")
        assertEquals(listOf<String>(), spec.signValues)
        assertTrue(spec.needChecksum)
        assertEquals(HttpMethod.POST, spec.method)
    }

    @Test
    fun `L1 邮箱登录 - nuke - 签名值 email password_enc`() {
        val spec = SpecRegistry.loginByEmail("a@b.com", "cGFzcw==")
        assertEquals(Endpoint.Nuke(act = "login"), spec.endpoint)
        assertEquals(listOf("a@b.com", "cGFzcw=="), spec.signValues)
        assertEquals(HttpMethod.POST, spec.method)
        assertEquals("1010", spec.params["app_id"])
    }

    @Test
    fun `L2 iflogin - 占位 trackid 默认值`() {
        val spec = SpecRegistry.ifLogin("1", "tok", device = "device-token")
        assertEquals(SpecRegistry.PLACEHOLDER_TRACKID, spec.params["trackid"])
        assertEquals("android;device-token", spec.params["device"])
        assertEquals(Endpoint.Nuke(lib = "login", act = "iflogin"), spec.endpoint)
    }

    @Test
    fun `F4 版块收藏 - output 14`() {
        val spec = SpecRegistry.favorBoards()
        assertEquals(OutputMode.JSON_14, spec.output)
    }

    @Test
    fun `BL5 屏蔽词 - 签名值 data - POST nuke`() {
        val spec = SpecRegistry.blockWordsSave("1\n词\t词\t\n")
        assertEquals(listOf("1\n词\t词\t\n"), spec.signValues)
        assertEquals(HttpMethod.POST, spec.method)
        assertEquals(Endpoint.Nuke(lib = "ucp", act = "set_block_word"), spec.endpoint)
    }

    @Test
    fun `B7 搜索 - 签名值 key - table=7`() {
        val spec = SpecRegistry.searchTopics("米哈游", page = 1, fid = "335")
        assertEquals(listOf("米哈游"), spec.signValues)
        assertEquals("7", spec.params["table"])
    }

    @Test
    fun `M3 发私信 - 签名值 subject content to - inchst 空串`() {
        val spec = SpecRegistry.messageSend("10086", "打招呼", "你好")
        assertEquals(listOf("打招呼", "你好", "10086"), spec.signValues)
        assertEquals("", spec.params["__inchst"])
        assertEquals(HttpMethod.POST, spec.method)
    }

    @Test
    fun `M4 回复私信 - 签名值 subject content did - inchst 空串`() {
        val spec = SpecRegistry.messageReply(5759651L, "私信测试", "回复内容")
        assertEquals(listOf("私信测试", "回复内容", "5759651"), spec.signValues)
        assertEquals("", spec.params["__inchst"])
        assertEquals(HttpMethod.POST, spec.method)
    }
}
