package com.nga.forumlite.core.session

import android.content.Context
import com.nga.forumlite.core.database.dao.AccountDao
import com.nga.forumlite.core.network.HostManager
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.SessionProvider
import com.nga.forumlite.core.network.SystemTimeSource
import com.nga.forumlite.core.network.interceptor.NgaHeadersConfig
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Singleton

/** core/session + core/network 的 Hilt 装配（会话是网络凭据的唯一来源） */
@Module
@InstallIn(SingletonComponent::class)
object SessionModule {
    @Provides
    @Singleton
    fun provideActiveUidStore(
        @ApplicationContext context: Context,
    ): ActiveUidStore = DataStoreActiveUidStore(context)

    @Provides
    @Singleton
    fun provideTokenCipher(): TokenCipher = KeystoreTokenCipher()

    @Provides
    @Singleton
    fun provideSessionManager(
        accountDao: AccountDao,
        activeUidStore: ActiveUidStore,
        tokenCipher: TokenCipher,
        dialogueCacheDao: com.nga.forumlite.core.database.dao.DialogueCacheDao,
        notificationCacheDao: com.nga.forumlite.core.database.dao.NotificationCacheDao,
    ): SessionManager = SessionManager(accountDao, activeUidStore, tokenCipher, dialogueCacheDao, notificationCacheDao)

    @Provides
    @Singleton
    fun provideHostManager(): HostManager = HostManager(SystemTimeSource)

    @Provides
    @Singleton
    fun provideNgaApiClient(
        hostManager: HostManager,
        sessionManager: SessionManager,
        @ApplicationContext context: Context,
    ): NgaApiClient {
        val headers = NgaHeadersConfig()
        val ok =
            OkHttpClient
                .Builder()
                .apply {
                    NgaApiClient
                        .defaultInterceptors(hostManager, sessionManager, SystemTimeSource, headers)
                        .forEach { addInterceptor(it) }
                    if (BuildConfig.DEBUG) {
                        // 请求体日志（排障：sign 输入/参数顺序问题定位；network 拦截器位于业务拦截器之后，能看到最终表单）
                        addNetworkInterceptor { chain ->
                            val req = chain.request()
                            val body =
                                (req.body as? okhttp3.FormBody)?.let { form ->
                                    (0 until form.size).joinToString("&") { i ->
                                        "${form.encodedName(i)}=${form.encodedValue(i)}"
                                    }
                                } ?: ""
                            println("NgaApi: >> body $body")
                            chain.proceed(req)
                        }
                    }
                }.build()
        val rawSink: ((String) -> Unit)? =
            if (BuildConfig.DEBUG) {
                // 解析失败的原始报文写应用私有缓存目录（可能含凭据，不写公共存储）
                val logFile = java.io.File(context.cacheDir, "nga_raw.log")
                val sink: (String) -> Unit = { text ->
                    try {
                        logFile.appendText(text + "\n")
                    } catch (_: Exception) {
                    }
                }
                sink
            } else {
                null
            }
        return NgaApiClient(
            hostManager,
            sessionManager,
            SystemTimeSource,
            headers,
            ok,
            debugLog = BuildConfig.DEBUG,
            rawLogSink = rawSink,
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SessionBindingModule {
    @Binds
    @Singleton
    abstract fun bindSessionProvider(sessionManager: SessionManager): SessionProvider
}
