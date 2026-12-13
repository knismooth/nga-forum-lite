# 第三方资源与商标声明

本仓库的 **源代码** 以 [MIT License](LICENSE) 发布。以下内容不属于本项目版权，MIT 许可不适用于它们。

## 1. 表情图片（core/bbcode/src/main/assets/emotions/）

`assets/emotions/` 下的表情图片（AC娘、AC娘2、NG娘、潘斯特、三人组、恩基鹅等）版权归 **NGA（艾泽拉斯国家地理）及其原作者** 所有。它们仅作为论坛内容显示兼容性所需，随本项目一同分发。

- 若你是权利人并希望移除，请提交 Issue，我们会尽快删除并改为可选资源包。
- 二次分发或以本项目为基础再发布时，请自行评估该目录的授权风险；推荐做法是从你的分发包中移除该目录（缺失时表情会降级为 `[组名:表情名]` 文本占位，不影响其他功能）。

## 2. 名称与商标

- **NGA**、**艾泽拉斯国家地理**、**ngabbs.com** 等名称、标识与域名归其权利人所有。
- 本项目为**非官方**社区项目，与 NGA / 178 官方无任何关联、未获其背书。项目名称中对 "NGA" 的引用仅用于说明兼容目标。

## 3. 接口文档

`docs/API.md` 描述的是公开 HTTP 接口的调用约定，用于互操作与学习参考。接口、参数与签名规则可能随时变更，本项目不对其准确性或可用性作任何保证。

## 4. 第三方开源依赖

本项目依赖以下开源库（均为 Apache-2.0 / MIT 等宽松许可，具体以各项目许可证为准）：

| 依赖 | 许可证 |
|---|---|
| AndroidX / Jetpack Compose / Material 3 | Apache-2.0 |
| Kotlin / kotlinx.coroutines / kotlinx.serialization | Apache-2.0 |
| Hilt (Dagger) | Apache-2.0 |
| Room | Apache-2.0 |
| OkHttp | Apache-2.0 |
| Coil | Apache-2.0 |
| JUnit / Robolectric / MockWebServer（测试） | EPL-1.0 / MIT / Apache-2.0 |

各依赖的版权声明见其官方仓库。构建产物中包含的许可证文本由 Android 打包工具自动合并。
