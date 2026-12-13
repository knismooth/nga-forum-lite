package com.nga.forumlite.core.network

import com.nga.forumlite.core.model.CommonDataBean
import com.nga.forumlite.core.model.NgaJson
import com.nga.forumlite.core.model.PagingMeta
import com.nga.forumlite.core.network.interceptor.CommonParamInterceptor
import com.nga.forumlite.core.network.interceptor.CookieSyncInterceptor
import com.nga.forumlite.core.network.interceptor.ErrorMappingInterceptor
import com.nga.forumlite.core.network.interceptor.HostHeaderInterceptor
import com.nga.forumlite.core.network.interceptor.NgaHeadersConfig
import com.nga.forumlite.core.network.interceptor.RetryInterceptor
import com.nga.forumlite.core.network.spec.RequestSpec
import com.nga.forumlite.core.network.spec.SpecRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * NgaApi 客户端（架构说明：OkHttp + 拦截器链 + 主机轮换 + 分页封装）。
 * 纯 JVM 实现（协议层无 UI 依赖，可独立编译测试）。
 */
class NgaApiClient(
    private val hostManager: HostManager,
    private val sessionProvider: SessionProvider = SessionProvider.Empty,
    private val timeSource: TimeSource = SystemTimeSource,
    private val headersConfig: NgaHeadersConfig = NgaHeadersConfig(),
    private val client: OkHttpClient = defaultOkHttp(),
    /** 生产固定 https（架构说明 不允许 cleartext）；测试注入 http 指向 MockWebServer */
    private val scheme: String = "https",
    /** debug 请求/响应日志（排障用，logcat tag=NgaApi；release 关闭） */
    debugLog: Boolean = false,
    /** 完整响应落盘（排障：logcat 行有 4KB 上限，大响应截断时写文件） */
    private val rawLogSink: ((String) -> Unit)? = null,
) {
    private val debugLogger: ((String) -> Unit)? =
        if (debugLog) {
            { msg -> println("NgaApi: $msg") }
        } else {
            null
        }

    /** 当前主机（DataStore "mainssl" 语义；故障自动切换由 HostManager 决定） */
    fun activeBaseUrl(): HttpUrl = "$scheme://${hostManager.activeHost()}/".toHttpUrl()

    /** 构建请求（业务参数由 CommonParamInterceptor 从 spec 标记注入） */
    private fun buildRequest(spec: RequestSpec): Request {
        val base = activeBaseUrl()
        val urlBuilder =
            base
                .newBuilder()
                .encodedPath(spec.endpoint.path())
        spec.endpoint.gatewayParams().forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val builder =
            Request
                .Builder()
                .url(urlBuilder.build())
                .tag(RequestSpec::class.java, spec)
        if (spec.method == RequestSpec.HttpMethod.POST) {
            builder.post(EMPTY_BODY_PLACEHOLDER)
        }
        return builder.build()
    }

    /** 原始 JSON 响应（result 为 JsonElement） */
    suspend fun executeJson(spec: RequestSpec): JsonElement =
        withContext(Dispatchers.IO) {
            val request = buildRequest(spec)
            debugLogger?.invoke(">> ${request.method} ${request.url}")
            val response = client.newCall(request).execute()
            response.use { resp ->
                val text = resp.body?.string() ?: "{}"
                debugLogger?.invoke("<< ${resp.code} ${text.take(20000)}")
                try {
                    val parsed = NgaJson.decodeFromString(CommonDataBean.serializer(JsonElement.serializer()), text)
                    parsed.result ?: JsonObject(emptyMap())
                } catch (e: Exception) {
                    // 排障：decode 失败时输出完整原始响应（定位字段类型漂移）
                    debugLogger?.invoke("<<< DECODE FAIL: ${e.message}")
                    debugLogger?.invoke("<<< RAW: ${text.take(4000)}")
                    throw e
                }
            }
        }

    /** 完整响应 JSON（含 result 之外的顶层字段，如 B1 的 forum_recommend/forum_icon_pre） */
    suspend fun executeFullJson(spec: RequestSpec): JsonElement =
        withContext(Dispatchers.IO) {
            val request = buildRequest(spec)
            debugLogger?.invoke(">> ${request.method} ${request.url}")
            val response = client.newCall(request).execute()
            response.use { resp ->
                val text = resp.body?.string() ?: "{}"
                debugLogger?.invoke("<< ${resp.code} ${text.take(20000)}")
                NgaJson.parseToJsonElement(text)
            }
        }

    /** 类型化响应（直接反序列化 result） */
    suspend fun <T> execute(
        spec: RequestSpec,
        deserializer: KSerializer<T>,
    ): T =
        withContext(Dispatchers.IO) {
            val response = client.newCall(buildRequest(spec)).execute()
            response.use { resp ->
                val text = resp.body?.string() ?: error("empty body")
                val parsed = NgaJson.decodeFromString(CommonDataBean.serializer(deserializer), text)
                parsed.result ?: error("result is null for ${spec.endpoint}")
            }
        }

    /** 分页执行（自动提取 result 内的列表与分页元数据，Paging.read） */
    suspend fun <T> executePaged(
        spec: RequestSpec,
        deserializer: KSerializer<T>,
    ): PagedResult<T> =
        executeJson(spec).let { json ->
            try {
                PagedResult.read(json, deserializer)
            } catch (e: Exception) {
                debugLogger?.invoke("<<< PAGED DECODE FAIL: ${e.message}")
                debugLogger?.invoke("<<< PAGED RAW: ${json.toString().take(4000)}")
                throw e
            }
        }

    /** 自定义请求执行（WebView 外接/上传等场景） */
    fun callFactory() = client

    /**
     * 裸 multipart 上传：POST 到预检响应返回的 attach_url（服务器下发，非固定域名），
     * 无公共参数/签名（裸 HttpURLConnection 实现）；
     * 响应为混合文本（attachments:'..' attachments_check:'..' url:'..'），调用方自行解析。
     */
    suspend fun executeRawMultipart(
        url: String,
        fields: Map<String, String>,
        fileParts: List<MultipartFilePart>,
    ): String =
        withContext(Dispatchers.IO) {
            val body =
                okhttp3.MultipartBody
                    .Builder()
                    .setType(okhttp3.MultipartBody.FORM)
                    .apply {
                        fields.forEach { (k, v) -> addFormDataPart(k, v) }
                        fileParts.forEach { part ->
                            addFormDataPart(part.fieldName, part.fileName, part.requestBody)
                        }
                    }.build()
            val request =
                Request
                    .Builder()
                    .url(url)
                    .post(body)
                    .build()
            val response = client.newCall(request).execute()
            response.use { resp -> resp.body?.string() ?: "" }
        }

    /** 排障：把原始响应写出（供解析失败场景调用） */
    fun logRaw(text: String) {
        rawLogSink?.invoke(text)
    }

    /**
     * Multipart 执行（附件上传）：文件 part 由调用方提供；
     * spec 业务参数 + 公共参数（app_id/t/access_uid/access_token/sign）+ auth=checksum 一起进 multipart body。
     */
    suspend fun executeMultipart(
        spec: RequestSpec,
        fileParts: List<MultipartFilePart>,
    ): JsonElement =
        withContext(Dispatchers.IO) {
            val t = timeSource.epochSeconds()
            val uid = sessionProvider.uid()
            val token = sessionProvider.token()
            val sign =
                com.nga.forumlite.core.network.crypto.Signer
                    .sign(uid, token, t, spec.signValues)
            val body =
                okhttp3.MultipartBody
                    .Builder()
                    .setType(okhttp3.MultipartBody.FORM)
                    .apply {
                        spec.params.forEach { (k, v) -> addFormDataPart(k, v) }
                        addFormDataPart("app_id", SpecRegistry.APP_ID)
                        addFormDataPart("t", t.toString())
                        addFormDataPart("access_uid", uid)
                        addFormDataPart("access_token", token)
                        addFormDataPart("sign", sign)
                        // 附件上传：auth 字段 = __ngaClientChecksum（接口参考）
                        addFormDataPart(
                            "auth",
                            com.nga.forumlite.core.network.crypto.ClientChecksum
                                .checksum(uid, t),
                        )
                        addFormDataPart("__output", spec.output.value)
                        fileParts.forEach { part ->
                            addFormDataPart(
                                part.fieldName,
                                part.fileName,
                                part.requestBody,
                            )
                        }
                    }.build()
            val request =
                Request
                    .Builder()
                    .url(
                        activeBaseUrl()
                            .newBuilder()
                            .encodedPath(spec.endpoint.path())
                            .apply { spec.endpoint.gatewayParams().forEach { (k, v) -> addQueryParameter(k, v) } }
                            .build(),
                    ).post(body)
                    .build()
            val response = client.newCall(request).execute()
            response.use { resp ->
                val text = resp.body?.string() ?: "{}"
                val parsed = NgaJson.decodeFromString(CommonDataBean.serializer(JsonElement.serializer()), text)
                parsed.result ?: JsonObject(emptyMap())
            }
        }

    companion object {
        fun defaultOkHttp(): OkHttpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()

        /** 组合默认拦截器链（顺序：Retry → HostHeader → CommonParam → CookieSync → ErrorMapping） */
        fun defaultInterceptors(
            hostManager: HostManager,
            sessionProvider: SessionProvider,
            timeSource: TimeSource,
            headersConfig: NgaHeadersConfig,
        ): List<okhttp3.Interceptor> =
            listOf(
                RetryInterceptor(hostManager),
                HostHeaderInterceptor(headersConfig),
                CommonParamInterceptor(sessionProvider, timeSource),
                CookieSyncInterceptor(sessionProvider),
                ErrorMappingInterceptor(),
            )
    }
}

