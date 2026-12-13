package com.nga.forumlite.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nga.forumlite.feature.auth.LoginScreen
import com.nga.forumlite.feature.auth.LoginWebViewScreen
import com.nga.forumlite.feature.message.ConversationScreen
import com.nga.forumlite.feature.post.TopicDetailScreen
import com.nga.forumlite.feature.post.publish.PublishScreen
import com.nga.forumlite.feature.search.SearchScreen
import com.nga.forumlite.feature.settings.SettingsScreen
import com.nga.forumlite.feature.topic.ArticleScreen
import com.nga.forumlite.feature.topic.FavoritesScreen
import com.nga.forumlite.feature.topic.HistoryScreen
import com.nga.forumlite.feature.topic.TopicListScreen
import com.nga.forumlite.feature.user.BlockListScreen
import com.nga.forumlite.feature.user.BlockWordsScreen
import com.nga.forumlite.feature.user.UserProfileScreen

/** 顶层路由（架构说明：独立路由栈，覆盖在主 Tab 之上） */
object AppRoute {
    const val MAIN = "main"
    const val LOGIN = "auth/login"
    const val LOGIN_WEBVIEW = "auth/login-web"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val PUBLISH = "publish/{mode}?fid={fid}&tid={tid}&pid={pid}"
    const val TOPIC_LIST = "board/{fid}?stid={stid}"
    const val TOPIC_DETAIL = "topic/{tid}?pid={pid}"
    const val ARTICLE = "article/{tid}"
    const val USER_PROFILE = "user/{uid}"
    const val CONVERSATION = "message/{did}"
    const val FAVORITES = "me/favorites"
    const val HISTORY = "me/history"
    const val BLOCKLIST = "me/blocklist"
    const val BLOCKWORDS = "me/blockwords"
    const val IMAGE_VIEWER = "topic/img"
    const val WEBVIEW = "webview/{url}"

    fun topicDetail(
        tid: Long,
        pid: Long = 0,
    ): String = if (pid > 0) "topic/$tid?pid=$pid" else "topic/$tid"

    fun topicList(
        fid: Long,
        stid: String = "",
    ): String = if (stid.isBlank()) "board/$fid?stid=" else "board/$fid?stid=$stid"

    fun userProfile(uid: Long): String = "user/$uid"

    fun article(tid: Long): String = "article/$tid"

    fun publish(
        mode: String,
        fid: String = "",
        tid: Long = 0,
        pid: Long = 0,
    ): String = "publish/$mode?fid=$fid&tid=$tid&pid=$pid"

    fun conversation(did: Long): String = "message/$did"

    fun webview(url: String): String = "webview/$url"
}

