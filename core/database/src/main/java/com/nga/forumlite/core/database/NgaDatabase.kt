package com.nga.forumlite.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.nga.forumlite.core.database.dao.AccountDao
import com.nga.forumlite.core.database.dao.BlockWordDao
import com.nga.forumlite.core.database.dao.DialogueCacheDao
import com.nga.forumlite.core.database.dao.DraftDao
import com.nga.forumlite.core.database.dao.FavoritesCacheDao
import com.nga.forumlite.core.database.dao.ForumCacheDao
import com.nga.forumlite.core.database.dao.HistoryDao
import com.nga.forumlite.core.database.dao.NotificationCacheDao
import com.nga.forumlite.core.database.dao.ReadPositionDao
import com.nga.forumlite.core.database.dao.SearchHistoryDao
import com.nga.forumlite.core.database.dao.SubjectCacheDao
import com.nga.forumlite.core.database.dao.TopicCacheDao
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
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Room 数据库（架构说明 十二张表） */
@Database(
    entities = [
        AccountEntity::class,
        ForumCacheEntity::class,
        TopicCacheEntity::class,
        SubjectCacheEntity::class,
        NotificationCacheEntity::class,
        DialogueCacheEntity::class,
        HistoryEntity::class,
        DraftEntity::class,
        SearchHistoryEntity::class,
        BlockWordEntity::class,
        ReadPositionEntity::class,
        FavoritesCacheEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class NgaDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao

    abstract fun forumCacheDao(): ForumCacheDao

    abstract fun topicCacheDao(): TopicCacheDao

    abstract fun subjectCacheDao(): SubjectCacheDao

    abstract fun notificationCacheDao(): NotificationCacheDao

    abstract fun dialogueCacheDao(): DialogueCacheDao

    abstract fun historyDao(): HistoryDao

    abstract fun draftDao(): DraftDao

    abstract fun searchHistoryDao(): SearchHistoryDao

    abstract fun blockWordDao(): BlockWordDao

    abstract fun readPositionDao(): ReadPositionDao

    abstract fun favoritesCacheDao(): FavoritesCacheDao

    companion object {
        const val DB_NAME = "nga_forum_lite.db"
    }
}

/** v1→v2：notification_cache 增加 about_id 列（私信类通知→会话 did 映射；角标/已读联动） */
val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE notification_cache ADD COLUMN about_id TEXT NOT NULL DEFAULT ''")
        }
    }

/** v2→v3：通知主键改为合成键 notify_key（服务端私信类通知无 id 字段，见 NotificationCacheEntity） */
val MIGRATION_2_3 =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE notification_cache_new (" +
                    "notify_key TEXT NOT NULL PRIMARY KEY, " +
                    "id INTEGER NOT NULL, " +
                    "type TEXT NOT NULL, " +
                    "title TEXT NOT NULL, " +
                    "content TEXT NOT NULL, " +
                    "url TEXT NOT NULL, " +
                    "about_id TEXT NOT NULL, " +
                    "`read` INTEGER NOT NULL, " +
                    "ts INTEGER NOT NULL)",
            )
            db.execSQL(
                "INSERT OR REPLACE INTO notification_cache_new " +
                    "(notify_key, id, type, title, content, url, about_id, `read`, ts) " +
                    "SELECT type || ':' || about_id || ':' || CAST(ts AS TEXT), id, type, title, content, url, about_id, `read`, ts " +
                    "FROM notification_cache",
            )
            db.execSQL("DROP TABLE notification_cache")
            db.execSQL("ALTER TABLE notification_cache_new RENAME TO notification_cache")
        }
    }

/** v3→v4：notification_cache 增加 about_id2 列（回复类通知点击跳转的楼层 pid） */
val MIGRATION_3_4 =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE notification_cache ADD COLUMN about_id2 TEXT NOT NULL DEFAULT ''")
        }
    }

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): NgaDatabase =
        Room
            .databaseBuilder(context, NgaDatabase::class.java, NgaDatabase.DB_NAME)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()

    @Provides fun accountDao(db: NgaDatabase): AccountDao = db.accountDao()

    @Provides fun forumCacheDao(db: NgaDatabase): ForumCacheDao = db.forumCacheDao()

    @Provides fun topicCacheDao(db: NgaDatabase): TopicCacheDao = db.topicCacheDao()

    @Provides fun subjectCacheDao(db: NgaDatabase): SubjectCacheDao = db.subjectCacheDao()

    @Provides fun notificationCacheDao(db: NgaDatabase): NotificationCacheDao = db.notificationCacheDao()

    @Provides fun dialogueCacheDao(db: NgaDatabase): DialogueCacheDao = db.dialogueCacheDao()

    @Provides fun historyDao(db: NgaDatabase): HistoryDao = db.historyDao()

    @Provides fun draftDao(db: NgaDatabase): DraftDao = db.draftDao()

    @Provides fun searchHistoryDao(db: NgaDatabase): SearchHistoryDao = db.searchHistoryDao()

    @Provides fun blockWordDao(db: NgaDatabase): BlockWordDao = db.blockWordDao()

    @Provides fun readPositionDao(db: NgaDatabase): ReadPositionDao = db.readPositionDao()

    @Provides fun favoritesCacheDao(db: NgaDatabase): FavoritesCacheDao = db.favoritesCacheDao()

    /** 缓存统一策略（TTL 30 分钟，架构说明） */
    @Provides @Singleton
    fun cachePolicy(): CachePolicy = CachePolicy()
}
