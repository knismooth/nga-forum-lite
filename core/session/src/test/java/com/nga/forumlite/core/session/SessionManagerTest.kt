package com.nga.forumlite.core.session

import com.nga.forumlite.core.database.dao.AccountDao
import com.nga.forumlite.core.database.entity.AccountEntity
import com.nga.forumlite.core.model.LoginDataBean
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验收：状态机单测——登录/失效/切换/登出全路径；code=12 自动 Expired（架构说明）。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionManagerTest {
    private class FakeAccountDao : AccountDao {
        val store = mutableMapOf<String, AccountEntity>()

        override fun all(): Flow<List<AccountEntity>> = MutableStateFlow(store.values.sortedByDescending { it.lastLogin })

        override fun active(): Flow<AccountEntity?> = MutableStateFlow(store.values.firstOrNull { it.isActive })

        override suspend fun byUid(uid: String): AccountEntity? = store[uid]

        override suspend fun upsert(account: AccountEntity) {
            store[account.uid] = account
        }

        override suspend fun setActive(uid: String) {
            store.keys.forEach { key ->
                store[key] = store[key]!!.copy(isActive = key == uid)
            }
        }

        override suspend fun delete(uid: String) {
            store.remove(uid)
        }
    }

    private class FakeActiveUidStore : ActiveUidStore {
        var uid = ""
        private val flow = MutableStateFlow("")
        override val activeUid: Flow<String> = flow

        override suspend fun set(uid: String) {
            this.uid = uid
            flow.value = uid
        }

        override suspend fun clear() {
            uid = ""
            flow.value = ""
        }
    }

    private class FakeTokenCipher : TokenCipher {
        override fun encrypt(plain: String): String = "enc:$plain"

        override fun decrypt(encrypted: String): String = encrypted.removePrefix("enc:")
    }

    /** 消息镜像 DAO 空实现（切号清空逻辑无状态即可） */
    @Suppress("EmptyFunctionBlock")
    private object FakeDialogueCacheDao : com.nga.forumlite.core.database.dao.DialogueCacheDao {
        override fun all() = kotlinx.coroutines.flow.flowOf(emptyList<com.nga.forumlite.core.database.entity.DialogueCacheEntity>())

        override fun unreadTotal() = kotlinx.coroutines.flow.flowOf(0)

        override suspend fun upsertAll(items: List<com.nga.forumlite.core.database.entity.DialogueCacheEntity>) {}

        override suspend fun delete(did: Long) {}

        override suspend fun deleteExcept(dids: List<Long>) {}

        override suspend fun markDialogueRead(did: Long) {}

        override suspend fun clear() {}

        override suspend fun syncDialogueUnread() {}
    }

    @Suppress("EmptyFunctionBlock")
    private object FakeNotificationCacheDao : com.nga.forumlite.core.database.dao.NotificationCacheDao {
        override fun all() = kotlinx.coroutines.flow.flowOf(emptyList<com.nga.forumlite.core.database.entity.NotificationCacheEntity>())

        override fun unreadCount() = kotlinx.coroutines.flow.flowOf(0)

        override suspend fun upsertAll(items: List<com.nga.forumlite.core.database.entity.NotificationCacheEntity>) {}

        override suspend fun markAllRead() {}

        override suspend fun delete(key: String) {}

        override suspend fun latestTs(): Long? = null

        override suspend fun markReadByAboutId(aboutId: String) {}

        override suspend fun markRead(key: String) {}

        override suspend fun clear() {}
    }

    private fun newManager(): Triple<SessionManager, FakeAccountDao, FakeActiveUidStore> {
        val dao = FakeAccountDao()
        val store = FakeActiveUidStore()
        return Triple(SessionManager(dao, store, FakeTokenCipher(), FakeDialogueCacheDao, FakeNotificationCacheDao), dao, store)
    }

    private fun loginBean() = LoginDataBean(uid = "100", token = "tok-100", username = "测试用户")

    @Test
    fun `登录全路径 - LoggedOut 到 LoggingIn 到 LoggedIn`() =
        runTest {
            val (manager, dao, store) = newManager()
            assertEquals(SessionState.LoggedOut, manager.state.value)

            manager.beginLogin(LoginChannel.NATIVE)
            assertEquals(SessionState.LoggingIn(LoginChannel.NATIVE), manager.state.value)

            manager.loginSuccess(loginBean(), LoginChannel.NATIVE)
            val state = manager.state.value
            assertTrue(state is SessionState.LoggedIn)
            assertEquals("100", (state as SessionState.LoggedIn).account.uid)
            assertEquals("100", manager.uid())
            assertEquals("tok-100", manager.token())
            assertEquals("100", dao.store["100"]!!.uid)
            assertTrue(dao.store["100"]!!.isActive)
            assertEquals("token 加密存储", "enc:tok-100", dao.store["100"]!!.tokenEncrypted)
            assertEquals("100", store.uid)
        }

    @Test
    fun `登录失败 - 回 LoggedOut 并广播错误`() =
        runTest {
            val (manager, _, _) = newManager()
            manager.beginLogin(LoginChannel.WEBVIEW)
            manager.loginFailed(6, "验证码错误")
            assertEquals(SessionState.LoggedOut, manager.state.value)
            val error = manager.errors.first()
            assertEquals(6, error.code)
        }

    @Test
    fun `code=12 - 自动 Expired - 保留账号仅清 active`() =
        runTest {
            val (manager, dao, store) = newManager()
            manager.loginSuccess(loginBean(), LoginChannel.WEBVIEW)

            manager.onTokenRejected()
            assertEquals(SessionState.Expired, manager.state.value)
            assertEquals("", manager.uid())
            assertEquals("", manager.token())
            assertTrue("账号记录保留", dao.store.containsKey("100"))
            assertFalse(dao.store["100"]!!.isActive)
            assertEquals("", store.uid)
        }

    @Test
    fun `Expired 后可重新登录`() =
        runTest {
            val (manager, _, _) = newManager()
            manager.loginSuccess(loginBean(), LoginChannel.WEBVIEW)
            manager.onTokenRejected()
            manager.loginSuccess(loginBean(), LoginChannel.NATIVE)
            assertTrue(manager.state.value is SessionState.LoggedIn)
        }

    @Test
    fun `切换账号 - 数据隔离正确`() =
        runTest {
            val (manager, dao, _) = newManager()
            manager.loginSuccess(loginBean(), LoginChannel.WEBVIEW)
            val second = LoginDataBean(uid = "200", token = "tok-200", username = "二号")
            manager.switchAccount(second)
            assertEquals("200", manager.uid())
            assertEquals("tok-200", manager.token())
            assertFalse(dao.store["100"]!!.isActive)
            assertTrue(dao.store["200"]!!.isActive)
        }

    @Test
    fun `登出 - 清账号与激活态`() =
        runTest {
            val (manager, dao, store) = newManager()
            manager.loginSuccess(loginBean(), LoginChannel.WEBVIEW)
            manager.logout()
            assertEquals(SessionState.LoggedOut, manager.state.value)
            assertTrue("本地账号记录清理", dao.store.isEmpty())
            assertEquals("", store.uid)
        }

    @Test
    fun `登出保留账号 - removeLocal=false 仅清激活`() =
        runTest {
            val (manager, dao, _) = newManager()
            manager.loginSuccess(loginBean(), LoginChannel.WEBVIEW)
            manager.logout(removeLocal = false)
            assertEquals(SessionState.LoggedOut, manager.state.value)
            assertTrue("账号保留供下次切换", dao.store.containsKey("100"))
            assertFalse(dao.store["100"]!!.isActive)
        }

    @Test
    fun `启动恢复 - 有 activeUid 与账号则 LoggedIn（杀进程重启在线）`() =
        runTest {
            val dao = FakeAccountDao()
            val store = FakeActiveUidStore()
            dao.upsert(AccountEntity(uid = "100", tokenEncrypted = "enc:tok-100", username = "测试用户", isActive = true))
            store.set("100")
            val manager = SessionManager(dao, store, FakeTokenCipher(), FakeDialogueCacheDao, FakeNotificationCacheDao)
            manager.restore()
            advanceUntilIdle()
            assertTrue(manager.state.value is SessionState.LoggedIn)
            assertEquals("重启后 token 解密恢复", "tok-100", manager.token())
        }

    @Test
    fun `启动恢复 - 无 activeUid 则 LoggedOut`() =
        runTest {
            val (manager, _, _) = newManager()
            manager.restore()
            advanceUntilIdle()
            assertEquals(SessionState.LoggedOut, manager.state.value)
        }
}
