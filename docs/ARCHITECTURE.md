# NGA 论坛轻客户端 · 架构设计

> 基于当前源码，面向新贡献者；未实现项标注「后续可扩展」。

## 1. 定位与边界

只做阅读与讨论的 Android 客户端：无广告、无商城、无会员。数据来自 NGA 论坛服务端，Compose UI，单 Activity + 多模块。minSdk 26，compile/target 35，Kotlin 2.0.21，AGP 8.7.3，JDK 17。

范围内：登录与多账号、版块与主题、帖子楼层（分页/只看楼主/倒序）、发帖回复编辑贴条、收藏、搜索、用户主页、私信与通知（只读）、应用内提醒、设置。

范围外：系统推送、后台常驻、商城/直播/广告/统计 SDK、版务管理。私信发送规格保留但 UI 未开放，后续可扩展。

原则：协议与 UI 隔离；缓存只作离线兜底；不采集设备指纹，全部请求 HTTPS。

## 2. 模块与依赖

| 模块 | 职责 |
|---|---|
| `app` | Application、Hilt、导航、主题、图片加载、轮询宿主 |
| `core:model` | DTO 与 JSON（纯 JVM） |
| `core:network` | 签名、请求规格、OkHttp、拦截器、主机、错误（纯 JVM） |
| `core:session` | 会话状态机、账号、Keystore 令牌 |
| `core:database` | Room 12 表与 `CachePolicy` |
| `core:bbcode` | BBCode 解析、AST、渲染、表情 |
| `core:common` | `UiState`、三态、角标、横幅 |
| `feature:*` | auth/board/topic/post/message/user/search/settings 页面 |

```
app → feature:* → core:common/model/network/session/database/bbcode
core:session → core:database, network, model
core:bbcode  → core:model, common
core:network → core:model
```

`feature` 互不依赖，`core` 不依赖 `feature`；`model`、`network` 可脱离 Android 测试。

## 3. 分层与扩展

数据流为 `Screen → ViewModel(StateFlow<UiState>) → Repository → NgaApiClient / Room`。以主题列表为例：`TopicListScreen` 用 `hiltViewModel()` 订阅状态；ViewModel 调 `TopicRepository.topicList`；Repository 用 `SpecRegistry.topicList` 构造请求，成功写缓存，失败回退。写操作以发帖为例：`postCheck` → 附件上传 → 提交 → `PublishIntentStore` 通知帖子页刷新；写操作不缓存。轻量页可由 ViewModel 直连 API，复用后再抽 Repository。

新增接口：

1. 在 `SpecRegistry` 添加工厂函数：选 `Endpoint.AppApi/Nuke/Read`，`LinkedHashMap` 按序填参数，按协议顺序填 `signValues`，设置 `needChecksum/output/method`。
2. 在 `SpecRegistryTest` 断言参数与签名值顺序。
3. 调用 `executeJson`、`executePaged` 或 `executeFullJson`；DTO 放 `core:model`，类型不稳时用 `LenientString`。
4. 捕获 `NgaApiException`；`code=12` 交会话层，其他展示 `msg`。

新增页面：

1. feature 内建 Screen + `@HiltViewModel`（`SavedStateHandle` 取参，暴露 `StateFlow`）。
2. 需要数据时在模块 Hilt `@Module` 里 `@Binds` Repository。
3. `RootNavHost` 加 `AppRoute` 与 `composable`；Tab 页改 `MainTabHost`。
4. `build.gradle.kts` 按需加 `project(":core:...")`，不依赖其他 feature。

## 4. 网络层

### 4.1 请求规格

入口：`app_api.php`（JSON 主网关）、`nuke.php`（账号/收藏等）、`read.php`（文章 HTML）。端点基本为表单 POST，响应为 `{code,msg,result}`，`__output=12|14`。

`RequestSpec` 字段：`endpoint`（网关与 `__lib/__act`）、`params`（有序）、`signValues`（顺序敏感）、`needChecksum`、`output`、`method`。`SpecRegistry` 按域组织：L 登录、B 版块、P 帖子、F 收藏、M 消息、U 用户、BL 屏蔽、FW 关注。参数只在注册表构造。

### 4.2 签名与公共参数

```
sign = MD5(app_id + accountId + accessToken + concat(signValues) + t + SALT)
checksum = MD5(accountId + MD5(MD5(S1 + t) + S2) + t) + t
```

公共参数 `app_id/t/账号/令牌/sign` 由 `CommonParamInterceptor` 注入：GET 进 query，POST 进 form；未登录时账号与令牌为空串。协议常量集中在 `core:network/crypto`，文档不重复。切号时目标凭据作为业务参数，拦截器检测后不重复注入当前凭据，签名改用目标凭据。原生登录密码按协议加密，明文只在内存。

### 4.3 拦截器链

| 序 | 拦截器 | 作用 |
|---|---|---|
| 1 | `Retry` | IO 失败重试 2 次（500/1000ms），每次取当前主机重建 URL，下游重算 Referer 与签名 |
| 2 | `HostHeader` | 写 Referer、UA、渠道与版本头，取值在 `NgaHeadersConfig` |
| 3 | `CommonParam` | 注入公共参数、签名、校验和、`__output` |
| 4 | `CookieSync` | 对论坛域补会话 Cookie，供 WebView 复用 |
| 5 | `ErrorMapping` | HTTP/业务错误转异常；非 JSON 原样放行 |

### 4.4 主机与错误

`HostManager` 默认 `ngabbs.com`，备选 `nga.cn`、`ngacn.cc`、`nga.178.com`、`bigccq.cn`。失败主机降级 5 分钟（仅内存），成功即恢复；`activeHost()` 取首个未降级主机。

