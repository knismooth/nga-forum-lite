package com.nga.forumlite.feature.topic

import com.nga.forumlite.core.database.dao.SubjectCacheDao
import com.nga.forumlite.core.database.entity.SubjectCacheEntity
import com.nga.forumlite.core.model.NgaJson
import com.nga.forumlite.core.model.SubForum
import com.nga.forumlite.core.model.Subject
import com.nga.forumlite.core.model.TopicListInfo
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.spec.SpecRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/** B3 一次拉取的结果：主题流 + 子版面列表（subForum 与主题同响应，子版面 Tab 数据源） */
data class TopicListFetch(
    val subjects: List<Subject>,
    val subForums: List<SubForum>,
)

/**
 * 主题数据仓库：B3/B4 主题流（排序）+ B5 置顶 + B6 热帖；subject_cache 首页缓存（TTL 30 分钟）。
 * 分页：首页进 Room，非首页仅内存（架构说明）。
 */
interface TopicRepository {
    fun topicList(
        fid: String,
        stid: String,
        page: Int,
        orderBy: String?,
        bypassCache: Boolean = false,
    ): Flow<TopicListFetch>

    fun toppedTopics(
        fid: String,
        page: Int,
    ): Flow<List<Subject>>

    fun hotTopics(
        fid: String,
        days: Int,
        page: Int,
    ): Flow<List<Subject>>
}

@Singleton
class DefaultTopicRepository
    @Inject
    constructor(
        private val api: NgaApiClient,
        private val subjectCacheDao: SubjectCacheDao,
    ) : TopicRepository {
        override fun topicList(
            fid: String,
            stid: String,
            page: Int,
            orderBy: String?,
            bypassCache: Boolean,
        ): Flow<TopicListFetch> =
            flow {
                val cacheKey = keyOf(fid, stid, page, orderBy)
                // 用户决策：进入主题列表不再显示缓存旧数据，直接重新拉取；
                // 缓存仅保留为网络失败时的离线兜底（"离线可看首页"）
                val cached = if (page == 1) subjectCacheDao.get(cacheKey) else null
                try {
                    // B3 响应 result={attachPrefix,subForum,data:[Subject]}——executeJson 直接解 TopicListInfo
                    // （executePaged 会把 data 数组按 List<TopicListInfo> 解析导致每项 data 为空）
                    val json = api.executeJson(SpecRegistry.topicList(fid, stid, page, orderBy = orderBy))
                    val info =
                        try {
                            NgaJson.decodeFromString(TopicListInfo.serializer(), json.toString())
                        } catch (e: Exception) {
                            api.logRaw("=== B3 DECODE FAIL: ${e.message}\n$json")
                            throw e
                        }
                    if (page == 1) {
                        subjectCacheDao.upsert(
                            SubjectCacheEntity(
                                cacheKey = cacheKey,
                                json = NgaJson.encodeToString(TopicListInfo.serializer(), info),
                                cachedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                    emit(TopicListFetch(info.data, info.subForum))
                } catch (e: NgaApiException) {
                    val stale = cached?.let { runCatching { parse(it.json) }.getOrNull() }
                    if (stale != null) {
                        emit(stale)
                    } else {
                        throw e
                    }
                }
            }

        override fun toppedTopics(
            fid: String,
            page: Int,
        ): Flow<List<Subject>> =
            flow {
                val paged = api.executePaged(SpecRegistry.toppedTopics(fid, page), Subject.serializer())
                emit(paged.items)
            }

        override fun hotTopics(
            fid: String,
            days: Int,
            page: Int,
        ): Flow<List<Subject>> =
            flow {
                val paged = api.executePaged(SpecRegistry.hotTopics(fid, days, page), Subject.serializer())
                emit(paged.items)
            }

        private fun parse(json: String): TopicListFetch =
            NgaJson.decodeFromString(TopicListInfo.serializer(), json).let { TopicListFetch(it.data, it.subForum) }

        private fun keyOf(
            fid: String,
            stid: String,
            page: Int,
            orderBy: String?,
        ): String = "$fid:$stid:$page:${orderBy ?: "default"}"
    }
