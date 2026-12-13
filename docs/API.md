# NGA 论坛接口参考（nga-forum-lite）

第三方实现参考，只描述 HTTP 契约。「未验证」= 尚未在发布版确认；「按当前实现」= 本客户端约定。

## 1. 通用约定

```
nuke.php      传统网关：登录/账号、收藏版块、屏蔽词、关注、权限
app_api.php   JSON 网关：主题/楼层/私信/写操作
read.php      正文：read.php?tid=<tid> 返回 HTML
```

- 主域 `https://ngabbs.com/`（无 bbs 前缀）；备选按序 `nga.cn` → `ngabbs.com` → `ngacn.cc` → `nga.178.com` → `bigccq.cn`；附件域由服务端下发。换主机须重建 `Referer` 与签名。
- app_api 系**一律 POST**（form-urlencoded），GET 返回 `code=4`；nuke 带 `__lib` 时用 `__act`（如 `__lib=login&__act=iflogin`），仅 `_act` 的表单端点不带 `__lib`。
- 请求头：`Referer: https://<host>`（无尾斜杠，图片域鉴权依赖）、`Content-Type: application/x-www-form-urlencoded;charset=UTF-8`、`User-Agent: <WebView UA> + " Nga_Official/<version>"`，另有 `X-USER-AGENT`、`X-NGA-CHANNEL`、`X-NGA-VERSION-*`。
- 响应 `{"code":0,"msg":"","result":{}}`，`result` 可对象/数组/null；app_api 为 UTF-8，nuke 部分端点为 gzip + GBK。分页键：`__T__ROWS`/`__ROWS`（总数）、`__T__ROWS_PAGE`（本页数）、`__T__PAGES`、`__PAGE`；无总页数时以「本页非空」判断下一页。

## 2. 公共参数与签名

公共参数（GET 进 query、POST 进表单）：`app_id=1010`、`t`（epoch 秒）、`access_uid`、`access_token`（未登录为空串，**仍携带**）、`sign`、`__output`（`12` 标准 JSON / `14` JSON v2，缺省 12）、`__ngaClientChecksum`（写操作与敏感接口必带）。`__output` 改变结构：`iflogin` 在 14 下 `result` 为数组、12 下为对象；版块收藏、屏蔽词只接受 14。

```
sign = MD5( app_id + access_uid + access_token + signValues顺序拼接 + t + SALT )
SALT = 392e916a6d1d8b7523e2701470000c30bc2165a1
```

`signValues` 顺序错误即 `code=5`；无业务值时传空数组；未登录时 uid/token 段为空串但仍参与拼接；空位传空串占位。

**校验和**（仅标 CK 的端点）：

```
md5₁ = MD5("161c8c015f912abf4434c3263279c296" + t)
md5₂ = MD5(md5₁ + "12d6af9da0f1fe4e3c87f76ce0aec149")
checksum = MD5(uid + md5₂ + t) + t
```

`uid` 为当前登录 uid，未登录按空串计算（未验证）。

**登录密码加密**：`password_enc = Base64(AES-128/ECB/PKCS5Padding(明文, key = SALT.substring(24)))`，key = `70000c30bc2165a1`；`_act=login`/`_act=register` 的 `password` 与签名值均用该密文。

## 3. 登录与会话（均 POST）

| 端点 | 参数 | 签名值 |
|---|---|---|
| `nuke.php?_act=login` | email、password(加密) | email, password_enc |
| `nuke.php?__lib=login&__act=iflogin` | access_uid、access_token、trackid、device=`android;<设备标识>` | — |
| `nuke.php?__lib=login&__act=logout` | 可选 logout_current_only=1 | — |
| `nuke.php?_act=register` | nickname、email、password(加密) | email, nickname, password_enc |
| `app_api.php?__lib=user&__act=thirdpartylogin` / `thirdpartyregister` | 第三方 accessToken 等 | — |

手机绑定与密码维护另有 `_act=bindphone`/`updphone`/`changepwd`/`resetpwd*`/`findpwd`（POST，`phone`/`vcode`/新密码）。

