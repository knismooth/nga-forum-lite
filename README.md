# NGA 论坛轻客户端（nga-forum-lite）

[![CI](https://github.com/knismooth/nga-forum-lite/actions/workflows/ci.yml/badge.svg)](https://github.com/knismooth/nga-forum-lite/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/knismooth/nga-forum-lite)](https://github.com/knismooth/nga-forum-lite/releases)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

一个干净、轻量的 NGA 论坛第三方 Android 客户端：**无广告、无商城、无游戏、无 VIP**，只保留浏览与发帖所需的功能。

> **非官方项目**：本项目由社区开发者独立开发，与 NGA（艾泽拉斯国家地理）/ 178 官方无任何关联，不代表官方立场。
> 使用本客户端访问论坛时，你仍受论坛用户协议与各版块版规约束；请勿用于任何违反法律法规或论坛规则的用途。

## 功能

- **浏览**：版块树 / 子版面、推荐与收藏版面、主题列表（置顶 / 热帖 / 最新回复 / 发帖时间）、下拉刷新与滑到底自动加载、只看楼主、倒序浏览、阅读进度记忆
- **帖子**：楼层卡片、BBCode 完整渲染（加粗 / 颜色 / 字号 / 列表 / 代码 / 折叠 / 引用 / 表情）、图片按比例自适应与全屏缩放查看、签名档、五色昵称与称号、赞 / 踩
- **互动**：发主题、回复、引用、编辑、图片上传（选图即传并插入正文）、表情面板（六套）、举报入口
- **消息**：私信会话（只读展示）、系统通知中心、未读角标与增量轮询
- **其他**：搜索、历史、收藏、黑名单、屏蔽词、深色模式、正文字号缩放、离线缓存、仅 Wi-Fi 轮询

## 技术栈

Kotlin · Jetpack Compose（Material 3）· Hilt · Room · OkHttp · kotlinx.serialization · Coil

## 工程结构

```
app/                 应用壳：Application、DI、导航、主题
core/model/          API DTO（kotlinx.serialization）
core/network/        网络内核：请求规格表、签名、拦截器链、主机轮换
core/bbcode/         BBCode 解析与 Compose 渲染（纯本地，不依赖网络）
core/session/        会话状态机（DataStore + Keystore）
core/database/       Room 缓存与本地镜像
core/common/         通用 UI 组件
feature/*            按页面拆分的功能模块（auth/board/topic/post/message/user/search/settings）
```

依赖方向 `feature → core`，详见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

## 构建

环境：**JDK 17** + **Android SDK 35**（minSdk 26）。

```bash
./gradlew assembleDebug      # 调试包：app/build/outputs/apk/debug/
./gradlew testDebugUnitTest  # 单元测试
./gradlew assembleRelease    # 正式包（需自备签名，见 docs/BUILDING.md）
```

签名、自定义 host、常见问题见 [docs/BUILDING.md](docs/BUILDING.md)。

## 文档

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)：模块划分、数据流、网络层、缓存、渲染流水线
- [docs/API.md](docs/API.md)：**非官方**接口参考（端点 / 公共参数 / 签名 / 响应字段 / 错误码），供第三方实现参考
- [docs/UI_GUIDE.md](docs/UI_GUIDE.md)：设计体系、组件规范、屏幕与交互
- [docs/BUILDING.md](docs/BUILDING.md)：构建、签名、发布
- [CHANGELOG.md](CHANGELOG.md)：版本记录

## 协议说明

客户端请求需要一组公共参数与服务端签名（详见 `docs/API.md`）。这些约定来自对公开接口的黑盒观察与社区经验，**可能与服务端现状不一致**；服务端也可能随时调整参数、风控或接口形态。如果接口变更导致功能异常，欢迎提交 Issue / PR。

本项目不包含、不收集任何账号凭据；登录态仅保存在本机（加密存储），也可随时退出登录清除。

## 参与贡献

欢迎 Issue 与 PR，请先阅读 [CONTRIBUTING.md](CONTRIBUTING.md)。提交前请确保 `./gradlew testDebugUnitTest ktlintCheck detekt` 通过。

## 许可

代码以 [MIT License](LICENSE) 发布，可自由使用、修改、分发，包括商业用途（请保留版权声明）。

第三方资源（表情图片、名称与商标等）不属于本项目版权，详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。**NGA**、**艾泽拉斯国家地理** 等名称与标识归其权利人所有。
