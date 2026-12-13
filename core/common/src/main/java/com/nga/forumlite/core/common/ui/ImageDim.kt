package com.nga.forumlite.core.common.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha

/**
 * 深色模式图片亮度降 30%（界面规范，与夜间模式同款策略）。
 * 以 alpha=0.7 实现：深色背景上等效降亮，避免暗环境刺眼。
 */
fun Modifier.darkDim(dark: Boolean): Modifier = if (dark) this.alpha(0.7f) else this
