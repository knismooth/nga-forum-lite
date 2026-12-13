package com.nga.forumlite.core.network

import com.nga.forumlite.core.network.crypto.ClientChecksum
import com.nga.forumlite.core.network.crypto.Signer
import com.nga.forumlite.core.network.interceptor.NgaHeadersConfig
import com.nga.forumlite.core.network.spec.SpecRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * 网络客户端集成测试（MockWebServer）：公共参数/sign 注入、错误码映射、重试与主机切换。
 * 测试把默认主机指到 MockWebServer（HostManager.defaultHost 覆盖），其余行为与生产一致。
 */
class NgaApiClientTest {
    private lateinit var server: MockWebServer
    private var clock = 1_752_600_000L

    @BeforeTest
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @AfterTest
    fun tearDown() {
        server.shutdown()
    }

    /** 指向 MockWebServer 的主机管理器（默认主机 = localhost:port；备选链为死端口，避免测试触网） */
    private fun localHostManager(): HostManager =
        HostManager(
            { clock },
            defaultHost = "${server.hostName}:${server.port}",
            fallbackChain = listOf("localhost:1", "localhost:2"),
        )

    private fun api(
        hostManager: HostManager = localHostManager(),
        session: SessionProvider = SessionProvider.Empty,
    ): NgaApiClient {
        val ok =
            OkHttpClient
                .Builder()
                .apply {
                    NgaApiClient.defaultInterceptors(hostManager, session, { clock }, NgaHeadersConfig()).forEach {
                        addInterceptor(it)
                    }
                }.build()
        // MockWebServer 为明文 HTTP：测试注入 http scheme（生产固定 https，架构说明）
        return NgaApiClient(hostManager, session, { clock }, NgaHeadersConfig(), ok, scheme = "http")
    }

    @Test
    fun `code=12 映射 SessionExpired`() =
        runTest {
            server.enqueue(MockResponse().setBody("""{"code":12,"msg":"token 失效","result":null}"""))
            val e =
                assertFailsWith<NgaApiException.SessionExpired> {
                    api().executeJson(SpecRegistry.boardCategory())
                }
            assertEquals("登录态已失效 (code=12) token 失效", e.message)
        }

    @Test
    fun `code=521 映射 RiskControl`() =
        runTest {
            server.enqueue(MockResponse().setBody("""{"code":521,"msg":"风险拦截","result":null}"""))
            assertFailsWith<NgaApiException.RiskControl> {
                api().executeJson(SpecRegistry.boardCategory())
            }
        }

    @Test
    fun `业务错误码映射 ApiError 并携带 msg`() =
        runTest {
            server.enqueue(MockResponse().setBody("""{"code":1001,"msg":"参数错误","result":null}"""))
            val e =
                assertFailsWith<NgaApiException.ApiError> {
                    api().executeJson(SpecRegistry.boardCategory())
                }
            assertEquals(1001, e.code)
            assertEquals("参数错误", e.serverMsg)
        }

