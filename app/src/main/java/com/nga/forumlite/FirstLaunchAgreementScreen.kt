package com.nga.forumlite

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

/**
 * 首次启动协议页：数据来自 NGA 公开接口，请遵守版规与用户协议；
 * 隐私说明：不采集设备指纹（trackid 为固定占位符）、无广告/无埋点 SDK。
 * 同意状态存 DataStore（first_launch_agreed）。
 */
private val Context.agreementDataStore: DataStore<Preferences> by preferencesDataStore(name = "app_prefs")
private val KEY_AGREED = booleanPreferencesKey("first_launch_agreed")

object FirstLaunchGate {
    suspend fun isAgreed(context: Context): Boolean = context.agreementDataStore.data.first()[KEY_AGREED] ?: false

    suspend fun agree(context: Context) {
        context.agreementDataStore.edit { it[KEY_AGREED] = true }
    }
}

@Composable
fun FirstLaunchAgreementScreen(onAgreed: () -> Unit) {
    var checking by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "使用协议与隐私说明", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text =
                """
                1. 本客户端是 NGA 玩家社区（bbs.ngabbs.com）的第三方轻量客户端，内容与数据均来自 NGA 公开接口，请遵守 NGA 用户协议与各版块版规。

                2. 隐私最小化：本客户端不采集 IMEI/IMSI/MAC 等设备指纹（协议要求的 trackid 字段以固定占位符提交）；无广告、无第三方统计埋点 SDK。

                3. 登录凭据仅加密存储在本机（Android Keystore），不上传任何第三方。

                4. 全部请求使用 HTTPS 加密传输。

                5. 表情等素材版权归原作者所有，如有异议请联系移除。
                """.trimIndent(),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = {
                checking = true
                // 由宿主传入的 onAgreed 负责持久化与放行
                onAgreed()
            },
            enabled = !checking,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = "同意并继续")
        }
    }
}