切号：`access_uid`/`access_token` 只能注入**一组**，重复键会被服务端取后值而返回 `SESSION TIMEOUT`；签名按目标凭据计算。

登录响应（`result[0]`）：`uid`、`token`、`email`、`username`、`avatar`、`regdate`、`memberid`、`login_type`、`ip_location`。

**WebView 登录**（Cookie 即会话）：

```
登录            https://<host>/nuke/account.html?login
第三方授权       ?oauthlogin (+&oauthOpt=1)    绑定/解绑 ?oauthAdd | ?oauthRemove
SSO 授权        ?oauthauth (+auth_params)     注册/改密/重置 ?register | ?changepass | ?resetpass
```

成功后 Cookie 写入 `access_uid`/`access_token`；按当前实现仅对 NGA 域后缀注入 Cookie。

## 4. 版块

```
POST app_api.php?__lib=home&__act=category   参数：_v=2
```

结构：`result[]`（分类 `id`、`_id`、`name`、`groups[]`）→ `groups[]`（`id`、`name`、`info`、`forums[]`）→ `forums[]`（`fid`、`name`、`nameS`/`nameshort`、`info`、`bit`、`stid`、`subscribe`）；顶层另有 `forum_recommend`（推荐分类）与 `forum_icon_pre`（图标前缀）。`fid` 可能为整数或字符串（如 `-7`、`"-7955747"`），统一按字符串处理。

子版面条目：`id`(即 fid)、`name`、数字键 `"0"`/`"1"`（冗余形态）、`info`、`sub_type`、`tid`；取值 `id ?: "0"`、`name ?: "1"`。

## 5. 主题列表

| 端点 | 参数 | 签名值 |
|---|---|---|
| `app_api.php?__lib=subject&__act=list` | fid、stid、page、recommend、order_by | fid |
| `__lib=subject&__act=topped` | topped=fid、page | fid |
| `__lib=subject&__act=hot` | fid、days、page | fid |
| `__lib=post&__act=titletype` | fid | — |
| `nuke.php?__lib=load_topic&__act=load_recommend_by_fid` | fids | — |

`page` 从 1 起；`fid=356` 按 `323` 请求（按当前实现）；`recommend` 仅非 0 时携带（恒发 0 会 `code=4`）；`order_by` 取 `lastpostdesc`/`postdatedesc`；`topped` 传 `1` 会 `code=2048`。

主题行字段（`result.data[]`）：`tid`、`subject`、`author`/`author_info`、`replies`、`lastpost`(epoch 秒)/`lastposter`、`postdate`、`type`（1024 锁定、8192 含附件、32768 合集）、`vote_good`/`vote_bad`、`fid`/`forumname`、`isBold`、`titlefont_api`(`{color,bold,…}`)；响应另含 `header`、`subForum[]`、`attachPrefix`。

## 6. 帖子与楼层

```
POST app_api.php?__lib=post&__act=list
参数：tid、page、pid、opt、uid      签名值：[tid, "", giftId, authorUid, authorName]
```

- `pid` 定位楼层，是业务参数但**不参与签名**；第二槽固定空串，仅礼物场景填 giftId/authorUid/authorName。
- `opt` 为动作字符串（非数字位掩码）：`""`、`author_only`（只看楼主）、`author_anonymous_only`、`post_only`、`grade_post_only`（评分）、`replys`、`do_only`、`reply_chain`；通知定位 `64`（`type=notification`）。按当前实现，只看楼主传 `author_only` + `uid`，签名槽位保持空（填 uid 会 `code=5`），过滤后总页数为 1。
- 分页元数据在**响应顶层**：`totalPage`、`currentPage`、`perPage`、`vrows`；另有 `tsubject`、`tauthorid`、`tauthor`（只看楼主取 `tauthorid`）。

楼层字段：`pid`/`tid`/`fid`、`content`(BBCode 原文)、`author`(用户对象，见 §11)、`lou`、`subject`、`postdate`(`yyyy-MM-dd HH:mm`)/`postdatetimestamp`、`type`、`vote_good`/`vote_bad`、`attches`(别名 `attachs`；URL 串或对象数组，取 `attachurl`/`url`/`img`)、`comments`/`replys`、`alterinfo`、`isTieTiao`、`remark`(未验证)。

