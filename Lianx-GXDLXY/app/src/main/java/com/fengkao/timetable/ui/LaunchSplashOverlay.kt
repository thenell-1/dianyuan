package com.fengkao.timetable.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** 进程级启动动画标记：仅冷启动播放一次，切后台再返回不重复打扰。 */
internal object LaunchSplashState {
    var hasPlayed: Boolean = false
}

/**
 * 纯文字启动页：深蓝背景上「电院」缓慢淡入，约 1.2 秒后进入课表。
 * 轻触任意处可立即跳过；保留 readyToExit/onFinished 调用契约。
 */
@Composable
internal fun LaunchSplashOverlay(
    readyToExit: Boolean,
    onFinished: () -> Unit,
) {
    val alpha = remember { Animatable(0f) }
    var finished by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    fun finish() {
        if (finished) return
        finished = true
        onFinished()
    }

    LaunchedEffect(Unit) {
        alpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
        )
        // 数据尚未就绪时最多再等 300ms，绝不卡死等待
        var waited = 0
        while (!readyToExit && waited < 300) {
            delay(30)
            waited += 30
        }
        finish()
    }

    val progress = alpha.value

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0B1F3A), Color(0xFF05122B)),
                ),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { finish() },
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "电院",
                color = Color(0xFFF4F8FF),
                fontSize = 32.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 6.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    this.alpha = progress
                    translationY = (1f - progress) * 8.dp.toPx()
                },
            )
            Text(
                text = "校园助手",
                color = Color(0xFFB9CBDF),
                fontSize = 13.sp,
                letterSpacing = 3.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .graphicsLayer {
                        this.alpha = progress * 0.7f
                        translationY = (1f - progress) * 6.dp.toPx()
                    }
                    .padding(top = 12.dp),
            )
        }
    }
}
