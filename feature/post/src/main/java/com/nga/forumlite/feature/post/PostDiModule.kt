package com.nga.forumlite.feature.post

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PostDiModule {
    @Binds
    @Singleton
    abstract fun bindPostRepository(impl: DefaultPostRepository): PostRepository
}
