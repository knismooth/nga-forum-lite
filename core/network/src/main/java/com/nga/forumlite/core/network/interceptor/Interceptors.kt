package com.nga.forumlite.core.network.interceptor

import com.nga.forumlite.core.model.CommonDataBean
import com.nga.forumlite.core.model.NgaCodes
import com.nga.forumlite.core.model.NgaJson
import com.nga.forumlite.core.network.HostManager
import com.nga.forumlite.core.network.HttpStatusException
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.SessionProvider
import com.nga.forumlite.core.network.TimeSource
import com.nga.forumlite.core.network.crypto.ClientChecksum
import com.nga.forumlite.core.network.crypto.Signer
import com.nga.forumlite.core.network.spec.RequestSpec
import com.nga.forumlite.core.network.spec.SpecRegistry
import kotlinx.serialization.json.JsonElement
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException

/**
 * 客户端请求头配置。服务端会校验 UA、版本号与渠道头，缺省值即默认可用的一组；
 * 自建部署或协议变更时可通过构造参数覆盖（测试用 mock 主机时也便于改）。
 */
data class NgaHeadersConfig(
    /** User-Agent 追加后缀（服务端按客户端标识校验） */
    val userAgentSuffix: String = " Nga_Official/90967",
    /** X-USER-AGENT：`<客户端标识>/<版本码>(<制造商> <机型>;Android <版本>)` */
    val xUserAgent: String = "Nga_Official/90967(Unknown Android;Android 13) ",
    /** X-NGA-CHANNEL 渠道号 */
    val channel: String = "UMENG_CHANNEL",
    /** X-NGA-VERSION-NAME 版本名 */
    val versionName: String = "9.9.67",
    /** X-NGA-VERSION-CODE 版本码 */
    val versionCode: String = "1",
)

/** 拦截器链顺序（架构说明；Retry 置顶保证每次重试都重走全套头/签名逻辑） */
internal object InterceptorOrder {
    /** Retry 必须最先加入：重试时重建请求 → 后续拦截器为新主机重新生成 Referer/签名 */
    const val RETRY = 0
    const val HOST_HEADER = 1
    const val COMMON_PARAM = 2
    const val COOKIE_SYNC = 3
    const val ERROR_MAPPING = 4
}

/**
 * [1] HostHeaderInterceptor：Referer/X-USER-AGENT/X-NGA-CHANNEL/User-Agent（架构说明）。
 * Referer 与请求主机绑定（图片服务鉴权依赖 Referer，接口参考）。
 */
class HostHeaderInterceptor(
    private val config: NgaHeadersConfig,
    private val userAgentProvider: () -> String = {
        "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 Chrome/100.0.0.0 Mobile Safari/537.36"
    },
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        // Referer 固定为请求主机（不带路径与尾斜杠），部分图片服务依赖它做鉴权
        val url = chain.request().url
        val referer =
            url
                .toString()
                .substringBefore("?")
                .let { full -> "${url.scheme}://" + full.substringAfter("://").substringBefore("/") }
        val request =
            chain
                .request()
                .newBuilder()
                .header("Referer", referer)
                .header("X-USER-AGENT", config.xUserAgent)
                .header("X-NGA-CHANNEL", config.channel)
                .header("X-NGA-VERSION-NAME", config.versionName)
                .header("X-NGA-VERSION-CODE", config.versionCode)
                .header("User-Agent", userAgentProvider() + config.userAgentSuffix)
                .build()
        return chain.proceed(request)
    }
}

/**
 * [2] CommonParamInterceptor：注入 app_id/t/access_uid/access_token/sign/__output/__ngaClientChecksum
 * （读取 RequestSpec 标记；GET 进 URL，POST 进 form body）。
 */
class CommonParamInterceptor(
    private val sessionProvider: SessionProvider,
    private val timeSource: TimeSource,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val spec = request.tag(RequestSpec::class.java) ?: return chain.proceed(request)
        val t = timeSource.epochSeconds()
        val uid = sessionProvider.uid()
        val token = sessionProvider.token()
        // 切号例外：spec 自带目标账号凭据（access_uid/access_token）时，
        // 公共参数不再重复注入（重复键会被服务端取后值导致 SESSION TIMEOUT），
        // 签名也以目标凭据计算。
        val overrideUid = spec.params["access_uid"]
        val overrideToken = spec.params["access_token"]
        val sign = Signer.sign(overrideUid ?: uid, overrideToken ?: token, t, spec.signValues)
        val common =
            linkedMapOf(
                "app_id" to SpecRegistry.APP_ID,
                "t" to t.toString(),
                "access_uid" to uid,
                "access_token" to token,
                "sign" to sign,
            )
        if (overrideUid != null || overrideToken != null) {
            common.remove("access_uid")
            common.remove("access_token")
        }
        if (spec.needChecksum) {
            common["__ngaClientChecksum"] = ClientChecksum.checksum(uid, t)
        }
        common["__output"] = spec.output.value

        val newRequest =
            when (spec.method) {
                RequestSpec.HttpMethod.GET -> {
                    val builder = request.url.newBuilder()
                    spec.params.forEach { (k, v) -> builder.addQueryParameter(k, v) }
                    common.forEach { (k, v) -> builder.addQueryParameter(k, v) }
                    request.newBuilder().url(builder.build()).build()
                }
                RequestSpec.HttpMethod.POST -> {
                    val bodyBuilder = FormBody.Builder()
                    spec.params.forEach { (k, v) -> bodyBuilder.add(k, v) }
                    common.forEach { (k, v) -> bodyBuilder.add(k, v) }
                    request.newBuilder().post(bodyBuilder.build()).build()
                }
            }
        return chain.proceed(newRequest)
    }
}