错误映射：`code=12` → `SessionExpired`（清激活态、跳登录并保留回跳）；`code=521` → `RiskControl`（引导浏览器/WebView）；其他 code → `ApiError`（展示 `msg`）；IO → `Network`（重试）；HTTP 4xx/5xx → `HttpStatusException`；非 JSON 原样返回。

## 5. 会话与安全

状态机：`LoggedOut → LoggingIn → LoggedIn → Expired → LoggedOut`。`SessionManager` 实现 `SessionProvider`，是网络凭据唯一来源。

- 启动：读激活账号 → 查 `accounts` → 解密令牌；有效性由 `code=12` 兜底。
- 存储：令牌用 Keystore AES-256/GCM 加密，落库 `Base64(IV+密文)`；激活账号标识存 DataStore。
- 网页登录：登录页注入最小 JS 桥（样式、应用标识、设备占位符、校验和、登录回传）；凭据回传后落地，Cookie 提取兜底；不读密码。
- 邮箱密码登录为备链路。
- 切号：解密目标令牌 → `iflogin` → 更新激活账号并广播；账号变化时清空消息镜像。
- 登出：尽力调用服务端登出并本地清理，默认保留账号。
- 失效：`code=12` 只清激活态，账号保留。

安全：全 HTTPS；不采集设备指纹，设备标识用固定占位符；无广告/统计 SDK；release 关闭协议日志；WebView 仅白名单方法；`keystore/*.jks` 不入库。

## 6. 缓存与离线

Room 12 表：`accounts`（账号与加密令牌）、`forum_cache`（版块树）、`subject_cache`（列表首页）、`topic_cache`（帖子首页）、`notification_cache`（通知镜像）、`dialogue_cache`（会话镜像）、`history`、`draft`、`search_history`、`block_words`、`read_positions`、`favorites_cache`。

- 列表/帖子进入直连服务端，成功写缓存；只有未过滤首页进 Room，过滤请求与后续页仅内存。
- 仅网络失败回退缓存，`fromCache` 标记离线；写操作严格在线。
- `CachePolicy` TTL 30 分钟；启动清空缓存表避免 DTO 演进导致反序列化失败，后续可加版本号。
- 通知/会话镜像增量 upsert，已读态本地维护。

## 7. BBCode 流水线

```
正文 → 预处理（HTML→BBCode、实体解码）→ 递归解析 AST → AnnotatedString + InlineTextContent
```

AST：文本、表情、图片、主题/楼层链接、刮刮卡、代码块、引用、回复头、样式、URL、列表、未知原文。首行“回复某人”为独立标题节点。

- 样式用 `SpanStyle/ParagraphStyle`，链接用 `LinkAnnotation.Clickable`，点击回调交 UI。
- 图片/表情用 `appendInlineContent` 写占位符与 ID，渲染结果返回 `ImageSpec/EmojiPlaceholder`，UI 用 Coil 组装；未注册表情回退原文。
- 表情六组（`ac/a2/ng/pst/dt/pg`）随包内置，按目录映射，不依赖远端图床。
- 刮刮卡默认遮挡，引用降透明度，代码等宽；通知等轻量场景用文本占位。
- `BbParseCache` 以 LruCache（512）按原文缓存 AST。

## 8. 轮询与角标

`NotificationPoller` 由 `PollerHost` 挂在 `MainActivity` 的 `onStart/onStop`：前台启动、后台停止，不用前台服务、WorkManager 或系统推送。

每轮并发拉会话与通知（按最大时间戳增量）→ diff → upsert → 发事件。

- 默认 60 秒，可调 30–300 秒；连续失败 3 次翻倍，上限 10 分钟；成功或网络恢复重置。
- 支持仅 Wi-Fi、夜间免打扰（22:00–8:00）；未登录跳过。
- 角标取 `notification_cache` 未读数（StateFlow），封顶 `99+`，会话未读联动。
- 新内容弹横幅，5 秒消失，点击跳消息 Tab/会话；已在消息页则刷新。
- 去重：会话按 `did`，通知按 `type:aboutId:time`。

## 9. 主题与深色模式

主题：`NgaTheme` 基于 Material 3 提供明/暗配色，`SettingsDataStore` 持久化三态（跟随系统/浅色/深色）；字体 5 档（0.85–1.3）；边到边显示，背景取主题色；BBCode 颜色由主题派生；文章 WebView 注入日/夜样式；图片用 Coil 3 + 独立 OkHttp，补 `Referer`，缓存 100MB。图片策略已持久化但未生效，后续可扩展。

## 10. 构建、变体与签名

工程为 `app` + 14 个库模块；仅 `debug/release`；release 开 R8 与资源压缩，debug 复用签名便于覆盖安装；签名密码读 `gradle.properties` 的 `FORUMLITE_STORE_PASSWORD`、`FORUMLITE_KEY_PASSWORD`，未配置回退开发口令，发布必须显式配置；`keystore/*.jks` 已忽略。CI 跑 JVM/Android 单测、detekt、ktlint、`assembleDebug`。

## 11. 取舍与方向

- 只在前台轮询：无推送、无常驻，后台期间不更新。
- 私信只读：列表/详情/已读可用，发送规格保留未开放。
- 启动清空缓存保证 DTO 升级安全，但牺牲跨版本离线；后续加缓存版本号。
- 主机降级只在内存，重启重新探测。
- 部分 ViewModel 直连网络，未引入 UseCase；分页手写，未用 Paging 3。
- 证书固定、图片策略联动、关注等已注册端点未接 UI，属后续可扩展。