/** POST 占位 body：参数由 CommonParamInterceptor 填表（避免与 spec 参数重复） */
private val EMPTY_BODY_PLACEHOLDER: okhttp3.RequestBody =
    okhttp3.FormBody.Builder().build()

/** Multipart 文件 part（附件上传） */
data class MultipartFilePart(
    val fieldName: String,
    val fileName: String,
    val requestBody: okhttp3.RequestBody,
)

/** 分页结果（架构说明：page 1 起；元数据见 接口参考 动态键） */
data class PagedResult<T>(
    val items: List<T>,
    val meta: PagingMeta,
    val raw: JsonElement,
) {
    val hasMore: Boolean
        get() = (meta.totalPages?.let { (meta.currentPage ?: 1) < it } ?: items.isNotEmpty())

    companion object {
        /** 从 result 提取列表：result 为数组，或 result 为对象时取其 data/__R 数组字段 */
        fun <T> read(
            rawResult: JsonElement,
            deserializer: KSerializer<T>,
        ): PagedResult<T> {
            val listElement: JsonElement? =
                when (rawResult) {
                    is JsonArray -> rawResult
                    is JsonObject -> rawResult["data"] ?: rawResult["__R"] ?: rawResult
                    else -> null
                }
            val items =
                listElement?.let { element ->
                    if (element is JsonArray) {
                        NgaJson.decodeFromString(ListSerializer(deserializer), element.toString())
                    } else {
                        runCatching { listOf(NgaJson.decodeFromString(deserializer, element.toString())) }
                            .getOrDefault(emptyList())
                    }
                } ?: emptyList()
            return PagedResult(items, PagingMeta.read(rawResult), rawResult)
        }
    }
}
