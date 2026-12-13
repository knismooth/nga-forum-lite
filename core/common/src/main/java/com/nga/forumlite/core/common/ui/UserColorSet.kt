package com.nga.forumlite.core.common.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * 用户五色（等级/阵营，界面规范：mask 位映射 1=红 2=蓝 4=绿 8=橙 16=银）。
 * 放 core/common 供 feature 楼层卡/用户卡共用（app 主题模块不可被 feature 反向依赖）。
 */
@Immutable
data class UserColorSet(
    val red: Color,
    val blue: Color,
    val green: Color,
    val orange: Color,
    val silver: Color,
)

val UserColorRed = Color(0xFFE8382F)
val UserColorBlue = Color(0xFF1D2A63)
val UserColorGreen = Color(0xFF3B9B32)
val UserColorOrange = Color(0xFFE87C1E)
val UserColorSilver = Color(0xFF8C8C8C)

@Composable
fun rememberUserColors(dark: Boolean = isSystemInDarkTheme()): UserColorSet =
    if (dark) {
        UserColorSet(
            red = Color(0xFFFF7A6F),
            blue = Color(0xFF7E8DD0),
            green = Color(0xFF6FCE66),
            orange = Color(0xFFFFA25C),
            silver = Color(0xFFB0B0B0),
        )
    } else {
        UserColorSet(UserColorRed, UserColorBlue, UserColorGreen, UserColorOrange, UserColorSilver)
    }

/** mask 位 → 颜色（无命中返回 null，由调用方回退主题 onSurface） */
fun userColorOf(
    mask: Int,
    colors: UserColorSet,
): Color? =
    when {
        mask and 1 != 0 -> colors.red
        mask and 2 != 0 -> colors.blue
        mask and 4 != 0 -> colors.green
        mask and 8 != 0 -> colors.orange
        mask and 16 != 0 -> colors.silver
        else -> null
    }
