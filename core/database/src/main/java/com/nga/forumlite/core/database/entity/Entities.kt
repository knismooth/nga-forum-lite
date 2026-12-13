package com.nga.forumlite.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 全部 Room 表（架构说明 十二张表）。
 * 第 12 张表 favorites_cache 对应收藏列表离线缓存（界面规范 未列，实施计划要求 12 张）。
 *
 * 多账号（token 由 core/session 用 Android Keystore 加密后存储，见 TokenCipher）
 */
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val uid: String,
    val tokenEncrypted: String,
    val email: String = "",
    val username: String = "",
    val avatar: String = "",
    val lastLogin: Long = 0,
    val isActive: Boolean = false,
)

/** 版块分类缓存（B1） */
@Entity(tableName = "forum_cache")
data class ForumCacheEntity(
    @PrimaryKey val fid: String,
    val stid: String = "",
    val json: String,
    val cachedAt: Long,
)

/** 帖子首页缓存（首页楼层，离线可看） */
@Entity(tableName = "topic_cache")
data class TopicCacheEntity(
    @PrimaryKey val tid: Long,
    val json: String,
    val cachedAt: Long,
)

/** 主题列表缓存（B3，key=fid:page:order） */
@Entity(tableName = "subject_cache")
data class SubjectCacheEntity(
    @PrimaryKey val cacheKey: String,
    val json: String,
    val cachedAt: Long,
)

/** 通知中心镜像（通知增量 upsert；应用内状态） */
@Entity(tableName = "notification_cache")
data class NotificationCacheEntity(
    /**
     * 合成主键 type:about_id:time——服务端私信类通知（type 10/11）不返回 id 字段，
     * 直接以服务器 id 作主键会导致所有私信通知塌缩成 id=0、新通知被旧通知的已读态覆盖（角标不亮根因）。
     */
    @ColumnInfo(name = "notify_key") @PrimaryKey val key: String,
    val id: Long = 0,
    val type: String,
    val title: String = "",
    val content: String = "",
    val url: String = "",
    @ColumnInfo(name = "about_id") val aboutId: String = "",
    @ColumnInfo(name = "about_id2") val aboutId2: String = "",
    val read: Boolean = false,
    val ts: Long,
)

/** 私信会话镜像（轮询 diff 用） */
@Entity(tableName = "dialogue_cache")
data class DialogueCacheEntity(
    @PrimaryKey val did: Long,
    val fromUid: String = "",
    val fromUsername: String = "",
    val lastMsg: String = "",
    val unread: Int = 0,
    val ts: Long,
)

/** 浏览历史（LRU 200 条，界面规范 历史页） */
@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // topic/user/forum
    val refId: String,
    val title: String = "",
    val ts: Long,
)

/** 发帖草稿（自动保存 + 附件列表） */
@Entity(tableName = "draft")
data class DraftEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val target: String, // fid/tid/pid 目标描述
    val content: String = "",
    val attachments: String = "", // JSON 数组（附件 id 列表）
    val ts: Long,
)

/** 搜索历史（去重、点击加权排序） */
@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val keyword: String,
    val ts: Long,
    val count: Int = 1,
)

/** 屏蔽词本地镜像（BL4/BL5 云同步） */
@Entity(tableName = "block_words")
data class BlockWordEntity(
    @PrimaryKey val word: String,
    val ts: Long,
)

/** 帖子阅读进度（"上次看到第 N 楼"） */
@Entity(tableName = "read_positions")
data class ReadPositionEntity(
    @PrimaryKey val tid: Long,
    val pid: Long,
    val ts: Long,
)

/** 收藏列表离线缓存 */
@Entity(tableName = "favorites_cache")
data class FavoritesCacheEntity(
    @PrimaryKey val cacheKey: String, // folder:page
    val json: String,
    val cachedAt: Long,
)
