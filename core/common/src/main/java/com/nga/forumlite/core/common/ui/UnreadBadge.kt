package com.nga.forumlite.core.common.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 红色数字角标，99+ 封顶（架构说明 Tab 角标 / 界面规范 UnreadBadge） */
@Composable
fun UnreadBadge(
    count: Int,
    modifier: Modifier = Modifier,
    badgeColor: Color = MaterialTheme.colorScheme.error,
) {
    if (count <= 0) return
    val label = if (count > 99) "99+" else count.toString()
    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                .background(color = badgeColor, shape = CircleShape)
                .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
