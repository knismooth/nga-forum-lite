package com.nga.forumlite

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.nga.forumlite.feature.settings.SettingsDataStore
import com.nga.forumlite.feature.settings.ThemeMode
import com.nga.forumlite.navigation.RootNavHost
import com.nga.forumlite.ui.theme.DarkThemePref
import com.nga.forumlite.ui.theme.NgaTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var pollerHost: PollerHost

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by settingsDataStore.settings
                .collectAsState(
                    initial =
                        com.nga.forumlite.feature.settings
                            .AppSettings(),
                )
            val darkPref =
                when (settings.themeMode) {
                    ThemeMode.SYSTEM -> DarkThemePref.SYSTEM
                    ThemeMode.LIGHT -> DarkThemePref.LIGHT
                    ThemeMode.DARK -> DarkThemePref.DARK
                }
            var gateLoaded by remember { mutableStateOf(false) }
            var agreed by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                agreed = FirstLaunchGate.isAgreed(this@MainActivity)
                gateLoaded = true
            }
            when {
                !gateLoaded -> Unit // 闪烁一帧等待读取
                !agreed ->
                    NgaTheme(darkPref = darkPref, fontLevel = settings.fontSize) {
                        FirstLaunchAgreementScreen(
                            onAgreed = {
                                lifecycleScope.launch {
                                    FirstLaunchGate.agree(this@MainActivity)
                                    agreed = true
                                }
                            },
                        )
                    }
                else ->
                    NgaTheme(darkPref = darkPref, fontLevel = settings.fontSize) {
                        RootNavHost()
                    }
            }
        }
    }

    /** 轮询随前台生命周期启停（应用后台时自动停止，架构说明）+ 设置联动 */
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch {
            val settings = settingsDataStore.settings.first()
            pollerHost.onAppForeground(settings)
            // 设置变更实时下发（轮询间隔/免打扰即时生效）
            settingsDataStore.settings.collect { pollerHost.updateSettings(it) }
        }
        // 网络恢复即重置轮询退避（架构说明；此前设计有但未接线）
        val cm = getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val callback =
            object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    pollerHost.onNetworkRestored()
                }
            }
        networkCallback = callback
        cm?.registerDefaultNetworkCallback(callback)
    }

    private var networkCallback: android.net.ConnectivityManager.NetworkCallback? = null

    override fun onStop() {
        super.onStop()
        val cm = getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        networkCallback?.let { cm?.unregisterNetworkCallback(it) }
        networkCallback = null
        pollerHost.onAppBackground()
    }
}
