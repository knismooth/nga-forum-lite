package com.nga.forumlite.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * 版块分类（B1 结构）：
 * result = [Category]；Category{id,_id,name,groups[]}，版块在 groups[].forums[] 内；
 * 另有顶层 forum_recommend（推荐版块分类）。
 */
@Serializable
data class Category(
    @SerialName("id") val id: Int = 0,
    @SerialName("_id") val categoryId: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("groups") val groups: List<Group> = emptyList(),
) {
    /** 全部版块（扁平化） */
    fun allForums(): List<Forum> = groups.flatMap { it.forums }
}

/** 版块组（name/id/info/forums[]） */
@Serializable
data class Group(
    @SerialName("name") val name: String = "",
    @SerialName("id") val id: Int = 0,
    @SerialName("info") val info: String = "",
    @SerialName("forums") val forums: List<Forum> = emptyList(),
)

/**
 * 版块（字段：fid 混合 int/string（如 -7 与 "-7955747"），coerceInputValues 统一转 String；
 * nameS=短名；bit=位标记；icon 由 forum_icon_pre + forum_icon_list 拼装）
 */
@Serializable
data class Forum(
    @SerialName("fid") val fid: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("nameS") @JsonNames("nameshort", "infoshort") val nameshort: String = "",
    @SerialName("info") val info: String = "",
    @SerialName("bit") val bit: Int = 0,
    @SerialName("is_forumlist") val isForumList: Boolean = false,
    @SerialName("id") val id: String = "",
    @SerialName("icon") val icon: String = "",
    // 兼容字段（收藏接口等返回的版块结构略有差异）
    @SerialName("stid") val stid: String = "",
    @SerialName("subscribe") @JsonNames("checked", "isSelected") val subscribe: Int = 0,
    @SerialName("allow_checked") val allowChecked: Int = 0,
)

/** B1 完整响应（result=分类数组 + 顶层推荐分类） */
@Serializable
data class BoardTreeResponse(
    @SerialName("result") val result: List<Category> = emptyList(),
    @SerialName("forum_recommend") val forumRecommend: Category? = null,
    @SerialName("forum_icon_pre") val iconPrefix: String = "",
) {
    /** 推荐分类置顶合并 */
    fun allCategories(): List<Category> = listOfNotNull(forumRecommend) + result
}
