package com.nga.forumlite.feature.topic

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class TopicDiModule {
    @Binds
    @Singleton
    abstract fun bindTopicRepository(impl: DefaultTopicRepository): TopicRepository
}