@Composable
fun RootNavHost(navController: NavHostController = rememberNavController()) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        NavHost(navController = navController, startDestination = AppRoute.MAIN) {
            composable(AppRoute.MAIN) {
                MainTabHost(
                    onNavigate = { route -> navController.navigate(route) },
                    onOpenDialogue = { did -> navController.navigate(AppRoute.conversation(did)) },
                )
            }

            // 认证（登录 / 切号）
            composable(AppRoute.LOGIN) {
                LoginScreen(
                    onWebViewLogin = { navController.navigate(AppRoute.LOGIN_WEBVIEW) },
                    onLoginSuccess = { navController.popBackStack() },
                )
            }
            composable(AppRoute.LOGIN_WEBVIEW) {
                LoginWebViewScreen(
                    onLoginSuccess = { navController.popBackStack(AppRoute.MAIN, inclusive = false) },
                )
            }

            // 浏览链路（版块 → 主题列表 → 帖子 → 文章）
            composable(
                AppRoute.TOPIC_LIST,
                arguments =
                    listOf(
                        navArgument("fid") { type = NavType.StringType },
                        navArgument("stid") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                    ),
            ) { entry ->
                // 顶层路由无 Scaffold——统一包深色背景（修复主题列表白底问题）
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    TopicListScreen(
                        onTopicClick = { tid -> navController.navigate(AppRoute.topicDetail(tid)) },
                        onSubForumClick = { subFid ->
                            val fid = entry.arguments?.getString("fid") ?: return@TopicListScreen
                            navController.navigate(AppRoute.topicList(fid.toLong(), subFid))
                        },
                        onPublishNew = {
                            navController.navigate(
                                AppRoute.publish(
                                    "new",
                                    fid = entry.arguments?.getString("fid") ?: "",
                                ),
                            )
                        },
                    )
                }
            }
            composable(
                AppRoute.TOPIC_DETAIL,
                arguments =
                    listOf(
                        navArgument("tid") { type = NavType.LongType },
                        navArgument("pid") {
                            type = NavType.LongType
                            defaultValue = 0L
                        },
                    ),
            ) {
                TopicDetailScreen(
                    onOpenPublish = { mode, post ->
                        navController.navigate(
                            AppRoute.publish(
                                mode,
                                fid = post.fid.toString(),
                                tid = post.tid,
                                pid = post.pid,
                            ),
                        )
                    },
                )
            }
            composable(AppRoute.ARTICLE, arguments = listOf(navArgument("tid") { type = NavType.LongType })) { entry ->
                ArticleScreen(tid = entry.arguments?.getLong("tid") ?: 0L)
            }

            // 消息
            composable(AppRoute.CONVERSATION, arguments = listOf(navArgument("did") { type = NavType.LongType })) {
                ConversationScreen()
            }

            // 发帖
            composable(
                AppRoute.PUBLISH,
                arguments =
                    listOf(
                        navArgument("mode") { type = NavType.StringType },
                        navArgument("fid") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("tid") {
                            type = NavType.StringType
                            defaultValue = "0"
                        },
                        navArgument("pid") {
                            type = NavType.StringType
                            defaultValue = "0"
                        },
                    ),
            ) {
                PublishScreen(
                    onPublished = { navController.popBackStack() },
                )
            }

            // 用户体系（用户主页 / 黑名单 / 屏蔽词）
            composable(AppRoute.USER_PROFILE, arguments = listOf(navArgument("uid") { type = NavType.LongType })) {
                UserProfileScreen()
            }
            composable(AppRoute.BLOCKLIST) { BlockListScreen() }
            composable(AppRoute.BLOCKWORDS) { BlockWordsScreen() }

            // 我的页二级（收藏 / 历史 / 设置）
            composable(AppRoute.FAVORITES) {
                FavoritesScreen(
                    onTopicClick = { tid -> navController.navigate(AppRoute.topicDetail(tid)) },
                )
            }
            composable(AppRoute.HISTORY) {
                HistoryScreen(
                    onItemClick = { item ->
                        when (item.type) {
                            "topic" -> item.refId.toLongOrNull()?.let { navController.navigate(AppRoute.topicDetail(it)) }
                            "user" -> item.refId.toLongOrNull()?.let { navController.navigate(AppRoute.userProfile(it)) }
                            else -> Unit
                        }
                    },
                )
            }

            // 其他顶层页
            composable(AppRoute.SEARCH) {
                SearchScreen(
                    onTopicClick = { tid -> navController.navigate(AppRoute.topicDetail(tid)) },
                    onUserClick = { uid -> navController.navigate(AppRoute.userProfile(uid)) },
                )
            }
            composable(AppRoute.SETTINGS) { SettingsScreen() }
            composable(AppRoute.IMAGE_VIEWER) {
                // 图片大图浏览由 TopicDetailScreen 内部承载
                TopicDetailScreen()
            }
            composable(AppRoute.WEBVIEW, arguments = listOf(navArgument("url") { type = NavType.StringType })) {
                // 通用 WebView 页占位（风险页/合规链接用）
                SettingsScreen()
            }
        }
    }
}
