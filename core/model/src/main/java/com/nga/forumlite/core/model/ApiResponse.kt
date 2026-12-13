package com.nga.forumlite.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * 响应壳（接口参考）：`{"code": 0, "msg": "...", "result": ...}`
 * CommonDataBean 附带大量辅助字段（currentPage/page/fid 等），按需收录。
 */
@Serializable
data class CommonDataBean<T>(
    @SerialName("code") val code: Int = 0,
    @SerialName("msg") val msg: String = "",
    @SerialName("result") val result: T? = null,
    @SerialName("currentPage") val currentPage: Int = 1,
    @SerialName("page") val page: Int = 1,
)

/** 错误码（架构说明） */
object NgaCodes {
    const val OK = 0
    const val SESSION_EXPIRED = 12
    const val RISK_CONTROL = 521
}

/**
 * 列表类 result 的通用承载：直接以 JsonElement 接收（各端点 result 结构差异大），
 * 分页元数据（__T__ROWS/__ROWS 等）由 [PagingMeta.read] 提取（接口参考）。
 */
@Serializable
data class RawResult(
    @SerialName("result") val result: JsonElement? = null,
)

/** 分页元数据（动态键，从 result JsonObject 读取） */
data class PagingMeta(
    val totalRows: Int? = null,
    val rowsPerPage: Int? = null,
    val totalPages: Int? = null,
    val currentPage: Int? = null,
) {
    companion object {
        private val TOTAL_KEYS = listOf("__T__ROWS", "__ROWS", "total")
        private val PER_PAGE_KEYS = listOf("__T__ROWS_PAGE", "__ROWS_PAGE")
        private val PAGE_KEYS = listOf("__PAGE", "page", "currentPage")
        private val TOTAL_PAGES_KEYS = listOf("__T__PAGES", "pages")

        fun read(result: JsonElement?): PagingMeta {
            val obj = result as? kotlinx.serialization.json.JsonObject ?: return PagingMeta()

            fun firstInt(keys: List<String>): Int? =
                keys.firstNotNullOfOrNull { key ->
                    (obj[key] as? kotlinx.serialization.json.JsonPrimitive)?.let { it.content.toIntOrNull() }
                }

            return PagingMeta(
                totalRows = firstInt(TOTAL_KEYS),
                rowsPerPage = firstInt(PER_PAGE_KEYS),
                totalPages = firstInt(TOTAL_PAGES_KEYS),
                currentPage = firstInt(PAGE_KEYS),
            )
        }
    }
}
