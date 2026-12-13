package com.nga.forumlite.feature.post

import com.nga.forumlite.core.database.dao.ReadPositionDao
import com.nga.forumlite.core.database.dao.TopicCacheDao
import com.nga.forumlite.core.database.entity.ReadPositionEntity
import com.nga.forumlite.core.database.entity.TopicCacheEntity
import com.nga.forumlite.core.model.NgaJson
import com.nga.forumlite.core.model.Post
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.PagedResult
import com.nga.forumlite.core.network.spec.SpecRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.serializer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 帖子数据仓库：楼层流（分页/pid 定位/opt 过滤）+ 首页进 topic_cache（离线可看首页）
 * + read_positions 阅读进度（"上次看到第 N 楼"）。
 */
interface PostRepository {
    fun postList(
        tid: Long,
        page: Int,
        pid: Long = 0,
        opt: String = "",
        uid: String = "",
        bypassCache: Boolean = false,
    ): Flow<PostPage>

    suspend fun saveReadPosition(
        tid: Long,
        pid: Long,
    )

    suspend fun readPosition(tid: Long): Long?
}

@kotlinx.serialization.Serializable
data class PostPage(
    val posts: List<Post>,
    val fromCache: Boolean = false,
    /** 顶层分页元数据（楼层响应顶层含 totalPage/currentPage/perPage；倒序浏览起点） */
    val totalPage: Int? = null,
    /** 楼主 uid（响应顶层 tauthorid；只看楼主过滤参数） */
    val authorId: String = "",
    /** 主题标题（响应顶层 tsubject；浏览历史标题数据源） */
    val subject: String = "",
)

@Singleton
class DefaultPostRepository
    @Inject
    constructor(
        private val api: NgaApiClient,
        private val topicCacheDao: TopicCacheDao,
        private val readPositionDao: ReadPositionDao,
    ) : PostRepository {
        override fun postList(
            tid: Long,
            page: Int,
            pid: Long,
            opt: String,
            uid: String,
            bypassCache: Boolean,
        ): Flow<PostPage> =
            flow {
                // 用户决策：进入帖子不再显示缓存旧数据，直接重新拉取；
                // 缓存仅保留为网络失败时的离线兜底（"离线可看首页"）。
                val firstPage = page == 1 && pid == 0L
                val unfiltered = opt.isBlank() && uid.isBlank()
                val cacheable = firstPage && unfiltered
                val cached =
                    if (cacheable) {
                        topicCacheDao.get(tid)
                    } else {
                        null
                    }
                try {
                    // executeFullJson：分页元数据（totalPage）与 tauthorid 在顶层（result 之外），executePaged 拿不到
                    val full = api.executeFullJson(SpecRegistry.postList(tid, page, pid, opt, uid))
                    val result = (full as? kotlinx.serialization.json.JsonObject)?.get("result") ?: full
                    val paged = PagedResult.read(result, Post.serializer())
                    val top = full as? kotlinx.serialization.json.JsonObject
                    val totalPage =
                        (top?.get("totalPage") as? kotlinx.serialization.json.JsonPrimitive)
                            ?.content
                            ?.toIntOrNull()
                    val authorId =
                        (top?.get("tauthorid") as? kotlinx.serialization.json.JsonPrimitive)
                            ?.content ?: ""
                    // 主题标题在响应顶层 tsubject（浏览历史标题数据源；帖子内 subject 字段为空）
                    val subject =
                        (top?.get("tsubject") as? kotlinx.serialization.json.JsonPrimitive)
                            ?.content ?: ""
                    if (cacheable) {
                        // 仅缓存未过滤首页（避免过滤结果覆盖正常缓存）；缓存 PostPage（含 subject，
                        // 缓存命中时历史标题/离线标题不再为空）
                        topicCacheDao.upsert(
                            TopicCacheEntity(
                                tid = tid,
                                json =
                                    NgaJson.encodeToString(
                                        PostPage.serializer(),
                                        PostPage(paged.items, subject = subject, authorId = authorId, totalPage = totalPage),
                                    ),
                                cachedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                    emit(PostPage(paged.items, totalPage = totalPage, authorId = authorId, subject = subject))
                } catch (e: NgaApiException) {
                    val stale = cached?.let { runCatching { parse(it.json) }.getOrNull() }
                    if (stale != null) {
                        emit(stale.copy(fromCache = true))
                    } else {
                        throw e
                    }
                }
            }

        override suspend fun saveReadPosition(
            tid: Long,
            pid: Long,
        ) {
            readPositionDao.upsert(ReadPositionEntity(tid = tid, pid = pid, ts = System.currentTimeMillis()))
        }

        override suspend fun readPosition(tid: Long): Long? = readPositionDao.get(tid)?.pid

        private fun parse(json: String): PostPage = NgaJson.decodeFromString(PostPage.serializer(), json)
    }
