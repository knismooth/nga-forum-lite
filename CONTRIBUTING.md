# 参与贡献

感谢你愿意改进这个项目！请先阅读以下约定。

## 提交 Issue

- 请说明：设备与系统版本、应用版本、复现步骤、期望结果、实际结果；涉及接口问题时附上相关日志（请先脱敏：**不要提交 access_token、cookie、uid、手机号等凭据**）。
- 同一个问题请先搜索已有 Issue。

## 提交 Pull Request

1. Fork 本仓库并从 `main` 切出分支：`feat/xxx`、`fix/xxx`、`docs/xxx`。
2. 保持改动聚焦：一个 PR 只做一件事，避免夹带格式化或无关重构。
3. 通过质量门禁：

   ```bash
   ./gradlew testDebugUnitTest detekt ktlintCheck
   ```

4. 新增/修改接口相关的请求规格时，请同步更新 `docs/API.md` 中对应条目，并补充或调整 `core/network` 下的单元测试。
5. 新增页面/交互时，请同步更新 `docs/UI_GUIDE.md`。
6. 提交信息使用 Conventional Commits 风格，例如：

   ```
   feat(post): 楼层正文内的链接支持点击打开浏览器
   fix(bbcode): 引用块标题与内容之间多出空行
   ```

## 代码约定

- Kotlin 官方代码风格（`kotlin.code.style=official`），缩进 4 空格，行宽 ≤140。
- 模块依赖方向固定为 `feature → core`；不要把 UI 依赖引入 `core/model`、`core/network`。
- `core/bbcode` 保持纯本地解析，不引入网络请求。
- 新增用户可见文案请使用中文，并与现有文案风格保持一致。
- 涉及协议签名的改动必须同步更新测试与文档——签名值顺序错误会导致请求全部返回 `code=5`。

## 不可以提交的内容

- 任何签名文件（keystore）、`local.properties`、真实账号凭据、抓包数据或未被授权的第三方版权素材。
- 针对任何客户端软件的反编译产物或绕过授权的代码/教程。
- 违反论坛用户协议或当地法律法规的功能。

## 行为准则

请保持友善与尊重：讨论技术问题，不攻击个人；不发布广告、政治敏感或违法内容。维护者有权关闭不符合上述约定的 Issue / PR。
