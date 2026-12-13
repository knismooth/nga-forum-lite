// app：壳工程——Application、DI 装配、导航、主题
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// 签名口令读取顺序：Gradle 属性 → 环境变量 → local.properties（均不提交）
val localProperties =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) file.inputStream().use { load(it) }
    }

fun signingSecret(key: String): String? =
    providers.gradleProperty(key).orNull
        ?: providers.environmentVariable(key).orNull
        ?: localProperties.getProperty(key)

android {
    namespace = "com.nga.forumlite"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nga.forumlite"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.0.0"
    }

    // 发布签名：需自备 keystore（见 docs/BUILDING.md）。文件或口令缺失时不配置签名，产物为未签名包。
    signingConfigs {
        create("release") {
            val storeFileCandidate = rootProject.file("keystore/forumlite.jks")
            val storePassword = signingSecret("FORUMLITE_STORE_PASSWORD")
            if (storeFileCandidate.exists() && storePassword != null) {
                storeFile = storeFileCandidate
                this.storePassword = storePassword
                keyAlias = signingSecret("FORUMLITE_KEY_ALIAS") ?: "forumlite"
                keyPassword = signingSecret("FORUMLITE_KEY_PASSWORD") ?: storePassword
            }
        }
    }

    buildTypes {
        val releaseSigning = signingConfigs.getByName("release").takeIf { it.storeFile != null }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = releaseSigning
        }
        debug {
            // 有发布签名时沿用，保证 debug/release 互装不丢数据；否则回退本机 debug 签名
            if (releaseSigning != null) signingConfig = releaseSigning
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // core
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":core:bbcode"))
    implementation(project(":core:session"))
    implementation(project(":core:database"))
    // feature
    implementation(project(":feature:auth"))
    implementation(project(":feature:board"))
    implementation(project(":feature:topic"))
    implementation(project(":feature:post"))
    implementation(project(":feature:message"))
    implementation(project(":feature:user"))
    implementation(project(":feature:search"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    ksp(libs.hilt.compiler)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit4)
}
