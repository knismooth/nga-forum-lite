package com.nga.forumlite.core.network

import com.nga.forumlite.core.network.spec.SpecRegistry
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** F4 收藏条目（版块用 fid 键；子版面用 stid 键且无 fid 字段——两者都要识别） */
data class FavoriteForum(
    val key: String,
    val name: String,
)

/**
 * F4/F5/F6 版块收藏辅助（BoardViewModel 版块树星标/收藏 Tab 与 TopicListViewModel 子版面星标共用）。
 * F4 响应 result 为嵌套数组 [[{id,fid,name,info}...]]；子版面条目键为 stid（无 fid 字段，见真机日志）；
 * add 对已收藏版面返回 code=1 视为成功。
 */
suspend fun NgaApiClient.fetchFavoriteForums(): List<FavoriteForum> =
    try {
        val json = executeJson(SpecRegistry.favorBoards())
        (json as? JsonArray)
            ?.flatMap { outer ->
                (outer as? JsonArray)?.mapNotNull { inner ->
                    val obj = inner as? JsonObject ?: return@mapNotNull null
                    val key =
                        (obj["fid"] as? JsonPrimitive)?.content
                            ?: (obj["stid"] as? JsonPrimitive)?.content
                            ?: (obj["id"] as? JsonPrimitive)?.content
                            ?: return@mapNotNull null
                    FavoriteForum(
                        key = key,
                        name = (obj["name"] as? JsonPrimitive)?.content ?: "",
                    )
                } ?: emptyList()
            }
            ?: emptyList()
    } catch (e: NgaApiException) {
        // 收藏列表拉取失败不阻塞主流程（星标随后续加载刷新）
        emptyList()
    }

/** F5 加收藏；服务端对已收藏版面返回 code=1"你已经收藏了这个版面"——同样视为成功返回 true */
suspend fun NgaApiClient.addFavoriteForum(fid: String): Boolean =
    try {
        executeJson(SpecRegistry.favorBoardAdd(fid))
        true
    } catch (e: NgaApiException.ApiError) {
        e.serverMsg.contains("已经收藏") || e.code == 1
    }

/** F6 取消收藏 */
suspend fun NgaApiClient.delFavoriteForum(fid: String) {
    executeJson(SpecRegistry.favorBoardDel(fid))
}
