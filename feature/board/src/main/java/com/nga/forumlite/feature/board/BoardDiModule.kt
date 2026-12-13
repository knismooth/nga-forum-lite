package com.nga.forumlite.feature.board

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BoardDiModule {
    @Binds
    @Singleton
    abstract fun bindBoardRepository(impl: DefaultBoardRepository): BoardRepository
}
