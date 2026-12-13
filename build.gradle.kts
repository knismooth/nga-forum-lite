// 根工程：插件版本声明 + 全模块质量基线（detekt/ktlint）
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.ktlint) apply false
}

subprojects {
    apply(plugin = "io.gitlab.arturbosch.detekt")
    apply(plugin = "org.jlleitschuh.gradle.ktlint")

 // 单元测试仅跑 debug 变体（ui-test-manifest 为 debugImplementation，release 单测无宿主 Activity）
    tasks.matching { it.name == "testReleaseUnitTest" }.configureEach { enabled = false }

    configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        buildUponDefaultConfig = true
        parallel = true
        // 只分析源码目录（文档、构建脚本不进质量门禁）
        source.setFrom("src/main/kotlin", "src/main/java", "src/test/kotlin", "src/test/java")
    }

    configure<org.jlleitschuh.gradle.ktlint.KtlintExtension> {
        version.set("1.3.1")
        android.set(true)
        ignoreFailures.set(false)
        filter {
            exclude("**/build/**")
        }
    }
}
