package com.nga.forumlite.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nga.forumlite.core.database.entity.AccountEntity
import com.nga.forumlite.core.database.entity.BlockWordEntity
import com.nga.forumlite.core.database.entity.DialogueCacheEntity
import com.nga.forumlite.core.database.entity.DraftEntity
import com.nga.forumlite.core.database.entity.FavoritesCacheEntity
import com.nga.forumlite.core.database.entity.ForumCacheEntity
import com.nga.forumlite.core.database.entity.HistoryEntity
import com.nga.forumlite.core.database.entity.NotificationCacheEntity
import com.nga.forumlite.core.database.entity.ReadPositionEntity
import com.nga.forumlite.core.database.entity.SearchHistoryEntity
import com.nga.forumlite.core.database.entity.SubjectCacheEntity
import com.nga.forumlite.core.database.entity.TopicCacheEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY lastLogin DESC")
    fun all(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE isActive = 1 LIMIT 1")
    fun active(): Flow<AccountEntity?>

    @Query("SELECT * FROM accounts WHERE uid = :uid")
    suspend fun byUid(uid: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: AccountEntity)

    @Query("UPDATE accounts SET isActive = CASE WHEN uid = :uid THEN 1 ELSE 0 END")
    suspend fun setActive(uid: String)

    @Query("DELETE FROM accounts WHERE uid = :uid")
    suspend fun delete(uid: String)
}

@Dao
interface ForumCacheDao {
    @Query("SELECT * FROM forum_cache WHERE fid = :fid")
    suspend fun get(fid: String): ForumCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ForumCacheEntity)

    @Query("DELETE FROM forum_cache")
    suspend fun clear()
}

@Dao
interface TopicCacheDao {
    @Query("SELECT * FROM topic_cache WHERE tid = :tid")
    suspend fun get(tid: Long): TopicCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TopicCacheEntity)

    @Query("DELETE FROM topic_cache WHERE cachedAt < :before")
    suspend fun purge(before: Long)
}

@Dao
interface SubjectCacheDao {
    @Query("SELECT * FROM subject_cache WHERE cacheKey = :key")
    suspend fun get(key: String): SubjectCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SubjectCacheEntity)

    @Query("DELETE FROM subject_cache WHERE cachedAt < :before")
    suspend fun purge(before: Long)
}

@Dao
interface NotificationCacheDao {
    @Query("SELECT * FROM notification_cache ORDER BY ts DESC")
    fun all(): Flow<List<NotificationCacheEntity>>

    @Query("SELECT COUNT(*) FROM notification_cache WHERE read = 0")
    fun unreadCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<NotificationCacheEntity>)

    @Query("UPDATE notification_cache SET read = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM notification_cache WHERE notify_key = :key")
    suspend fun delete(key: String)

    @Query("SELECT MAX(ts) FROM notification_cache")
    suspend fun latestTs(): Long?

    /** 私信类通知（type 10/11，about_id=会话 did）标记已读（进会话联动） */
    @Query("UPDATE notification_cache SET read = 1 WHERE about_id = :aboutId AND type IN ('10','11')")
    suspend fun markReadByAboutId(aboutId: String)

    /** 单条通知标记已读（通知中心点击，本地态） */
    @Query("UPDATE notification_cache SET read = 1 WHERE notify_key = :key")
    suspend fun markRead(key: String)

    /** 清空镜像（切号时按账号隔离，SessionManager.switchAccount 调用） */
    @Query("DELETE FROM notification_cache")
    suspend fun clear()
}

@Dao
interface DialogueCacheDao {
    @Query("SELECT * FROM dialogue_cache ORDER BY ts DESC")
    fun all(): Flow<List<DialogueCacheEntity>>

    @Query("SELECT COALESCE(SUM(unread), 0) FROM dialogue_cache")
    fun unreadTotal(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DialogueCacheEntity>)

    @Query("DELETE FROM dialogue_cache WHERE did = :did")
    suspend fun delete(did: Long)

    /** 与服务端列表对账：删除服务端已不存在的会话（对方删除私信后 code=23 的根源；仅在 nextPage=false 全量时调用） */
    @Query("DELETE FROM dialogue_cache WHERE did NOT IN (:dids)")
    suspend fun deleteExcept(dids: List<Long>)

    @Query("UPDATE dialogue_cache SET unread = 0 WHERE did = :did")
    suspend fun markDialogueRead(did: Long)

    /** 清空镜像（切号时按账号隔离，SessionManager.switchAccount 调用） */
    @Query("DELETE FROM dialogue_cache")
    suspend fun clear()

    /** 会话未读态与通知镜像同步：有未读私信类通知（type 10/11）的会话标记未读，否则清零（未读信号源为私信 msg 通知） */
    @Query(
        "UPDATE dialogue_cache SET unread = CASE WHEN did IN (" +
            "SELECT DISTINCT CAST(about_id AS INTEGER) FROM notification_cache " +
            "WHERE read = 0 AND type IN ('10','11') AND about_id <> ''" +
            ") THEN 1 ELSE 0 END",
    )
    suspend fun syncDialogueUnread()
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY ts DESC LIMIT :limit")
    fun recent(limit: Int = 200): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: HistoryEntity)

    @Query("DELETE FROM history WHERE type = :type AND refId = :refId")
    suspend fun delete(
        type: String,
        refId: String,
    )

    @Query("DELETE FROM history")
    suspend fun clear()

    /** LRU 200：保留最新 200 条 */
    @Query(
        "DELETE FROM history WHERE id NOT IN " +
            "(SELECT id FROM history ORDER BY ts DESC LIMIT 200)",
    )
    suspend fun trimToLimit()
}

@Dao
interface DraftDao {
    @Query("SELECT * FROM draft ORDER BY ts DESC")
    fun all(): Flow<List<DraftEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DraftEntity): Long

    @Query("DELETE FROM draft WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM draft")
    suspend fun clear()
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY count DESC, ts DESC LIMIT :limit")
    fun recent(limit: Int = 50): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SearchHistoryEntity)

    @Query("UPDATE search_history SET count = count + 1, ts = :ts WHERE keyword = :keyword")
    suspend fun bump(
        keyword: String,
        ts: Long,
    )

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Dao
interface BlockWordDao {
    @Query("SELECT word FROM block_words")
    fun all(): Flow<List<String>>

    @Query("SELECT word FROM block_words")
    suspend fun allSnapshot(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(words: List<BlockWordEntity>)

    @Query("DELETE FROM block_words WHERE word NOT IN (:keep)")
    suspend fun deleteExcept(keep: List<String>)

    @Query("DELETE FROM block_words")
    suspend fun clear()
}

@Dao
interface ReadPositionDao {
    @Query("SELECT * FROM read_positions WHERE tid = :tid")
    suspend fun get(tid: Long): ReadPositionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ReadPositionEntity)
}

@Dao
interface FavoritesCacheDao {
    @Query("SELECT * FROM favorites_cache WHERE cacheKey = :key")
    suspend fun get(key: String): FavoritesCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoritesCacheEntity)

    @Query("DELETE FROM favorites_cache WHERE cachedAt < :before")
    suspend fun purge(before: Long)
}
