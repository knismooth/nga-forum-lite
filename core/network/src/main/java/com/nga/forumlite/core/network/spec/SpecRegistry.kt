package com.nga.forumlite.core.network.spec

import com.nga.forumlite.core.network.spec.RequestSpec.HttpMethod

/**
 * 全部端点 spec 注册表（按 接口参考 表逐条录入：网关/参数/签名值顺序/CK/__output）。
 *
 * 签名值列即调用点拼接顺序（协议零改动原则：改动必须同步接口参考并补充测试）。
 * 变量语义：fid=版块 stid=子版 tid=主题 pid=楼层 did=会话 uid=用户 key=关键词 page=页码(1 起)。
 */
object SpecRegistry {
    // ---------- 登录与会话 ----------

    /** 邮箱密码登录（nuke _act=login，POST；password 须先经 PasswordCrypto 加密） */
    fun loginByEmail(
        email: String,
        passwordEnc: String,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(act = "login"),
            params =
                linkedMapOf(
                    "email" to email,
                    "app_id" to APP_ID,
                    "password" to passwordEnc,
                ),
            signValues = listOf(email, passwordEnc),
            method = HttpMethod.POST,
        )

    /** 快速登录/切号（nuke __lib=login&__act=iflogin，POST；trackid 用固定占位符，见 架构说明。
     * 实测（curl）：__output=14 时 result 为数组、12 为对象；占位 trackid 被服务端接受） */
    fun ifLogin(
        uid: String,
        token: String,
        trackId: String = PLACEHOLDER_TRACKID,
        device: String,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "login", act = "iflogin"),
            params =
                linkedMapOf(
                    "access_uid" to uid,
                    "access_token" to token,
                    "trackid" to trackId,
                    "device" to "android;$device",
                ),
            output = OutputMode.JSON_14,
            method = HttpMethod.POST,
        )

    /** L3 登出 */
    fun logout(): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "login", act = "logout"),
            params = linkedMapOf("logout_current_only" to "1"),
            output = OutputMode.JSON_12,
            method = HttpMethod.POST,
        )

    // ---------- 版块与主题（B） ----------

    /** B1 版块分类树 */
    fun boardCategory(): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "home", act = "category"),
            params = linkedMapOf("_v" to "2"),
            method = HttpMethod.POST, // app_api 系均为 POST form 提交
        )

    /** B2 首页专栏 */
    fun homeColumns(fid: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "home", act = "appcolumns"),
            signValues = listOf(fid),
            method = HttpMethod.POST, // app_api 系全 POST（实测 GET 被拒 code=4）
        )

    /** B3/B4 主题列表（fid==356 时改写为 323，服务端行为） */
    fun topicList(
        fid: String,
        stid: String = "",
        page: Int = 1,
        recommend: Int = 0,
        orderBy: String? = null,
    ): RequestSpec {
        val effectiveFid = if (fid == "356") "323" else fid
        val params =
            linkedMapOf(
                "fid" to effectiveFid,
                "stid" to stid,
                "page" to page.toString(),
            )
        // recommend 仅在非 0 时携带（恒发 0 会被服务端判参数错误 code=4）
        if (recommend != 0) params["recommend"] = recommend.toString()
        if (orderBy != null) params["order_by"] = orderBy
        return RequestSpec(
            endpoint = Endpoint.AppApi(lib = "subject", act = "list"),
            params = params,
            signValues = listOf(effectiveFid),
            method = HttpMethod.POST, // app_api 系全 POST（实测 GET 被拒 code=4）
        )
    }

    /** B5 置顶主题；（curl 枚举）：topped 参数 = fid，签名值 = [fid]（传 "1" 会 code=2048 未指定版面 / 无签名 code=5） */
    fun toppedTopics(
        fid: String,
        page: Int = 1,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "subject", act = "topped"),
            params = linkedMapOf("topped" to fid, "page" to page.toString()),
            signValues = listOf(fid),
            method = HttpMethod.POST, // app_api 系全 POST（实测 GET 被拒 code=4）
        )

    /** B6 热帖/精华 */
    fun hotTopics(
        fid: String,
        days: Int,
        page: Int = 1,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "subject", act = "hot"),
            params = linkedMapOf("fid" to fid, "days" to days.toString(), "page" to page.toString()),
            signValues = listOf(fid),
            method = HttpMethod.POST, // app_api 系全 POST（实测 GET 被拒 code=4）
        )

    /** B7 主题搜索 */
    fun searchTopics(
        key: String,
        page: Int = 1,
        fid: String = "",
        recommend: Int = 0,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "subject", act = "search"),
            params =
                linkedMapOf(
                    "key" to key,
                    "page" to page.toString(),
                    "fid" to fid,
                    "table" to "7",
                    "recommend" to recommend.toString(),
                ),
            signValues = listOf(key),
            method = HttpMethod.POST, // app_api 系全 POST（实测 GET 被拒 code=4）
        )

    /** B8 版块搜索 */
    fun searchForums(
        key: String,
        page: Int = 1,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "forum", act = "search"),
            params = linkedMapOf("key" to key, "page" to page.toString()),
            signValues = listOf(key),
            method = HttpMethod.POST, // app_api 系全 POST（实测 GET 被拒 code=4）
        )

    /** B9 搜索联想（nuke search/instant_search） */
    fun searchSuggest(word: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "search", act = "instant_search"),
            params = linkedMapOf("word" to word),
            signValues = listOf(word),
        )

    /** B10 主题类型（发帖可选分类） */
    fun titleTypes(fid: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "post", act = "titletype"),
            params = linkedMapOf("fid" to fid),
            method = HttpMethod.POST, // app_api 系全 POST（实测 GET 被拒 code=4）
        )

    /** B11 版块权限 */
    fun viewPrivilege(): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "view_privilege", act = "view"),
        )

    /** B12 推荐主题（收藏版块聚合） */
    fun recommendByFids(fids: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "load_topic", act = "load_recommend_by_fid"),
            params = linkedMapOf("fids" to fids),
        )

    // ---------- 帖子 ----------

    /** 楼层列表（opt=位掩码；type=notification 时 opt=64） */
    fun postList(
        tid: Long,
        page: Int = 1,
        pid: Long = 0,
        opt: String = "",
        uid: String = "",
        authorUid: String = "",
        authorName: String = "",
        giftId: String = "",
        isNotification: Boolean = false,
    ): RequestSpec {
        val effectiveOpt = if (isNotification) "64" else opt
        return RequestSpec(
            endpoint = Endpoint.AppApi(lib = "post", act = "list"),
            params =
                linkedMapOf(
                    "tid" to tid.toString(),
                    "page" to page.toString(),
                    "pid" to pid.toString(),
                    "opt" to effectiveOpt,
                    "uid" to uid,
                ),
            // 实测：pid 为业务参数但不参与签名（跳楼请求 sign 仅含 tid）
            signValues = listOf(tid.toString(), "", giftId, authorUid, authorName),
            method = HttpMethod.POST,
        )
    }

    /** 发主题（CK；投票参数：newvote=选项拼接 newvote_type="0" newvote_max=N newvote_end=时长） */
    fun newTopic(
        fid: String,
        subject: String,
        content: String,
        action: String = "",
        anony: Int = 0,
        mention: String = "",
        vote: NewVoteParams? = null,
        attachments: String = "",
        attachmentsCheck: String = "",
    ): RequestSpec {
        val params =
            linkedMapOf(
                "fid" to fid,
                "subject" to subject,
                "content" to content,
                "action" to action,
                "anony" to anony.toString(),
                "mention" to mention,
                "live" to "0",
                "address" to "",
                "follow_push" to "",
                "attachments" to attachments,
                "attachments_check" to attachmentsCheck,
            )
        if (vote != null) {
            params["newvote"] = vote.options.joinToString("\t")
            params["newvote_type"] = vote.type
            params["newvote_max"] = vote.maxChoices.toString()
            params["newvote_end"] = vote.durationDays.toString()
        }
        return RequestSpec(
            endpoint = Endpoint.AppApi(lib = "post", act = "new"),
            params = params,
            signValues = listOf(fid, subject, content),
            needChecksum = true,
            method = HttpMethod.POST,
        )
    }

    /** 回复/引用/编辑（共用参数结构；CK） */
    fun replyOrQuoteOrModify(
        act: PostAct,
        tid: Long,
        pid: Long,
        fid: String,
        content: String,
        stid: String = "",
        action: String = "",
        topicVote: String = "",
        attachments: String = "",
        attachmentsCheck: String = "",
        anony: Boolean = false,
        mention: String = "false",
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "post", act = act.act),
            params =
                linkedMapOf(
                    "fid" to fid,
                    "content" to content,
                    "action" to action,
                    "pid" to pid.toString(),
                    "tid" to tid.toString(),
                    "stid" to stid,
                    "anony" to if (anony) "1" else "0",
                    "mention" to mention,
                    "topic_vote" to topicVote,
                    "attachments" to attachments,
                    "attachments_check" to attachmentsCheck,
                ),
            // 实测：签名值 = [tid, content]，
            // pid 是业务参数但不参与签名（旧文档 tid+pid+content 为误录，服务端会 code=5）
            signValues = listOf(tid.toString(), content),
            needChecksum = true,
            method = HttpMethod.POST,
        )

    /** 贴条（CK） */
    fun tieTiao(
        tid: Long,
        content: String,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "post", act = "tietiao"),
            params = linkedMapOf("tid" to tid.toString(), "content" to content),
            signValues = listOf(tid.toString(), content),
            needChecksum = true,
            method = HttpMethod.POST,
        )

    /** 风控预检 */
    fun postCheck(
        fid: String = "",
        pid: Long = 0,
        tid: Long = 0,
        stid: String = "",
        action: String = "",
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "post", act = "check"),
            params =
                linkedMapOf(
                    "fid" to fid,
                    "pid" to pid.toString(),
                    "tid" to tid.toString(),
                    "stid" to stid,
                    "action" to action,
                ),
            // 实测：签名值 = action（如 "reply"），非 tid+content
            signValues = listOf(action),
            method = HttpMethod.POST,
        )

    /** 附件上传（multipart POST；auth 字段 = __ngaClientChecksum，见 接口参考） */
    fun uploadAttachment(
        fid: String,
        fileName: String,
        isImage: Boolean = true,
        isGif: Boolean = false,
        dscp: String = "",
        watermark: String = "",
    ): RequestSpec {
        val params =
            linkedMapOf(
                "v2" to "1",
                "fid" to fid,
                "func" to "upload",
                "attachment_file1_url_utf8_name" to fileName,
                "attachment_file1_img" to if (isImage) "1" else "0",
                "lite" to "js",
                "attachment_file1_dscp" to dscp,
                "attachment_file1_watermark" to watermark,
            )
        if (isGif) params["mvimg"] = "1"
        return RequestSpec(
            endpoint = Endpoint.AppApi(lib = "post", act = "upload"),
            params = params,
            method = HttpMethod.POST,
        )
    }

    /** 举报 */
    fun report(
        pid: Long,
        tid: Long,
        content: String,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "post", act = "report"),
            params = linkedMapOf("pid" to pid.toString(), "tid" to tid.toString(), "content" to content),
            signValues = listOf(content),
            method = HttpMethod.POST,
        )

    /** 赞/踩（value 正负）：签名值 = [tid, pid, value]（旧文档缺 value 会 code=5） */
    fun recommend(
        tid: Long,
        pid: Long,
        value: Int,
        atPage: Int,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "post", act = "recommend"),
            params =
                linkedMapOf(
                    "tid" to tid.toString(),
                    "pid" to pid.toString(),
                    "value" to value.toString(),
                    "atpage" to atPage.toString(),
                ),
            signValues = listOf(tid.toString(), pid.toString(), value.toString()),
            method = HttpMethod.POST,
        )

    /** 投票（voteid=选项 id 逗号分隔） */
    fun vote(
        tid: Long,
        voteIds: List<Long>,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "subject", act = "vote"),
            params = linkedMapOf("tid" to tid.toString(), "voteid" to voteIds.joinToString(",")),
            signValues = listOf(tid.toString(), voteIds.joinToString(",")),
            method = HttpMethod.POST,
        )

    /** 订阅/退订主题（type 1/2） */
    fun subscription(
        ufid: String,
        fid: String,
        type: Int,
        subType: String,
        tid: Long,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "subject", act = "subscription"),
            params =
                linkedMapOf(
                    "ufid" to ufid,
                    "fid" to fid,
                    "type" to type.toString(),
                    "sub_type" to subType,
                    "tid" to tid.toString(),
                ),
            method = HttpMethod.POST,
        )

    /** 删除附件（nuke） */
    fun deleteAttachment(attachId: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "del_attach", act = "del_attach"),
            params = linkedMapOf("attid" to attachId),
            method = HttpMethod.POST,
        )

    /** 举报预定义原因 */
    fun reportPredef(): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "log_post", act = "get_report_predef"),
        )

    // ---------- 收藏（F） ----------

    /** F1 主题收藏列表 */
    fun favorTopics(
        folder: String = "",
        uid: String = "",
        page: Int = 1,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "favor", act = "all"),
            params = linkedMapOf("folder" to folder, "uid" to uid, "page" to page.toString()),
            signValues = listOf("", ""),
        )

    /** F2 加收藏 */
    fun favorAdd(tid: Long): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "favor", act = "add"),
            params = linkedMapOf("tid" to tid.toString()),
            method = HttpMethod.POST,
        )

    /** F3 删收藏 */
    fun favorDel(tid: Long): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "favor", act = "del"),
            params = linkedMapOf("tid" to tid.toString()),
            method = HttpMethod.POST,
        )

    /** F4 已收藏版块（__output=14） */
    fun favorBoards(): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "forum_favor2", act = "get"),
            output = OutputMode.JSON_14,
        )

    /** F5 收藏版块（收藏集用 "t"+fid） */
    fun favorBoardAdd(fid: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "forum_favor2", act = "add"),
            params = linkedMapOf("fid" to fid),
            signValues = listOf(fid),
            output = OutputMode.JSON_14,
            method = HttpMethod.POST,
        )

    /** F6 取消收藏版块 */
    fun favorBoardDel(fid: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "forum_favor2", act = "del"),
            params = linkedMapOf("fid" to fid),
            signValues = listOf(fid),
            output = OutputMode.JSON_14,
            method = HttpMethod.POST,
        )

    /** F7 收藏夹同步 */
    fun favorForumSync(): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "favorforum", act = "sync"),
        )

    /** F8 收藏夹列表 */
    fun favorFolders(
        uid: String,
        page: Int = 1,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "topic_favor_v2", act = "list_folder"),
            params = linkedMapOf("uid" to uid, "page" to page.toString()),
        )

    /** F9 新建收藏夹 */
    fun favorFolderNew(name: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "topic_favor_v2", act = "new_folder"),
            params = linkedMapOf("name" to name),
            method = HttpMethod.POST,
        )

    /** F10 改名收藏夹 */
    fun favorFolderModify(
        folder: String,
        name: String,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "topic_favor_v2", act = "modify_folder"),
            params = linkedMapOf("folder" to folder, "name" to name),
            method = HttpMethod.POST,
        )

    /** F11 删收藏夹 */
    fun favorFolderDel(folder: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "topic_favor_v2", act = "del_folder"),
            params = linkedMapOf("folder" to folder),
            method = HttpMethod.POST,
        )

    /** F12 主题加入收藏夹 */
    fun favorFolderAdd(
        tid: Long,
        folder: String,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "topic_favor_v2", act = "add"),
            params = linkedMapOf("tid" to tid.toString(), "folder" to folder),
            method = HttpMethod.POST,
        )

    /** F13 主题移出收藏夹 */
    fun favorFolderDel(tid: Long): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "topic_favor_v2", act = "del"),
            params = linkedMapOf("tid" to tid.toString()),
            method = HttpMethod.POST,
        )

    /** F14 收藏内搜索 */
    fun favorSearch(key: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "topic_favor_search", act = "search_favors"),
            params = linkedMapOf("key" to key),
        )

    // ---------- 私信与通知 ----------

    /** 私信会话列表 */
    fun messageList(page: Int = 1): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "message", act = "list"),
            params = linkedMapOf("page" to page.toString()),
            method = HttpMethod.POST, // app_api 系全 POST（实测 GET 被拒 code=4）
        )

    /** 会话详情 */
    fun messageDetail(
        did: Long,
        page: Int = 1,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "message", act = "detail"),
            params = linkedMapOf("did" to did.toString(), "page" to page.toString()),
            // 实测（curl 验证）：签名值仅 did，含 page 会 code=5 签名错误
            signValues = listOf(did.toString()),
            method = HttpMethod.POST,
        )

    /** 发私信；签名值顺序 = subject + content + to */
    fun messageSend(
        to: String,
        subject: String,
        content: String,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "message", act = "send"),
            params = linkedMapOf("to" to to, "subject" to subject, "content" to content, "__inchst" to ""),
            signValues = listOf(subject, content, to),
            method = HttpMethod.POST,
        )

    /** 回复私信；签名值顺序 = subject + content + did */
    fun messageReply(
        did: Long,
        subject: String,
        content: String,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "message", act = "reply"),
            params = linkedMapOf("did" to did.toString(), "subject" to subject, "content" to content, "__inchst" to ""),
            signValues = listOf(subject, content, did.toString()),
            method = HttpMethod.POST,
        )

    /** 标记已读 */
    fun messageLeave(
        did: Long,
        uid: String,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "message", act = "leave"),
            params = linkedMapOf("did" to did.toString(), "uid" to uid),
            signValues = listOf(did.toString(), uid),
            method = HttpMethod.POST,
        )

    /** 系统通知列表（增量；CK） */
    fun notificationList(
        get: String = "111",
        timeLimit: String = "",
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "notify", act = "list"),
            params = linkedMapOf("get" to get, "time_limit" to timeLimit),
            // 实测：签名值为空数组；get 参数恒为 111
            signValues = emptyList(),
            needChecksum = true,
            method = HttpMethod.POST,
        )

    // ---------- 用户（U） ----------

    /** U1 用户信息 */
    fun userDetail(uid: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "user", act = "detail"),
            params = linkedMapOf("uid" to uid),
            method = HttpMethod.POST, // app_api 系全 POST（实测 GET 被拒 code=4）
        )

    /** U2 按用户名查用户 */
    fun userByName(username: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "user", act = "detailname"),
            params = linkedMapOf("username" to username),
            signValues = listOf(username),
            method = HttpMethod.POST, // app_api 系全 POST（实测 GET 被拒 code=4）
        )

    /** U3 用户主题 */
    fun userSubjects(
        uid: String,
        page: Int = 1,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "user", act = "subjects"),
            params = linkedMapOf("uid" to uid, "page" to page.toString()),
            signValues = listOf(uid, page.toString()),
            method = HttpMethod.POST, // app_api 系全 POST（实测 GET 被拒 code=4）
        )

    /** U4 用户回复 */
    fun userReplys(
        uid: String,
        page: Int = 1,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "user", act = "replys"),
            params = linkedMapOf("uid" to uid, "page" to page.toString()),
        )

    /** U5 更新用户资料（分字段） */
    fun updateUserInfo(
        field: String,
        value: String,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "user", act = "update"),
            params = linkedMapOf(field to value),
            signValues = listOf(value),
            method = HttpMethod.POST,
        )

    /** U6 获取签名 */
    fun editSignature(uid: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "user", act = "editsignature"),
            signValues = listOf(uid),
        )

    // ---------- 黑名单与屏蔽词（BL） ----------

    /** BL1 拉黑 */
    fun blockAdd(uid: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "block", act = "add"),
            params = linkedMapOf("uid" to uid),
            method = HttpMethod.POST,
        )

    /** BL2 黑名单；签名值为空数组（curl 实证 ：带 page 会 code=5，旧文档误录） */
    fun blockList(page: Int = 1): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "block", act = "list"),
            params = linkedMapOf("page" to page.toString()),
            signValues = emptyList(),
        )

    /** BL3 取消拉黑 */
    fun blockDel(uid: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.AppApi(lib = "block", act = "del"),
            params = linkedMapOf("uid" to uid),
            method = HttpMethod.POST,
        )

    /** BL4 拉取屏蔽词（必须 POST + __output=14：curl 实证 GET 返回 code=1 请求错误、12 返回 result=null） */
    fun blockWords(): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "ucp", act = "get_block_word"),
            output = OutputMode.JSON_14,
            method = HttpMethod.POST,
        )

    /** BL5 保存屏蔽词（data=`1\n词\t词\t\n...`，第一行固定 "1"；__output=14 与 BL4 对齐） */
    fun blockWordsSave(data: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "ucp", act = "set_block_word"),
            params = linkedMapOf("data" to data),
            signValues = listOf(data),
            output = OutputMode.JSON_14,
            method = HttpMethod.POST,
        )

    // ---------- 关注（FW） ----------

    /** FW1 我的关注 */
    fun follows(page: Int = 1): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "follow_v2", act = "get_follow"),
            params = linkedMapOf("page" to page.toString()),
            signValues = listOf(page.toString()),
        )

    /** FW2 我的粉丝 */
    fun followers(page: Int = 1): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "follow_v2", act = "get_follow_by"),
            params = linkedMapOf("page" to page.toString()),
            signValues = listOf(page.toString()),
        )

    /** FW3 关注/取关 */
    fun follow(uid: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "follow_v2", act = "follow"),
            params = linkedMapOf("uid" to uid),
            signValues = listOf(uid),
            method = HttpMethod.POST,
        )

    /** FW4 关注动态 */
    fun followPush(
        fid: String,
        page: Int = 1,
    ): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "follow_v2", act = "get_push_list"),
            params = linkedMapOf("fid" to fid, "page" to page.toString()),
            signValues = listOf(fid, page.toString()),
        )

    /** FW5 版块推荐关注 */
    fun followRecommend(fid: String): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "follow_v2", act = "get_recommend_by_fid"),
            params = linkedMapOf("fid" to fid),
        )

    // ---------- 其他（O，V2 可选） ----------

    /** O8 版本检查 */
    fun versionCheck(): RequestSpec =
        RequestSpec(
            endpoint = Endpoint.Nuke(lib = "version_update", act = "get_version_info"),
            output = OutputMode.JSON_14,
        )

    // ---------- 常量 ----------

    const val APP_ID = "1010"

    /** trackid 固定占位符（架构说明：不采集设备指纹，保持格式兼容） */
    const val PLACEHOLDER_TRACKID = "imei\t\t\tsuuid\t\t"

    /** 发帖动作（回复 / 引用 / 编辑） */
    enum class PostAct(
        val act: String,
    ) {
        REPLY("reply"),
        QUOTE("quote"),
        MODIFY("modify"),
    }

    /** 随帖投票参数（newvote*；架构说明） */
    data class NewVoteParams(
        val options: List<String>,
        val type: String = "0",
        val maxChoices: Int = 1,
        val durationDays: Int = 7,
    )
}
