package com.nga.forumlite.core.session

import com.nga.forumlite.core.database.dao.AccountDao
import com.nga.forumlite.core.database.entity.AccountEntity
import com.nga.forumlite.core.model.LoginDataBean
import com.nga.forumlite.core.network.SessionProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * 会话状态机（架构说明）。
 *
 * 行为约定：
 * - 登录成功后 upsert Account（token 经 TokenCipher 加密）+ 置为激活 → LoggedIn，广播 SessionChanged（Flow 驱动 UI 全局刷新）；
 * - code=12 时自动 Expired：保留账号列表，仅清除 active 态；
 * - 切换账号：iflogin 成功 → 更新激活 uid → LoggedIn；
 * - 登出：清激活态与账号记录（本地），或仅清激活态。
 */
class SessionManager(
    private val accountDao: AccountDao,
    private val activeUidStore: ActiveUidStore,
    private val tokenCipher: TokenCipher,
    private val dialogueCacheDao: com.nga.forumlite.core.database.dao.DialogueCacheDao,
    private val notificationCacheDao: com.nga.forumlite.core.database.dao.NotificationCacheDao,
) : SessionProvider {
    private val stateFlow = MutableStateFlow<SessionState>(SessionState.LoggedOut)
    val state: StateFlow<SessionState> = stateFlow

    /** 登录失败等瞬态事件（replay=1：登录页后订阅也能收到最近一次失败） */
    private val _errors = MutableSharedFlow<LoginError>(replay = 1)
    val errors = _errors.asSharedFlow()

    /** 会话变更广播（登录/登出/切换，架构说明 SessionChanged） */
    private val _sessionEvents = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 4)
    val sessionEvents = _sessionEvents.asSharedFlow()

    private var currentToken: String = ""

    /** 启动恢复：读取 activeUid → 有则 LoggedIn（token 有效性由服务端 code=12 兜底校验） */
    suspend fun restore() {
        val uid = activeUidStore.activeUid.first()
        if (uid.isBlank()) {
            stateFlow.value = SessionState.LoggedOut
            return
        }
        val account = accountDao.byUid(uid)
        if (account == null) {
            activeUidStore.clear()
            stateFlow.value = SessionState.LoggedOut
            return
        }
        currentToken = runCatching { tokenCipher.decrypt(account.tokenEncrypted) }.getOrDefault("")
        stateFlow.value = SessionState.LoggedIn(account.toInfo())
    }

    fun beginLogin(channel: LoginChannel) {
        stateFlow.value = SessionState.LoggingIn(channel)
    }

    /** 登录成功（LoginDataBean 由邮箱登录/iflogin/WebView Cookie 换取） */
    suspend fun loginSuccess(
        data: LoginDataBean,
        channel: LoginChannel,
    ) {
        // 账号变化时清空消息镜像（镜像不含 uid 维度；WebView 登录/切号统一走此处理，
        // 反馈多账号消息内容混合。登出后（prevUid 为空）再登录新账号同样要清——
        // 此时镜像归属未知，清空无害）
        val prevUid = uid()
        if (prevUid != data.uid) {
            dialogueCacheDao.clear()
            notificationCacheDao.clear()
        }
        currentToken = data.token
        accountDao.upsert(
            AccountEntity(
                uid = data.uid,
                tokenEncrypted = tokenCipher.encrypt(data.token),
                email = data.email,
                username = data.username,
                avatar = data.avatar,
                lastLogin = System.currentTimeMillis(),
                isActive = true,
            ),
        )
        accountDao.setActive(data.uid)
        activeUidStore.set(data.uid)
        stateFlow.value =
            SessionState.LoggedIn(
                AccountInfo(data.uid, data.username, data.avatar, data.email),
            )
        _sessionEvents.emit(SessionEvent.LoggedIn(data.uid, channel))
    }

    /** 登录失败：回到 LoggedOut 并广播错误 */
    suspend fun loginFailed(
        code: Int,
        msg: String,
    ) {
        stateFlow.value = SessionState.LoggedOut
        _errors.emit(LoginError(code, msg))
    }

    /** code=12 自动 Expired：保留账号列表，仅清除 active 态 */
    suspend fun onTokenRejected() {
        if (stateFlow.value !is SessionState.LoggedIn) return
        accountDao.setActive("")
        activeUidStore.clear()
        currentToken = ""
        stateFlow.value = SessionState.Expired
        _sessionEvents.emit(SessionEvent.Expired)
    }

    /** 切换账号（iflogin 成功后调用） */
    suspend fun switchAccount(data: LoginDataBean) {
        // 消息镜像清空统一由 loginSuccess 的账号变化检测处理
        loginSuccess(data, LoginChannel.QUICK_SWITCH)
    }

    /** 登出（架构说明：login/logout + 本地清理；removeLocal=true 时删除本地账号记录） */
    suspend fun logout(removeLocal: Boolean = true) {
        val uid = (stateFlow.value as? SessionState.LoggedIn)?.account?.uid
        if (uid != null && removeLocal) {
            accountDao.delete(uid)
        } else if (uid != null) {
            accountDao.setActive("")
        }
        activeUidStore.clear()
        currentToken = ""
        stateFlow.value = SessionState.LoggedOut
        _sessionEvents.emit(SessionEvent.LoggedOut)
    }

    /** 全部设备登出（WebView account.html?logout 完成后调用本地清理） */
    suspend fun logoutAllDevices() = logout(removeLocal = true)

    // ---- SessionProvider（core/network 桥接） ----
    override fun uid(): String = (stateFlow.value as? SessionState.LoggedIn)?.account?.uid ?: ""

    override fun token(): String = currentToken

    /** 多账号切换用：取指定账号的解密 token（未命中返回 null） */
    suspend fun tokenFor(uid: String): String? =
        accountDao.byUid(uid)?.let { runCatching { tokenCipher.decrypt(it.tokenEncrypted) }.getOrNull() }

    /** 账号列表（多账号管理 UI） */
    fun accounts(): kotlinx.coroutines.flow.Flow<List<AccountInfo>> = accountDao.all().map { list -> list.map { it.toInfo() } }

    /** 历史存量数据兜底：WebView 桥曾以 \uXXXX 转义形态存库（已修复写入侧），读取时解码 */
    private fun AccountEntity.toInfo() =
        AccountInfo(
            uid,
            username.unescapeUnicode(),
            avatar.unescapeUnicode(),
            email,
        )

    private fun String.unescapeUnicode(): String =
        if (contains("\\u")) {
            Regex("""\\u([0-9a-fA-F]{4})""").replace(this) { m ->
                m.groupValues[1]
                    .toInt(16)
                    .toChar()
                    .toString()
            }
        } else {
            this
        }
}

/** 会话事件（全局刷新驱动） */
sealed interface SessionEvent {
    data class LoggedIn(
        val uid: String,
        val channel: LoginChannel,
    ) : SessionEvent

    data object Expired : SessionEvent

    data object LoggedOut : SessionEvent
}
