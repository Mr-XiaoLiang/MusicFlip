package com.lollipop.auditory.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lollipop.auditory.di.AppContainer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp

/**
 * 页面纸张：独立不透明底色；新页滑入时带有短暂海拔（阴影），到位后海拔降为 0
 */
@Composable
fun PaperPage(
    liftOnEnter: Boolean = true,
    content: @Composable () -> Unit,
) {
    val elevation = remember { Animatable(if (liftOnEnter) 10f else 0f) }
    LaunchedEffect(Unit) {
        if (liftOnEnter) {
            elevation.snapTo(10f)
            elevation.animateTo(0f, tween(durationMillis = 320))
        }
    }
    val tagRevision by AppContainer.get().tagOverrides.revision.collectAsStateWithLifecycle()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .shadow(elevation.value.dp, RectangleShape, clip = false)
            .background(MaterialTheme.colorScheme.background),
    ) {
        // 曲目信息编辑后作废当前页面的所有曲目组合，重新订阅仓库并展示新信息
        key(tagRevision) {
            content()
        }
    }
}
