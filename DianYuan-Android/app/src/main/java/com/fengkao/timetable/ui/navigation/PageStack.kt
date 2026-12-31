package com.fengkao.timetable.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.fengkao.timetable.ui.theme.appBackground

val LocalPageActive = staticCompositionLocalOf { true }

enum class PageMotion { STANDARD, WELCOME }

/** 普通返回横向退场；保留进入/退出动画与 PageMotion 差异。 */
@Composable
fun PageStack(
    stack: List<String>,
    onBack: () -> Unit,
    motion: PageMotion = PageMotion.STANDARD,
    content: @Composable (String) -> Unit,
) {
    val enabled = LocalPageActive.current && stack.size > 1
    val transition = updateTransition(stack, label = "page-stack")
    BackHandler(enabled = enabled, onBack = onBack)
    Box(Modifier.fillMaxSize().background(appBackground())) {
        transition.AnimatedContent(
            contentKey = { it.last() },
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val duration = if (motion == PageMotion.WELCOME) 360 else 280
                val enterDistance = if (motion == PageMotion.WELCOME) 4 else 5
                val exitDistance = if (motion == PageMotion.WELCOME) 8 else 10
                val enterFade = if (motion == PageMotion.WELCOME) 220 else 200
                val exitFade = if (motion == PageMotion.WELCOME) 140 else 160
                if (targetState.size > initialState.size)
                    (slideInHorizontally(tween(duration, easing = FastOutSlowInEasing)) { it / enterDistance } + fadeIn(tween(enterFade))) togetherWith
                        (slideOutHorizontally(tween(duration, easing = FastOutSlowInEasing)) { -it / exitDistance } + fadeOut(tween(exitFade)))
                else (slideInHorizontally(tween(duration, easing = FastOutSlowInEasing)) { -it / exitDistance } + fadeIn(tween(enterFade))) togetherWith
                    (slideOutHorizontally(tween(duration, easing = FastOutSlowInEasing)) { it / enterDistance } + fadeOut(tween(exitFade)))
            },
        ) { pages -> content(pages.last()) }
    }
}
