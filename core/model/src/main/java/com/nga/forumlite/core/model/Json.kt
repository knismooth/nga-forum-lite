package com.nga.forumlite.core.model

import kotlinx.serialization.json.Json

/**
 * 全局 JSON 配置：服务端字段漂移容忍（未知字段忽略、null 字段缺省）。
 * 所有解析统一走这里。
 */
val NgaJson =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }
