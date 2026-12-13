package com.nga.forumlite.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nga.forumlite.core.database.entity.HistoryEntity
import com.nga.forumlite.core.database.entity.NotificationCacheEntity
import com.nga.forumlite.core.database.entity.TopicCacheEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 验收：建表完整性 + 缓存 TTL 生效 + LRU 修剪 + 通知 upsert。
 * （迁移测试：version=1 初版无迁移路径；后续版本变更时在此追加 MigrationTest 并用 exportSchema 校验。）
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class NgaDatabaseTest {
    private lateinit var db: NgaDatabase
    private val policy = CachePolicy()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, NgaDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `全部 DAO 可用（十二张表建成）`() {
        assertNotNull(db.accountDao())
        assertNotNull(db.forumCacheDao())
        assertNotNull(db.topicCacheDao())
        assertNotNull(db.subjectCacheDao())
        assertNotNull(db.notificationCacheDao())
        assertNotNull(db.dialogueCacheDao())
        assertNotNull(db.historyDao())
        assertNotNull(db.draftDao())
        assertNotNull(db.searchHistoryDao())
        assertNotNull(db.blockWordDao())
        assertNotNull(db.readPositionDao())
        assertNotNull(db.favoritesCacheDao())
    }

    @Test
    fun `缓存 TTL - 30 分钟未过期 - 超时判定正确`() =
        runBlocking {
            val now = 1_752_600_000_000L
            db.topicCacheDao().upsert(TopicCacheEntity(tid = 1, json = "{}", cachedAt = now))
            val cached = db.topicCacheDao().get(1)!!
            assertFalse(policy.isExpired(cached.cachedAt, now + 29 * 60 * 1000))
            assertTrue(policy.isExpired(cached.cachedAt, now + 31 * 60 * 1000))
        }

    @Test
    fun `通知镜像 upsert 与未读计数`() =
        runBlocking {
            db.notificationCacheDao().upsertAll(
                listOf(
                    NotificationCacheEntity(key = "1::100", id = 1, type = "1", title = "t1", ts = 100),
                    NotificationCacheEntity(key = "10::200", id = 2, type = "10", title = "t2", ts = 200),
                ),
            )
            assertEquals(2, db.notificationCacheDao().unreadCount().first())
            db.notificationCacheDao().markAllRead()
            assertEquals(0, db.notificationCacheDao().unreadCount().first())
        }

    @Test
    fun `浏览历史 LRU 200 修剪`() =
        runBlocking {
            val dao = db.historyDao()
            (1..210).forEach { i ->
                dao.upsert(HistoryEntity(type = "topic", refId = i.toString(), title = "t$i", ts = i.toLong()))
            }
            dao.trimToLimit()
            val list = dao.recent(limit = 300)
            assertEquals(200, list.first().size)
            assertEquals("保留最新", "210", list.first().first().refId)
        }

    @Test
    fun `多账号 - 激活切换唯一`() =
        runBlocking {
            val dao = db.accountDao()
            dao.upsert(
                com.nga.forumlite.core.database.entity
                    .AccountEntity(uid = "1", tokenEncrypted = "a", isActive = true),
            )
            dao.upsert(
                com.nga.forumlite.core.database.entity
                    .AccountEntity(uid = "2", tokenEncrypted = "b"),
            )
            dao.setActive("2")
            assertEquals("2", dao.active().first()?.uid)
            assertEquals(2, dao.all().first().size)
        }
}
