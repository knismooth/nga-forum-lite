package com.nga.forumlite

import com.nga.forumlite.core.database.dao.FavoritesCacheDao
import com.nga.forumlite.core.database.dao.ForumCacheDao
import com.nga.forumlite.core.database.dao.SubjectCacheDao
import com.nga.forumlite.core.database.dao.TopicCacheDao
import com.nga.forumlite.core.session.SessionManager
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 启动初始化（架构说明 流程：进 App 恢复会话 → 拉版块树/会话/版本检查）。
 * SessionManager.restore 在启动时执行——杀进程重启仍在线（启动验收）。
 * 过期缓存清理（TTL 30 分钟，启动时 purge 过期首页缓存）。
 */
@Singleton
class AppInitializer
    @Inject
    constructor(
        private val sessionManager: SessionManager,
        private val forumCacheDao: ForumCacheDao,
        private val topicCacheDao: TopicCacheDao,
        private val subjectCacheDao: SubjectCacheDao,
        private val favoritesCacheDao: FavoritesCacheDao,
    ) {
        private val scope =
            CoroutineScope(
                SupervisorJob() +
                    Dispatchers.Default +
                    CoroutineExceptionHandler { _, e ->
                        android.util.Log.e("ForumLite", "init crash", e)
                    },
            )

        /** 由 NgaApplication.onCreate 调用 */
        fun initialize() {
            scope.launch {
                sessionManager.restore()
                purgeExpiredCaches()
            }
        }

        private suspend fun purgeExpiredCaches() {
            // 开发期：旧版本写入的缓存 JSON 与当前 DTO 不兼容（
            // "Expected start of object but had [" 解析错误），启动时全量清空缓存表。
            // 缓存均可再生，清空只损失离线能力；后续加缓存版本号后改回 TTL 修剪。
            forumCacheDao.clear()
            topicCacheDao.purge(0)
            subjectCacheDao.purge(0)
            favoritesCacheDao.purge(0)
        }
    }