/** [3] CookieSyncInterceptor：NGA 域 Cookie 与 SessionProvider 同步（WebView 复用登录态，架构说明） */
class CookieSyncInterceptor(
    private val sessionProvider: SessionProvider,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val host = chain.request().url.host
        val isNgaDomain =
            host.endsWith("nga.cn") ||
                host.endsWith("ngabbs.com") ||
                host.endsWith("ngacn.cc") ||
                host.endsWith("178.com") ||
                host.endsWith("bigccq.cn")
        val request =
            if (isNgaDomain) {
                chain
                    .request()
                    .newBuilder()
                    .header("Cookie", "access_uid=${sessionProvider.uid()}; access_token=${sessionProvider.token()}")
                    .build()
            } else {
                chain.request()
            }
        return chain.proceed(request)
    }
}

/**
 * [4] RetryInterceptor：网络类错误重试 2 次（指数退避 500ms/1000ms），并触发主机切换决策（架构说明）。
 * 重试时用新主机重建请求 URL，重新走下游拦截器（Referer/签名按新请求重新生成）。
 */
class RetryInterceptor(
    private val hostManager: HostManager,
    private val maxRetries: Int = 2,
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        var lastError: IOException? = null
        var currentChain: Interceptor.Chain = chain
        for (attempt in 0..maxRetries) {
            val currentHost = currentChain.request().url.host
            try {
                val response = currentChain.proceed(currentChain.request())
                hostManager.onSuccess(currentHost)
                return response
            } catch (e: IOException) {
                lastError = e
                hostManager.onFailure(currentHost)
                if (attempt < maxRetries) {
                    sleep(RETRY_BACKOFF_MS[attempt])
                    // 新主机可能带端口（测试/代理场景），用 URL 解析拆开再替换
                    val parsed =
                        "${currentChain.request().url.scheme}://${hostManager.activeHost()}/"
                            .toHttpUrlOrNull() ?: continue
                    val newUrl =
                        currentChain
                            .request()
                            .url
                            .newBuilder()
                            .scheme(parsed.scheme)
                            .host(parsed.host)
                            .port(parsed.port)
                            .build()
                    val newRequest =
                        currentChain
                            .request()
                            .newBuilder()
                            .url(newUrl)
                            .build()
                    // 新请求重新经过本拦截器下游的所有拦截器（Referer/签名按新主机重新生成）
                    currentChain =
                        object : Interceptor.Chain by currentChain {
                            override fun request() = newRequest
                        }
                }
            }
        }
        throw NgaApiException.Network(hostManager.activeHost(), lastError ?: IOException("unknown"))
    }

    companion object {
        private val RETRY_BACKOFF_MS = longArrayOf(500, 1000)
    }
}

/**
 * [5] ErrorMappingInterceptor：HTTP/协议错误 → 领域错误（架构说明）。
 * code=12 → SessionExpired；521 → RiskControl；其余非 0 → ApiError；4xx/5xx → HttpStatusException。
 */
class ErrorMappingInterceptor : Interceptor {
    @Suppress("TooGenericExceptionCaught", "SwallowedException") // 非标准 JSON（HTML 风险页）原样返回是刻意行为
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (!response.isSuccessful) {
            response.close()
            throw HttpStatusException(response.code, response.request.url.toString())
        }
        // peek 整个 body（列表响应可达数百 KB；接口响应用于页面展示而非流式处理）
        val peeked = response.peekBody(Long.MAX_VALUE)
        val bodyText = peeked.string()
        val parsed =
            try {
                NgaJson.decodeFromString(CommonDataBean.serializer(JsonElement.serializer()), bodyText)
            } catch (e: Exception) {
                // 非标准 JSON（如 HTML 风险页）：原样返回，由调用方决定展示（521 页面等）
                return response
                    .newBuilder()
                    .body(bodyText.toResponseBody(peeked.contentType()))
                    .build()
            }
        when {
            parsed.code == NgaCodes.SESSION_EXPIRED ->
                throw NgaApiException.SessionExpired(parsed.msg)
            parsed.code == NgaCodes.RISK_CONTROL ->
                throw NgaApiException.RiskControl(parsed.msg)
            parsed.code != NgaCodes.OK ->
                throw NgaApiException.ApiError(parsed.code, parsed.msg)
        }
        return response
            .newBuilder()
            .body(bodyText.toResponseBody(peeked.contentType()))
            .build()
    }
}
