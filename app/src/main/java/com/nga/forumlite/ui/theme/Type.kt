package com.nga.forumlite.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.sp

// 字号体系：界面规范（正文 14–16sp，设置 5 档缩放；标题 16sp 加粗）

/**
 * 字号缩放（设置项 5 档，全局重渲染；界面规范 正文字号 14–16sp）。
 * 档位 1-5 → 缩放 0.85/0.925/1.0/1.15/1.3。
 */
fun fontSizeScale(level: Int): Float =
    when (level) {
        1 -> 0.85f
        2 -> 0.925f
        3 -> 1.0f
        4 -> 1.15f
        5 -> 1.3f
        else -> 1.0f
    }

private fun TextStyle.scaled(scale: Float): TextStyle =
    copy(
        fontSize = fontSize * scale,
        lineHeight = if (lineHeight.type != TextUnitType.Unspecified) (lineHeight.value * scale).sp else lineHeight,
    )

fun scaledTypography(scale: Float): Typography =
    Typography(
        titleMedium = NgaTypography.titleMedium.scaled(scale),
        titleSmall = NgaTypography.titleSmall.scaled(scale),
        bodyLarge = NgaTypography.bodyLarge.scaled(scale),
        bodyMedium = NgaTypography.bodyMedium.scaled(scale),
        bodySmall = NgaTypography.bodySmall.scaled(scale),
        labelMedium = NgaTypography.labelMedium.scaled(scale),
    )

val NgaTypography =
    Typography(
        titleMedium =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                lineHeight = 22.sp,
            ),
        titleSmall =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                lineHeight = 20.sp,
            ),
        bodyLarge =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                lineHeight = 24.sp,
            ),
        bodyMedium =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 21.sp,
            ),
        bodySmall =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            ),
        labelMedium =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            ),
    )
