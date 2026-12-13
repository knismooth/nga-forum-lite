package com.nga.forumlite.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Message
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.nga.forumlite.core.common.ui.BannerHost
import com.nga.forumlite.core.common.ui.ToastBanner
import com.nga.forumlite.core.common.ui.UnreadBadge
import com.nga.forumlite.feature.auth.AuthViewModel
import com.nga.forumlite.feature.board.BoardScreen
import com.nga.forumlite.feature.message.MessageScreen
import com.nga.forumlite.feature.message.poller.PollNews
import com.nga.forumlite.feature.user.UserScreen
import kotlinx.coroutines.delay

/** 底部导航三 Tab（架构说明：消息/版块/我的，各自独立路由栈；角标+横幅宿主）。
 * 用户调整：版块放中间（枚举顺序=显示顺序）；开屏仍默认版块页（startDestination=BOARD）。 */
enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    MESSAGE("message", "消息", Icons.Filled.Message),
    BOARD("board", "版块", Icons.Filled.Forum),
    ME("me", "我的", Icons.Filled.AccountCircle),
}

@Composable
fun MainTabHost(
    modifier: Modifier = Modifier,
    onNavigate: (String) -> Unit = {},
    onOpenDialogue: (Long) -> Unit = {},
    hostViewModel: AppHostViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel(),
) {
    val navController = rememberNavController()
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.BOARD) }
    val unreadTotal by hostViewModel.unreadTotal.collectAsState()

    // 应用内横幅：新内容 → 顶部浮层 5s 自动消失（架构说明）
    var banner by remember { mutableStateOf<PollNews?>(null) }
    LaunchedEffect(Unit) {
        hostViewModel.news.collect { news ->
            banner = news
            delay(5000)
            banner = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    MainTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = {
                                selectedTab = tab
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Box {
                                    Icon(imageVector = tab.icon, contentDescription = tab.label)
                                    if (tab == MainTab.MESSAGE && unreadTotal > 0) {
                                        UnreadBadge(
                                            count = unreadTotal,
                                            modifier = Modifier.align(Alignment.TopEnd),
                                        )
                                    }
                                }
                            },
                            label = { Text(text = tab.label) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = MainTab.BOARD.route,
                modifier = Modifier.padding(innerPadding),
            ) {
                composable(MainTab.BOARD.route) {
                    BoardScreen(
                        onForumClick = { forum ->
                            forum.fid.toLongOrNull()?.let { fid ->
                                onNavigate(AppRoute.topicList(fid))
                            }
                        },
                        onFavoriteForumClick = { key ->
                            key.toLongOrNull()?.let { fid ->
                                onNavigate(AppRoute.topicList(fid))
                            }
                        },
                    )
                }
                composable(MainTab.MESSAGE.route) {
                    MessageScreen(
                        onDialogueClick = onOpenDialogue,
                        // 通知跳转只进帖子首页（长帖自动定位/高亮场景复杂，用户决策不带 pid）
                        onTopicClick = { tid, _ -> onNavigate(AppRoute.topicDetail(tid)) },
                    )
                }
                composable(MainTab.ME.route) {
                    UserScreen(
                        onLoginClick = { onNavigate(AppRoute.LOGIN) },
                        onLogoutClick = { authViewModel.logout() },
                        onHistoryClick = { onNavigate(AppRoute.HISTORY) },
                        onBlockListClick = { onNavigate(AppRoute.BLOCKLIST) },
                        onBlockWordsClick = { onNavigate(AppRoute.BLOCKWORDS) },
                        onSettingsClick = { onNavigate(AppRoute.SETTINGS) },
                    )
                }
            }
        }
        // 横幅浮层（点击直达消息 Tab）
        banner?.let { news ->
            val firstDialogue = news.newDialogues.firstOrNull()
            val firstNotification = news.newNotifications.firstOrNull()
            BannerHost(
                visible = true,
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                ToastBanner(
                    title =
                        when {
                            firstDialogue != null -> "新私信：${firstDialogue.fromUsername}"
                            firstNotification != null -> "新通知"
                            else -> "新消息"
                        },
                    summary = firstNotification?.title ?: firstDialogue?.lastMsg ?: "",
                    onClick = {
                        banner = null
                        selectedTab = MainTab.MESSAGE
                        navController.navigate(MainTab.MESSAGE.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                        firstDialogue?.let { onOpenDialogue(it.did) }
                    },
                )
            }
        }
    }
}