## 7. 写操作

### 7.1 风控预检（提交前必做）

```
POST app_api.php?__lib=post&__act=check   参数：fid、pid、tid、stid、action   签名值：[action]
```

响应 `ActionCheck`：`attach_url`（上传地址，服务端下发）、`auth`（上传凭证）、`content`（非空时按「实体解码 + `<br/>`→换行」拼接到正文前）、`if_moderator`（**整数 0/1**，按布尔解析会失败）、`force_titletype`、`cost_info`、`attachArray`/`attachCheckArray`。`code=44` = 主题被锁定。

### 7.2 提交（均带 CK）

| 端点 | 参数 | 签名值 |
|---|---|---|
| `__lib=post&__act=new` | fid、subject、content、action、anony、mention、live=0、address、follow_push、attachments、attachments_check、newvote* | fid, subject, content |
| `__lib=post&__act=reply` | fid、tid、pid、stid、content、action、anony、mention、topic_vote、attachments、attachments_check | tid, content |
| `__lib=post&__act=quote` | 同 reply（content 含引用块） | tid, content |
| `__lib=post&__act=modify` | 同 reply | tid, content |
| `__lib=post&__act=tietiao` | tid、content | tid, content |

- 回复/引用/编辑/贴条签名**只含 tid 与 content**（`pid` 是业务参数，带上会 `code=5`）；`content` 提交 BBCode 原文（表情如 `[s:ac:晕]` 原样），`anony` 恒传 `"0"`/`"1"`，`mention` 恒传 `"true"`/`"false"`。
- 投票：发主题用 `newvote`（选项拼接）、`newvote_type="0"`、`newvote_max`、`newvote_end`（天数）；回复带已有投票用 `topic_vote=<voteId>~<optionId>`。

### 7.3 附件上传

向 7.1 的 `attach_url` 发 **multipart POST，裸发**（无公共参数与签名，凭证为 `auth`）。表单：`v2=1`、`fid`、`func=upload`、`attachment_file1_url_utf8_name`、`attachment_file1_img=1/0`、`attachment_file1_dscp`、`attachment_file1_watermark`、`lite=js`、`auth=<预检 auth>`、GIF 时 `mvimg=1`；文件 part 名 `attachment_file1`。响应为混合文本（`attachments:'…'`、`attachments_check:'…'`、`url:'…'`），解析后随发帖提交。对 app_api 调上传报 `code=2`；按当前实现另有经 `__lib=post&__act=upload` 携带公共参数的备用路径（未验证）。

### 7.4 其他写操作

- 赞/踩：`__lib=post&__act=recommend`(tid、pid、value、atpage；签名 tid, pid, value)。
- 投票：`__lib=subject&__act=vote`(tid、voteid，选项 id 逗号分隔；签名 tid, voteid)。
- 举报：`__lib=post&__act=report`(pid、tid、content；签名 content)。
- 订阅/退订：`__lib=subject&__act=subscription`(ufid、fid、type=1/2)；删除附件：`__lib=del_attach&__act=del_attach`(attid)；举报原因：`__lib=log_post&__act=get_report_predef`(GET)。

`value` 正负表赞/踩并**参与签名**（缺失会 `code=5`）；`atpage` 仅定位来源页。

## 8. 收藏、黑名单、屏蔽词、搜索

**收藏**

- 主题收藏：`__lib=favor&__act=all`(folder、uid、page；签名两位，按当前实现传空串，正确取值未验证)、`add`/`del`(tid)。
- 版块收藏：`nuke.php?__lib=forum_favor2&__act=get`（必须 `__output=14`，否则返回 HTML）、`add`/`del`(fid，收藏集用 `"t"+fid`，签名值 fid)。

收藏版块 `result` 为嵌套数组 `[[{id,fid,name,info},…],…]`；**子版面条目键为 `stid` 且无 `fid`**，须 `fid ?: stid ?: id` 解析，否则收藏丢失；重复 `add` 返回 `code=1`「已收藏」，按成功处理。

