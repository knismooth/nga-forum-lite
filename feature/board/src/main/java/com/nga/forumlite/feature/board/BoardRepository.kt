package com.nga.forumlite.feature.board

import com.nga.forumlite.core.database.CachePolicy
import com.nga.forumlite.core.database.dao.ForumCacheDao
import com.nga.forumlite.core.database.entity.ForumCacheEntity
import com.nga.forumlite.core.model.BoardTreeResponse
import com.nga.forumlite.core.model.Category
import com.nga.forumlite.core.model.NgaJson
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.spec.SpecRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 版块数据仓库：B1 版块树缓存优先（forum_cache，TTL 30 分钟）+ F4 收藏星标。
 * 离线可用：缓存过期但网络失败时回退缓存（架构说明 离线策略）。
 * B1 结构：result=分类数组 + 顶层 forum_recommend 推荐分类。
 */
interface BoardRepository {
    fun boardTree(): Flow<BoardTree>
}

data class BoardTree(
    val categories: List<Category>,
    val fromCache: Boolean = false,
)

@Singleton
class DefaultBoardRepository
    @Inject
    constructor(
        private val api: NgaApiClient,
        private val forumCacheDao: ForumCacheDao,
        private val cachePolicy: CachePolicy,
    ) : BoardRepository {
        override fun boardTree(): Flow<BoardTree> =
            flow {
                // 缓存优先
                val cached = forumCacheDao.get(CACHE_KEY)
                if (cached != null) {
                    val parsed =
                        runCatching {
                            NgaJson.decodeFromString(BoardTreeResponse.serializer(), cached.json).allCategories()
                        }.getOrNull()
                    if (parsed != null && !cachePolicy.isExpired(cached.cachedAt)) {
                        emit(BoardTree(parsed))
                        return@flow
                    }
                }
                // 网络
                try {
                    val full = api.executeFullJson(SpecRegistry.boardCategory())
                    val tree = NgaJson.decodeFromString(BoardTreeResponse.serializer(), full.toString())
                    forumCacheDao.upsert(
                        ForumCacheEntity(
                            fid = CACHE_KEY,
                            json = NgaJson.encodeToString(BoardTreeResponse.serializer(), tree),
                            cachedAt = System.currentTimeMillis(),
                        ),
                    )
                    emit(BoardTree(tree.allCategories()))
                } catch (e: NgaApiException) {
                    // 网络失败回退缓存（离线可看）
                    val stale =
                        cached?.let {
                            runCatching {
                                NgaJson.decodeFromString(BoardTreeResponse.serializer(), it.json).allCategories()
                            }.getOrNull()
                        }
                    if (stale != null) {
                        emit(BoardTree(stale, fromCache = true))
                    } else {
                        throw e
                    }
                }
            }

        companion object {
            const val CACHE_KEY = "category"
        }
    }
