# 构建与发布

## 环境要求

| 组件 | 版本 | 说明 |
|---|---|---|
| JDK | 17 | AGP 8.7 / Kotlin 2.0 要求 |
| Android SDK | Platform 35 | `compileSdk = 35`，`minSdk = 26` |
| Gradle | 8.11.1 | 由 wrapper 自动下载 |
| Build Tools | 34 / 35 | AGP 自动选择 |

首次构建前，在仓库根创建 `local.properties`（不要提交）：

```properties
sdk.dir=/path/to/Android/sdk
```

## 常用命令

```bash
./gradlew assembleDebug           # 调试包
./gradlew assembleRelease         # 正式包（需签名配置）
./gradlew testDebugUnitTest       # Android 模块单测（Robolectric）
./gradlew :core:model:test :core:network:test   # 纯 JVM 协议层单测
./gradlew detekt ktlintCheck      # 代码质量门禁
./gradlew ktlintFormat            # 自动修复格式问题
```

产物位置：

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`

## 签名配置

仓库**不包含任何签名文件**。要出正式包，先生成自己的 keystore：

```bash
keytool -genkeypair -v \
  -keystore keystore/forumlite.jks \
  -alias forumlite \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass <你的密码> -keypass <你的密码>
```

然后把密码写进**不提交**的 `local.properties`（或使用同名 Gradle 属性 / 环境变量）：

```properties
FORUMLITE_STORE_PASSWORD=你的密码
FORUMLITE_KEY_PASSWORD=你的密码
FORUMLITE_KEY_ALIAS=forumlite
```

`app/build.gradle.kts` 按以下优先级读取：Gradle 属性 → 环境变量 → `local.properties`。
未找到 keystore 或密码时，`assembleRelease` 仍可执行，但产物为**未签名** APK；`assembleDebug` 会自动回退到本机默认 debug 签名。

> 不要把 `keystore/`、`local.properties` 提交到仓库（已在 `.gitignore` 中忽略）。

## 构建变体

- `debug`：开启网络请求/响应日志，便于排查接口问题
- `release`：R8 混淆 + 资源压缩，关闭协议日志

## 常见问题

**`SDK location not found`**：确认 `local.properties` 里的 `sdk.dir` 指向正确路径。

**`Unsupported class file major version`**：JDK 版本不对，切换 `JAVA_HOME` 到 JDK 17。

**`ktlintCheck` / `detekt` 报错**：先执行 `./gradlew ktlintFormat`；detekt 的规则配置在 `config/detekt/detekt.yml`。

**图片无法加载**：图片域由服务端下发，若被网络环境拦截或服务端调整了鉴权，可能出现空白；日志中搜索 `img` 相关请求。