**黑名单与屏蔽词**

- 黑名单：`__lib=block&__act=add`(uid)、`list`(page，**签名空数组**，带 page 会 `code=5`)、`del`(uid)。
- 屏蔽词：`nuke.php?__lib=ucp&__act=get_block_word`（POST + `__output=14`）、`set_block_word`(data，签名 data)；读取时 GET 返回 `code=1`、12 返回 `result=null`。`data` 首行固定 `"1"`，其后每行一项、制表符分隔。
- 私信全屏蔽：`nuke.php?__lib=user_block&__act=set_block_all`（POST）。

**搜索**

- 主题搜索：`app_api.php?__lib=subject&__act=search`(key、page、fid、table=7、recommend；签名 key)。
- 版块搜索：`__lib=forum&__act=search`(key、page；签名 key)。
- 联想：`nuke.php?__lib=search&__act=instant_search`(word；签名 word)；响应 `recom_list[]`，元素可能为字符串或对象（取 `word`/`name`/`subject`），主题搜索结果同 §5 结构。

## 9. 私信与通知

| 端点 | 参数 | 签名值 |
|---|---|---|
| `__lib=message&__act=list` | page | — |
| `__lib=message&__act=detail` | did、page | **仅 did** |
| `__lib=message&__act=send` | to、subject、content、`__inchst=""` | subject, content, to |
| `__lib=message&__act=reply` | did、subject、content、`__inchst=""` | subject, content, did |
| `__lib=message&__act=leave` | did、uid | did, uid |
| `__lib=notify&__act=list`（带 CK） | get=`"111"`、time_limit | 空数组 |

会话详情签名只含 `did`（含 page 会 `code=5`）；标记已读的 `uid` 是**当前登录用户自己的 uid**。

- 会话：`did`、`from_uid`、`from_username`、`subject`、`addTime`、`posts_num`、`last_modify`、`users[]`；消息：`id`、`did`、`user{}`、`subject`、`content`、`addTime`，`user.uid==0` 为系统消息。
- 通知 `result` 为 `{reply:[], msg:[], sys:[]}`，另有 `unread`（**字符串**，如 `"256"`）、`unread_cnt`（分桶计数）、`lasttime`（服务器时间，不宜作游标）；通知项含 `type`、`time`、`from_uid`、`from_uname`、`about_id`、`text`、`text2`、`hasRead`。
- `type`：1/2 主题回复、3/4 主题与回复点评、7/8 主题与回复 @（均有 text/text2/hasRead）；10/11 新私信与私信回复（**无 text/text2/hasRead**，`about_id` 即 `did`，需客户端套模板）；其余未验证。
- 通知项**可能无 `id`**：按服务器 id 去重会塌缩为 0，应以 `type+about_id+time` 合成键；增量用 `time_limit` 传已镜像条目的最大 `time`；服务端删会话后通知不清理。

## 10. 错误码

`0` 成功；`1` 通用/参数错误（部分接口表示「已收藏」等幂等结果）；`2` 未定义服务（网关/端点错配）；`4` 请求方式或参数错误（如 app_api 用 GET）；`5` 签名错误（核对签名值顺序与空位）；`12` 登录态失效，应登出并跳登录；`23` 目标不存在；`44` 主题被锁定；`521` 风险拦截，展示服务端风险页；`2048` 未指定版面（检查 topped/fid）。非标准 JSON 响应（如 HTML 风险页）不应报解析失败，宜原样交 UI 展示。

## 11. 附录

**用户对象**：`uid`、`username`(别名 `nickname`)、`avatar`、`bit`、`group`/`groupid`、`honor`（「空格+epoch 秒+空格+称号」，亦有纯称号）、`signature`(别名 `mSign`)、`regdate`、`ipLoc`。

**实现注意**：签名值顺序是唯一不可猜的约束，须逐字对齐、空位传空串；`fid`/`uid`/`unread`/`type` 可能为字符串或数字、`content` 在特殊帖型下为对象，宜宽松反序列化；`__output` 改变结构，需覆盖 12 与 14；上传地址非常量，须先预检取 `attach_url` 与 `auth`。