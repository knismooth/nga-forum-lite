package com.nga.forumlite.feature.message.poller

import com.nga.forumlite.core.common.di.ApplicationScope
import com.nga.forumlite.core.database.dao.DialogueCacheDao
import com.nga.forumlite.core.database.dao.NotificationCacheDao
import com.nga.forumlite.core.database.entity.DialogueCacheEntity
import com.nga.forumlite.core.database.entity.NotificationCacheEntity
import com.nga.forumlite.core.model.NotificationListResult
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.spec.SpecRegistry
import com.nga.forumlite.core.session.SessionManager
import com.nga.forumlite.feature.message.fetchDialogues
import com.nga.forumlite.feature.message.toCacheEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** 轮询新内容事件（角标/横幅数据源；消息中心页内由 UI 判断不弹横幅，架构说明[4]） */
data class PollNews(
    val newDialogues: List<DialogueCacheEntity>,
    val newNotifications: List<NotificationCacheEntity>,
)

/**
 * 应用内轮询提醒（核心设计，架构说明 全规范）：
 * - 默认 60s 轮询（设置可调 30–300s）；随 App 进程生命周期（后台停止由 app 层生命周期驱动）；
 * - 每轮并发拉 message/list + notification/list（time_limit 增量）→ 本地镜像 diff → 新内容：
 * [1] 未读角标（StateFlow 供 Tab 订阅）[2] upsert 镜像 [3] 横幅事件（5s 消失由 UI 层处理）
 * [4] 若用户在消息中心页 → UI 层直接刷新列表不弹横幅；
 * - 退避 ×2 上限 10min；网络恢复（ConnectivityManager）重置；Wi-Fi 限定；夜间免打扰；
 * - 启动即同步一次；幂等去重（did/通知 id）。
 */
@Singleton
class NotificationPoller
    @Inject
    constructor(
        private val api: NgaApiClient,
        private val dialogueCacheDao: DialogueCacheDao,
        private val notificationCacheDao: NotificationCacheDao,
        private val sessionManager: SessionManager,
        @ApplicationScope private val scope: CoroutineScope,
        @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    ) {
        private val backoff = BackoffPolicy()
        private var settings = PollSettings()
        private var pollJob: Job? = null

        /**
         * 未读角标总数（99+ 封顶由 UI 层处理）。
         * 以本地镜像为准（非当批拉取）：私信未读由私信类通知（type 10/11）承载，
         * 其余通知未读同源——进会话/全部已读后立即清零，不随下一轮拉取复位。
         */
        val unreadTotal: StateFlow<Int> =
            notificationCacheDao
                .unreadCount()
                .stateIn(scope, SharingStarted.Eagerly, 0)

        /** 新内容横幅事件 */
        private val _news = MutableSharedFlow<PollNews>(extraBufferCapacity = 1)
        val news: SharedFlow<PollNews> = _news.asSharedFlow()

        /** 当前是否运行中 */
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        fun start(initialSettings: PollSettings = PollSettings()) {
            settings = initialSettings
            if (pollJob?.isActive == true) return
            _running.value = true
            println("NgaApi: Poller start (interval=${settings.clampedInterval()}ms, quiet=${settings.nightQuiet})")
            pollJob =
                scope.launch {
                    // 启动即同步（显示启动前的未读状态）；未登录跳过（接口需登录态）
                    if (loggedIn()) syncOnce()
                    while (isActive) {
                        delay(backoff.nextIntervalMillis().coerceAtLeast(settings.clampedInterval()))
                        val quiet = settings.isQuietTime(java.time.LocalTime.now())
                        if (loggedIn() && !quiet && wifiAllowed()) syncOnce()
                    }
                    println("NgaApi: Poller loop ended")
                }
        }

        fun stop() {
            pollJob?.cancel()
            pollJob = null
            _running.value = false
            println("NgaApi: Poller stop")
        }

        /** 网络恢复即重置退避（app 层 ConnectivityManager 回调调用） */
        fun onNetworkRestored() {
            backoff.reset()
        }

        fun updateSettings(newSettings: PollSettings) {
            settings = newSettings
        }

        /** 单轮同步：并发拉取 → 会话对账 → diff → 镜像 upsert → 角标/横幅；任何异常都不终止轮询循环 */
        private suspend fun syncOnce() =
            coroutineScope {
                try {
                    val dialoguesDeferred =
                        async {
                            val (list, hasMore) = fetchDialogues(api)
                            // 服务端列表对账：对方删除私信后服务端列表不再含该会话（详情 code=23 的根源），全量时清除镜像残留
                            if (!hasMore) dialogueCacheDao.deleteExcept(list.map { it.did })
                            list
                        }
                    val notificationsDeferred =
                        async {
                            api
                                .executeJson(
                                    SpecRegistry.notificationList(timeLimit = notificationCacheDao.latestTs()?.toString() ?: ""),
                                ).let { json ->
                                    com.nga.forumlite.core.model.NgaJson
                                        .decodeFromString(NotificationListResult.serializer(), json.toString())
                                        .all()
                                }
                        }

                    val prevDialogues = dialogueCacheDao.all().first()
                    val prevNotifications = notificationCacheDao.all().first()
                    // 服务器不返回 hasRead 字段：已读态为本地状态，upsert 时保留镜像中已有记录的已读标记
                    // （按合成键匹配——此前按服务器 id 匹配，私信通知 id 恒 0 导致新通知误继承旧已读态）
                    val prevReadByKey = prevNotifications.associate { it.key to it.read }
                    val dialogues = dialoguesDeferred.await().map { it.toCacheEntity() }
                    val notifications =
                        notificationsDeferred.await().map { n ->
                            val key = "${n.type}:${n.aboutId}:${n.time}"
                            n.toCacheEntity(prevReadByKey[key] ?: n.read)
                        }

                    val diff = NotificationDiff.diff(prevDialogues, prevNotifications, PollFetchResult(dialogues, notifications))

                    // [2] 镜像 upsert（幂等）→ 会话未读态与通知镜像联动（角标同源）
                    dialogueCacheDao.upsertAll(dialogues)
                    notificationCacheDao.upsertAll(notifications)
                    dialogueCacheDao.syncDialogueUnread()

                    // [3] 横幅（角标由 unreadTotal 镜像流驱动，见类 KDoc）
                    if (diff.newDialogues.isNotEmpty() || diff.newNotifications.isNotEmpty()) {
                        _news.tryEmit(PollNews(diff.newDialogues, diff.newNotifications))
                    }
                    backoff.onSuccess()
                } catch (e: NgaApiException) {
                    println("NgaApi: Poller sync api error: ${e.message}")
                    backoff.onFailure()
                } catch (e: Exception) {
                    // 兜底：任何解析/DB 异常都不能杀死轮询循环（曾出现轮询静默停止）
                    println("NgaApi: Poller sync exception: ${e.message}")
                    backoff.onFailure()
                }
            }

        /** 未登录时跳过轮询（私信/通知接口需登录态；登录后自然恢复） */
        private fun loggedIn(): Boolean = sessionManager.uid().isNotBlank()

        /** "仅 Wi-Fi 下轮询"判定（设置联动；开关未接入会在移动网络下继续轮询） */
        private fun wifiAllowed(): Boolean {
            if (!settings.wifiOnly) return true
            val cm =
                context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return true
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            return caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ?: false
        }
    }
