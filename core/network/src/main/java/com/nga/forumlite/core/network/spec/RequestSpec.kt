package com.nga.forumlite.core.network.spec

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 请求规范（架构说明）。
 * 服务端请求的签名值按调用点顺序拼接——这是协议兼容的最关键约束（接口参考）。
 */
data class RequestSpec(
    val endpoint: Endpoint,
    /** 业务参数（保持插入序；公共参数 app_id/t/access_uid/access_token/sign/checksum 由拦截器注入） */
    val params: LinkedHashMap<String, String> = linkedMapOf(),
    /** 参与签名的值（顺序敏感！见 接口参考各端点表"签名值"列） */
    val signValues: List<String> = emptyList(),
    /** 是否附 __ngaClientChecksum（POST 写操作与部分敏感 GET，接口参考表 CK 列） */
    val needChecksum: Boolean = false,
    /** __output 参数 */
    val output: OutputMode = OutputMode.JSON_12,
    /** 请求方法（默认 GET；POST 时业务参数进 form body） */
    val method: HttpMethod = HttpMethod.GET,
    /** 多主机轮换时是否跟随当前主机（默认是；静态资源类请求可固定） */
    val useActiveHost: Boolean = true,
) {
    enum class HttpMethod { GET, POST }

    /** 业务参数 + 网关参数的完整参数表（不含公共参数/签名，供测试断言） */
    fun buildFullParams(): LinkedHashMap<String, String> {
        val all = LinkedHashMap<String, String>()
        all.putAll(endpoint.gatewayParams())
        all.putAll(params)
        return all
    }

    /** 从完整 URL 构造（测试用：把 URL 与参数拆回 spec） */
    companion object {
        fun fromUrl(
            url: String,
            method: HttpMethod = HttpMethod.GET,
        ): RequestSpec? {
            val httpUrl = url.toHttpUrlOrNull() ?: return null
            val endpoint =
                when {
                    httpUrl.pathSegments.contains("app_api.php") -> {
                        val lib = httpUrl.queryParameter("__lib").orEmpty()
                        val act = httpUrl.queryParameter("__act").orEmpty()
                        Endpoint.AppApi(lib, act)
                    }
                    httpUrl.pathSegments.contains("nuke.php") -> {
                        val lib = httpUrl.queryParameter("__lib")
                        val act = httpUrl.queryParameter("_act")
                        Endpoint.Nuke(lib, act)
                    }
                    httpUrl.pathSegments.contains("read.php") ->
                        Endpoint.Read(httpUrl.queryParameter("tid")?.toLongOrNull() ?: 0L)
                    else -> return null
                }
            val params = LinkedHashMap<String, String>()
            httpUrl.queryParameterNames.forEach { name ->
                if (name !in
                    setOf(
                        "__lib",
                        "__act",
                        "_act",
                        "tid",
                        "app_id",
                        "t",
                        "access_uid",
                        "access_token",
                        "sign",
                        "__ngaClientChecksum",
                        "__output",
                    )
                ) {
                    params[name] = httpUrl.queryParameter(name).orEmpty()
                }
            }
            return RequestSpec(endpoint = endpoint, params = params, method = method)
        }
    }
}
