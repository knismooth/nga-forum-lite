package com.nga.forumlite

import com.nga.forumlite.core.common.di.ApplicationScope
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

/** 应用级协程作用域（轮询器等长生命周期组件用） */

@Module
@InstallIn(SingletonComponent::class)
object DiModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(
            SupervisorJob() +
                Dispatchers.Default +
                CoroutineExceptionHandler { _, e ->
                    // 后台工作异常兜底：记录但不杀进程（轮询等失败不得导致闪退）
                    android.util.Log.e("ForumLite", "background crash", e)
                },
        )
}