    @Test
    fun `HTTP 500 映射 HttpStatusException`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(500).setBody("server error"))
            assertFailsWith<HttpStatusException> {
                api().executeJson(SpecRegistry.boardCategory())
            }
        }

    @Test
    fun `GET - 公共参数与 sign 注入 URL - 头与 Referer 正确（nuke GET 端点）`() =
        runTest {
            server.enqueue(MockResponse().setBody("""{"code":0,"msg":"","result":[]}"""))
            api().executeJson(SpecRegistry.reportPredef())

            val recorded = server.takeRequest()
            val expectedSign = Signer.sign("", "", clock, emptyList())
            val path = recorded.path!!
            assertTrue("app_id=1010" in path, path)
            assertTrue("t=$clock" in path, path)
            assertTrue("sign=$expectedSign" in path, path)
            assertTrue("access_uid=" in path, path)
            assertTrue("__output=12" in path, path)
            assertTrue("__lib=log_post" in path && "_act=get_report_predef" in path, path)
            val config = NgaHeadersConfig()
            assertEquals(
                config.xUserAgent.trim(),
                recorded.getHeader("X-USER-AGENT")!!.trim(),
                "OkHttp 会 trim 头值尾部空白",
            )
            assertEquals("http://${server.hostName}:${server.port}", recorded.getHeader("Referer"), "Referer 不带尾斜杠")
            assertEquals(config.channel, recorded.getHeader("X-NGA-CHANNEL"))
            assertEquals(config.versionName, recorded.getHeader("X-NGA-VERSION-NAME"))
        }

    @Test
    fun `POST - 版块树参数进 body（app_api 全 POST）`() =
        runTest {
            server.enqueue(MockResponse().setBody("""{"code":0,"msg":"","result":[]}"""))
            api().executeJson(SpecRegistry.boardCategory())
            val recorded = server.takeRequest()
            val body = recorded.body.readUtf8()
            assertTrue("_v=2" in body, body)
            assertTrue("__lib=home" in recorded.path!!, recorded.path!!)
        }

    @Test
    fun `POST - 参数 sign checksum 进 body`() =
        runTest {
            server.enqueue(MockResponse().setBody("""{"code":0,"msg":"","result":[]}"""))
            val session =
                object : SessionProvider {
                    override fun uid(): String = "12345"

                    override fun token(): String = "token-abc"
                }
            api(session = session).executeJson(SpecRegistry.tieTiao(999, "贴条内容"))

            val recorded = server.takeRequest()
            val body = recorded.body.readUtf8()
            val encodedContent = java.net.URLEncoder.encode("贴条内容", "UTF-8")
            assertTrue("tid=999" in body, body)
            assertTrue("content=$encodedContent" in body, body)
            val expectedSign = Signer.sign("12345", "token-abc", clock, listOf("999", "贴条内容"))
            assertTrue("sign=$expectedSign" in body, body)
            val expectedChecksum = ClientChecksum.checksum("12345", clock)
            assertTrue("__ngaClientChecksum=$expectedChecksum" in body, body)
            assertTrue("access_uid=12345" in body && "access_token=token-abc" in body, body)
        }

    @Test
    fun `网络错误 - 重试 2 次 - 主机降级 - 抛 Network`() {
        // 关闭 server 使连接必然失败（ConnectException → IOException 分支）
        val hm = localHostManager()
        val failingPort = server.port
        server.shutdown()
        val api = api(hostManager = hm)
        runBlocking {
            val e =
                assertFailsWith<NgaApiException.Network> {
                    api.executeJson(SpecRegistry.boardCategory())
                }
            assertTrue(hm.demotedHosts().isNotEmpty(), "失败主机应被降级")
            assertTrue(e.lastHost.contains(failingPort.toString()), e.lastHost)
        }
    }

    @Test
    fun `主机降级与恢复 - 5 分钟窗口`() {
        val hm = HostManager({ clock })
        hm.onFailure(HostManager.DEFAULT_HOST)
        assertEquals("nga.cn", hm.activeHost(), "默认主机降级后切备选链第一台")
        clock += 301
        assertEquals(HostManager.DEFAULT_HOST, hm.activeHost(), "超过 5 分钟恢复默认主机")
    }

    @Test
    fun `分页解析 - data 数组与动态元数据键`() =
        runTest {
            server.enqueue(
                MockResponse().setBody(
                    """{"code":0,"result":{"__T__ROWS":42,"data":[{"tid":1},{"tid":2}]}}""",
                ),
            )
            val paged =
                api().executePaged(
                    SpecRegistry.topicList("1"),
                    com.nga.forumlite.core.model.Subject
                        .serializer(),
                )
            assertEquals(2, paged.items.size)
            assertEquals(42, paged.meta.totalRows)
        }

    @Test
    fun `分页解析 - result 直接为数组`() =
        runTest {
            server.enqueue(
                MockResponse().setBody(
                    """{"code":0,"result":[{"did":1,"from_username":"a"},{"did":2,"from_username":"b"}]}""",
                ),
            )
            val paged =
                api().executePaged(
                    SpecRegistry.messageList(),
                    com.nga.forumlite.core.model.Dialogue
                        .serializer(),
                )
            assertEquals(2, paged.items.size)
            assertEquals(1, paged.items[0].did)
        }
}
