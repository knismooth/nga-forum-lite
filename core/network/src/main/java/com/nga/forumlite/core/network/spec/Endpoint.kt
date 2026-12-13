package com.nga.forumlite.core.network.spec

/** 网关端点（架构说明：nuke.php / app_api.php / read.php） */
sealed interface Endpoint {
    /** JSON 网关：/app_api.php?__lib=<lib>&__act=<act>（主力，附 __output） */
    data class AppApi(
        val lib: String,
        val act: String,
    ) : Endpoint

    /** 论坛传统网关：/nuke.php?_act=<act> 或 /nuke.php?__lib=<lib>&__act=<act> */
    data class Nuke(
        val lib: String? = null,
        val act: String? = null,
    ) : Endpoint

    /** 阅读网关：/read.php?tid=<tid>（文章正文） */
    data class Read(
        val tid: Long,
    ) : Endpoint

    /** 构建网关路径（不含 host） */
    fun path(): String =
        when (this) {
            is AppApi -> "/app_api.php"
            is Nuke -> "/nuke.php"
            is Read -> "/read.php"
        }

    /** 网关级查询参数（__lib、__act、_act、tid） */
    fun gatewayParams(): Map<String, String> =
        when (this) {
            is AppApi -> mapOf("__lib" to lib, "__act" to act)
            is Nuke ->
                buildMap {
                    lib?.let { put("__lib", it) }
                    if (lib != null) {
                        // 实测：带 __lib 的端点用双下划线 __act；仅 _act 为老式表单端点
                        act?.let { put("__act", it) }
                    } else {
                        act?.let { put("_act", it) }
                    }
                }
            is Read -> mapOf("tid" to tid.toString())
        }
}

/** __output 响应模式（接口参考：12=JSON 标准，14=JSON v2） */
enum class OutputMode(
    val value: String,
) {
    JSON_12("12"),
    JSON_14("14"),
}
