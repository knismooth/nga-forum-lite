package com.nga.forumlite

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File

/**
 * 图片加载策略（图片磁盘缓存上限 + 接口参考 图片服务要求 Referer）：
 * NGA 图片域（img.nga.178.com/attachhost 等）请求必须携带 https://bbs.ngabbs.com/ Referer，否则被拒。
 * 磁盘缓存上限 100MB（验收项）。Coil 3.0.4 无 ImageLoaderFactory 接口，用 SingletonImageLoader 装配
 * （NgaApplication.onCreate 调用 init）。
 */
object NgaImageLoader {
    const val MAX_DISK_CACHE_BYTES = 100L * 1024 * 1024 // 100MB

    fun init(context: Context) {
        val appContext = context.applicationContext
        SingletonImageLoader.setSafe { build(appContext) }
    }

    private fun build(context: Context): ImageLoader {
        val okHttp =
            OkHttpClient
                .Builder()
                .addInterceptor(ImageRefererInterceptor)
                .cache(Cache(File(context.cacheDir, "image_cache"), MAX_DISK_CACHE_BYTES))
                .build()
        // 磁盘缓存上限由 OkHttp Cache 承担（100MB）；Coil 自身不再叠加 diskCache
        return ImageLoader
            .Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { okHttp }))
            }.build()
    }

    private object ImageRefererInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
            val host = chain.request().url.host
            val isNgaImageHost =
                host.contains("nga.178.com") ||
                    host.contains("ngabbs.com") ||
                    host.contains("nga.cn") ||
                    host.contains("ngacn.cc") ||
                    host.contains("bigccq.cn")
            val request =
                if (isNgaImageHost) {
                    chain
                        .request()
                        .newBuilder()
                        .header("Referer", "https://bbs.ngabbs.com/")
                        .build()
                } else {
                    chain.request()
                }
            return chain.proceed(request)
        }
    }
}
