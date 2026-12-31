package com.fengkao.timetable.ui

import android.content.Context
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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

/** 开屏动画的冷启动状态与开关（SharedPreferences 镜像，便于在 DataStore 加载前同步判断） */
internal object LaunchSplashState {
    private const val PREFS = "launch_splash"
    private const val KEY_ENABLED = "enabled"

    /** 本次进程是否已经播放过 */
    var hasPlayed: Boolean = false

    fun enabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, value).apply()
    }
}

private const val SPLASH_ANIM_MS = 1200
private const val SPLASH_WAIT_MAX_MS = 300
/** 首帧即让文字可见，避免从全透明起步时出现空白帧（白屏） */
private const val SPLASH_START_ALPHA = 0.4f
private val SplashTop = Color(0xFFF7FCFA)
private val SplashBottom = Color(0xFFE3F2EC)
private val SplashInk = Color(0xFF14352E)
private val SplashSub = Color(0xFF5E7A72)

/** 浅色开屏动画：文字缓慢淡入上移（1200ms，与改动前时长一致），可点击跳过；数据未就绪最多再等 300ms。 */
@Composable
internal fun LaunchSplashOverlay(readyToExit: Boolean, onFinished: () -> Unit) {
    val alpha = remember { Animatable(SPLASH_START_ALPHA) }
    var finished by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val ready by rememberUpdatedState(readyToExit)
    val currentOnFinished by rememberUpdatedState(onFinished)

    fun finish() {
        if (finished) return
        finished = true
        currentOnFinished()
    }

    LaunchedEffect(Unit) {
        alpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = SPLASH_ANIM_MS, easing = FastOutSlowInEasing),
        )
        var waited = 0
        while (!ready && waited < SPLASH_WAIT_MAX_MS) {
            delay(30)
            waited += 30
        }
        finish()
    }

    val progress = alpha.value

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SplashTop, SplashBottom)))
            .clickable(interactionSource = interactionSource, indication = null) { finish() },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "电院",
                color = SplashInk,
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
                color = SplashSub,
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

/** 关闭开屏动画时的启动等待画面：静态浅色背景 + 品牌文字，避免环形加载卡顿。 */
@Composable
internal fun StaticSplashScreen() {
    Box(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(SplashTop, SplashBottom))),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "电院",
                color = SplashInk,
                fontSize = 32.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 6.sp,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "校园助手",
                color = SplashSub,
                fontSize = 13.sp,
                letterSpacing = 3.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}
