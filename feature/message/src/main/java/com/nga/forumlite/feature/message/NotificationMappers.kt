package com.nga.forumlite.feature.message

import com.nga.forumlite.core.database.entity.DialogueCacheEntity
import com.nga.forumlite.core.database.entity.NotificationCacheEntity
import com.nga.forumlite.core.model.Dialogue
import com.nga.forumlite.core.model.NotificationObj
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.PagedResult
import com.nga.forumlite.core.network.spec.SpecRegistry
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// 通知 → 本地镜像实体（Poller 增量 / MessageViewModel 全量共用）。
// 私信类通知（type 10/11）不返回 text/text2（字段仅 time/type/from_uid/from_uname/about_id），
// 按模板补标题——否则通知中心显示空行（反馈）。

/** 回复类通知（type 1/2/3/4/7/8）动作模板：标题说明"为什么通知"，正文放引文（text 字段） */
private val REPLY_TYPE_ACTIONS =
    mapOf(
        "1" to "回复了你的主题",
        "2" to "回复了你的回复",
        "3" to "点评了你的主题",
        "4" to "回复了你的点评",
        "7" to "在主题中提到了你",
        "8" to "在回复中提到了你",
    )

internal fun NotificationObj.toCacheEntity(read: Boolean): NotificationCacheEntity {
    val who = fromUname.ifBlank { "有人" }
    val (title, contentText) =
        when {
            type == NotificationObj.TYPE_NEW_MESSAGE -> "新私信：$who" to text2
            type == NotificationObj.TYPE_MESSAGE_REPLY -> "私信回复：$who" to text2
            REPLY_TYPE_ACTIONS.containsKey(type) ->
                "$who${REPLY_TYPE_ACTIONS[type]}" to text // 引文（text 为回复内容摘要）
            text.isNotBlank() -> text to text2
            else -> "" to text2
        }
    // 合成主键：服务端私信类通知（type 10/11）不返回 id 字段——以服务器 id 作主键会全部塌缩成 0、
    // 新通知被旧通知已读态覆盖（角标不亮根因，已实证）
    return NotificationCacheEntity(
        key = "$type:$aboutId:$time",
        id = id,
        type = type,
        title = title,
        content = contentText,
        aboutId = aboutId,
        aboutId2 = aboutId2,
        read = read,
        ts = time.toLongOrNull() ?: System.currentTimeMillis(),
    )
}

/** 回复类通知：点击跳转对应帖子楼层（about_id=tid, about_id2=pid，字段结构） */
fun NotificationCacheEntity.targetTopic(): Pair<Long, Long>? {
    if (type !in REPLY_TYPE_ACTIONS) return null
    val tid = aboutId.toLongOrNull() ?: return null
    val pid = aboutId2.toLongOrNull() ?: 0L
    return tid to pid
}

/** 会话列表拉取：返回（会话列表, 是否还有下一页）；nextPage 在响应顶层（result 之外），executePaged 拿不到，这里用 executeFullJson 取 */
internal suspend fun fetchDialogues(api: NgaApiClient): Pair<List<Dialogue>, Boolean> {
    val full = api.executeFullJson(SpecRegistry.messageList())
    val result = (full as? JsonObject)?.get("result") ?: full
    val items = PagedResult.read(result, Dialogue.serializer()).items
    val nextPage = ((full as? JsonObject)?.get("nextPage") as? JsonPrimitive)?.content?.toBoolean() ?: false
    return items to nextPage
}

/** 会话 → 本地镜像实体（unread 由 syncDialogueUnread 从通知镜像同步，见 DAO） */
internal fun Dialogue.toCacheEntity(): DialogueCacheEntity =
    DialogueCacheEntity(
        did = did,
        fromUid = fromUid,
        fromUsername = fromUsername,
        lastMsg = subject,
        unread = 0,
        ts = lastModify.toLongOrNull() ?: System.currentTimeMillis(),
    )
