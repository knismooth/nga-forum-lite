package com.nga.forumlite.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlin.math.roundToInt

/** 设置（界面规范 屏 7）：外观 / 图片 / 通知轮询 / 数据 / 关于 五组。
 * 缓存清理、清空草稿、合规文案由 app 层回调接入（S0-6 链接跳转、缓存目录清理）。 */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsState()

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        // ---------- 外观 ----------
        SectionHeader("外观")

        Text(
            text = "深色模式",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 4.dp),
        )
        ChoiceRow(label = "跟随系统", selected = settings.themeMode == ThemeMode.SYSTEM) {
            viewModel.setThemeMode(ThemeMode.SYSTEM)
        }
        ChoiceRow(label = "浅色", selected = settings.themeMode == ThemeMode.LIGHT) {
            viewModel.setThemeMode(ThemeMode.LIGHT)
        }
        ChoiceRow(label = "深色", selected = settings.themeMode == ThemeMode.DARK) {
            viewModel.setThemeMode(ThemeMode.DARK)
        }

        Text(
            text = "字号",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 15.dp, end = 15.dp, top = 8.dp, bottom = 2.dp),
        )
        Slider(
            value = settings.fontSize.toFloat(),
            onValueChange = { viewModel.setFontSize(it.roundToInt()) },
            valueRange = AppSettings.FONT_SIZE_MIN.toFloat()..AppSettings.FONT_SIZE_MAX.toFloat(),
            steps = AppSettings.FONT_SIZE_MAX - AppSettings.FONT_SIZE_MIN - 1,
            modifier = Modifier.padding(horizontal = 15.dp),
        )
        Text(
            text = "预览：NGA 论坛文字预览",
            fontSize = (12 + settings.fontSize * 2).sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 15.dp),
        )

        SectionDivider()

        // ---------- 通知轮询 ----------
        SectionHeader("通知轮询")
        Text(
            text = "轮询间隔：${settings.pollIntervalSec} 秒",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 15.dp, end = 15.dp, top = 4.dp, bottom = 2.dp),
        )
        Slider(
            value = settings.pollIntervalSec.toFloat(),
            onValueChange = { viewModel.setPollIntervalSec((it / 10).roundToInt() * 10) },
            valueRange = AppSettings.POLL_INTERVAL_MIN_SEC.toFloat()..AppSettings.POLL_INTERVAL_MAX_SEC.toFloat(),
            steps = (AppSettings.POLL_INTERVAL_MAX_SEC - AppSettings.POLL_INTERVAL_MIN_SEC) / 10 - 1,
            modifier = Modifier.padding(horizontal = 15.dp),
        )
        SwitchRow(label = "仅 Wi-Fi 下轮询", checked = settings.wifiOnly, onCheckedChange = viewModel::setWifiOnly)
        SwitchRow(label = "夜间免打扰（23:00-07:00 静默）", checked = settings.nightDnd, onCheckedChange = viewModel::setNightDnd)

        SectionDivider()

        // ---------- 数据 ----------
        SectionHeader("数据")
        ActionRow(label = "清理缓存", onClick = viewModel::clearCache)
        ActionRow(label = "清空浏览历史", onClick = viewModel::clearHistory)

        SectionDivider()

        // ---------- 关于 ----------
        SectionHeader("关于")
        val context = LocalContext.current
        val versionName =
            remember(context) {
                runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull() ?: ""
            }
        Text(
            text = "NGA 论坛 Lite",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 15.dp, end = 15.dp, top = 4.dp),
        )
        Text(
            text = if (versionName.isBlank()) "版本未知" else "版本 $versionName",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 15.dp),
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 15.dp, end = 15.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(modifier = Modifier.padding(top = 12.dp))
}

/** 单选行（RadioButton + 文案，整行可点） */
@Composable
private fun ChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 15.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 开关行（Switch + 文案，整行可点） */
@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 15.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** 动作行（OutlinedButton 占满整行） */
@Composable
private fun ActionRow(
    label: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 2.dp),
    ) {
        Text(text = label)
    }
}
