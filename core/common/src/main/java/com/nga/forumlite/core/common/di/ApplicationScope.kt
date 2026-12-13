package com.nga.forumlite.core.common.di

import javax.inject.Qualifier

/** 应用级协程作用域限定符（app 提供，feature 注入——共享模块承载避免反向依赖） */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
