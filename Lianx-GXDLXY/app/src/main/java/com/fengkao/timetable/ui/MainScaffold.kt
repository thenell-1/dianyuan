package com.fengkao.timetable.ui

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.BuildConfig
import com.fengkao.timetable.data.TermSpec
import com.fengkao.timetable.data.local.OnboardingStep
import com.fengkao.timetable.ui.glass.DampedDragAnimation
import com.fengkao.timetable.ui.glass.GlassElevation
import com.fengkao.timetable.ui.glass.liquidGlassSurface
import com.fengkao.timetable.ui.glass.InteractiveHighlight
import com.fengkao.timetable.ui.profile.ProfileScreen
import com.fengkao.timetable.ui.tools.CampusTool
import com.fengkao.timetable.ui.tools.CampusToolRoute
import com.fengkao.timetable.ui.tools.CampusToolDialog
import com.fengkao.timetable.ui.tools.ToolsTabScreen
import com.fengkao.timetable.ui.navigation.LocalPageActive
import com.fengkao.timetable.ui.navigation.DongdianTab
import com.fengkao.timetable.ui.day.DayScreen
import com.fengkao.timetable.ui.campus.rememberCampusPresentation
import com.fengkao.timetable.ui.import.NationalImportActivity
import com.fengkao.timetable.ui.import.ScheduleReceiveDialog
import com.fengkao.timetable.ui.import.ScheduleSourceSheet
import com.fengkao.timetable.ui.onboarding.GuideAnchor
import com.fengkao.timetable.ui.onboarding.GuideMessage
import com.fengkao.timetable.ui.schedule.ScheduleScreen
import com.fengkao.timetable.ui.theme.BarCenterVeil
import com.fengkao.timetable.ui.theme.BarScrim
import com.fengkao.timetable.ui.theme.BarTopGlint
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.GlassSelectedColor
import com.fengkao.timetable.ui.theme.IsDark
import com.fengkao.timetable.ui.theme.InkMid
import com.fengkao.timetable.ui.theme.SageBg
import com.fengkao.timetable.ui.theme.appBackground
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/** 课表滚动联动：滚动时底栏遮罩加深（ScheduleScreen 写入，底栏读取） */
object GlassBarState {
    var scrimBoost by mutableStateOf(0f)
}
private val BarHeight = 64.dp
/** 大屏（平板）适配：内容最大宽度，超出时居中留白，避免手机布局被横向拉散 */
private val MaxContentWidth = 600.dp
internal val FloatingTabBarClearance = BarHeight + 24.dp
private val PillHeight = 56.dp
private val TabsCount = DongdianTab.entries.size

/** 选项内容的按压缩放系数（拖动药丸时图标随之放大） */
val LocalTabPressScale = staticCompositionLocalOf<() -> Float> { { 1f } }

/** 画布排课模式开关：开启时底栏让位，把底部空间还给排课表单 */
val LocalArrangeMode = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

/** 主框架：内容 + 悬浮液态玻璃底栏（backdrop 实时折射课程内容） */
@Composable
fun MainScaffold(viewModel: MainViewModel, startupReady: Boolean = true) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val update by viewModel.updateState.collectAsStateWithLifecycle()
    // 启动动画结束后才检查更新，不阻塞启动
    LaunchedEffect(startupReady) {
        if (startupReady) viewModel.checkForUpdate()
    }
    val showUpdateDialog = update.info != null && !update.dismissedThisSession
    if (showUpdateDialog) {
        UpdateDialog(
            state = update,
            onUpdate = { viewModel.downloadAndInstallUpdate() },
            onLater = { viewModel.dismissUpdateForSession() },
            onSkip = { viewModel.skipUpdateVersion() },
        )
    }
    val campus = rememberCampusPresentation(state)
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleResumeEffect(viewModel) {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate)
        val refresh = scope.launch {
            while (true) {
                viewModel.refreshWeather()
                kotlinx.coroutines.delay(5 * 60_000L)
            }
        }
        onPauseOrDispose { refresh.cancel() }
    }
    val context = LocalContext.current
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            importedTermFromResult(result.data)?.let { viewModel.acceptImportedTerm(it) }
        }
    }
    var demoImportInfo by remember { mutableStateOf(false) }
    val openSchoolImport = {
        if (BuildConfig.BUILD_TYPE == "demo") demoImportInfo = true
        else importLauncher.launch(Intent(context, NationalImportActivity::class.java))
    }
    if (demoImportInfo) {
        AlertDialog(
            onDismissRequest = { demoImportInfo = false },
            title = { Text("离线演示") },
            text = { Text("演示包内置样例课表，仅供预览界面效果。") },
            confirmButton = { TextButton(onClick = { demoImportInfo = false }) { Text("知道了") } },
        )
    }
    val isDemo = BuildConfig.BUILD_TYPE == "demo"
    // 首次启动：直接弹系统原生权限询问，不使用自制引导弹窗
    FirstLaunchPermissionEffect(
        enabled = state.bootstrapped && !state.settings.permissionGuideSeen,
        onFinished = viewModel::dismissPermissionGuide,
    )
    // 已改用「我的 → 使用教程（图文 PDF）」，取消旧版首次进入弹窗引导（避免与启动动画重叠干扰）
    val onboarding = OnboardingStep.Done
    var showSources by rememberSaveable { mutableStateOf(false) }
    var showRoommateImport by rememberSaveable { mutableStateOf(false) }
    var requestManualCourse by rememberSaveable { mutableStateOf(false) }
    val dismissGuide = { viewModel.finishOnboarding(); Unit }
    LaunchedEffect(state.bootstrapped, onboarding, state.selectedTab) {
        if (state.bootstrapped && onboarding == OnboardingStep.Agenda && state.selectedTab == DongdianTab.Day.ordinal) {
            viewModel.finishOnboarding()
        }
    }
    if (showSources) {
        ScheduleSourceSheet(
            demo = isDemo,
            guide = if (onboarding == OnboardingStep.Import) GuideMessage(
                if (isDemo) "先看看示例课表" else "选一种导入方式",
                if (isDemo) "打开示例就能继续看日程。" else "如果教务进不去，可以用室友发来的口令或文件。",
                "跳过引导", dismissGuide,
            ) else null,
            dismiss = { showSources = false },
            openSchool = {
                showSources = false
                openSchoolImport()
            },
            openRoommate = {
                showSources = false
                showRoommateImport = true
            },
            addCourse = {
                showSources = false
                requestManualCourse = true
                viewModel.setTab(DongdianTab.Courses.ordinal)
            },
            useDemo = {
                showSources = false
                viewModel.advanceOnboarding()
            },
        )
    }
    if (showRoommateImport) ScheduleReceiveDialog(viewModel) { showRoommateImport = false }

    val tabStateHolder = rememberSaveableStateHolder()
    val backdrop = rememberLayerBackdrop()
    // 画布排课模式：底栏让位，否则会压住底部的排课表单（demo 也是这么处理的）
    var arrangeActive by remember { mutableStateOf(false) }
    var toolRoute by remember { mutableStateOf<CampusToolRoute?>(null) }
    // 日程页的待办/备考全屏二级页面同样需要收起底栏
    var dayOverlay by remember { mutableStateOf(false) }
    // 课程页的备考详情/编辑全屏二级页面同样需要收起底栏
    var courseOverlay by remember { mutableStateOf(false) }
    // 「我的」进入二级设置页时为全屏内容，隐藏底栏
    var profileNested by remember { mutableStateOf(false) }
    var showStats by rememberSaveable { mutableStateOf(false) }

    val guideVisible = state.bootstrapped && !showSources && !showRoommateImport && !demoImportInfo &&
        toolRoute == null && !showStats && state.widgetCourseKey == null && state.noteCourseRequested == null
    val importGuide = if (guideVisible && onboarding == OnboardingStep.Import) GuideMessage(
        "先加一份课表", "点「导入课表」，选一种适合你的方式。",
        "跳过", dismissGuide,
    ) else null
    val agendaGuide = if (guideVisible && onboarding == OnboardingStep.Agenda &&
        state.selectedTab == DongdianTab.Courses.ordinal) GuideMessage(
        "看今日日程", "今天的课、待办和备考都在「日程」。",
        "跳过", dismissGuide,
    ) else null

    Box(
        Modifier
            .fillMaxSize()
            .background(appBackground()),
        contentAlignment = Alignment.Center,
    ) {
      // 平板等大屏：背景铺满全屏，交互内容限宽居中（手机宽度小于上限时行为不变）
      Box(
          Modifier
              .fillMaxHeight()
              .widthIn(max = MaxContentWidth)
              .fillMaxWidth()
      ) {
        // 内容注册为玻璃折射源：底栏实时折射滚动的课程卡片
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
        ) {
            AnimatedContent(
                targetState = state.selectedTab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
                label = "tab",
            ) { tab ->
                tabStateHolder.SaveableStateProvider(tab) {
                    CompositionLocalProvider(
                        LocalPageActive provides (tab == state.selectedTab && toolRoute == null),
                        LocalArrangeMode provides { on: Boolean -> arrangeActive = on },
                    ) {
                    when (DongdianTab.entries[tab]) {
                        DongdianTab.Courses -> ScheduleScreen(
                            viewModel, campus, weather,
                            onImport = { showSources = true },
                            importGuide = importGuide,
                            requestManualCourse = requestManualCourse,
                            onManualRequestHandled = { requestManualCourse = false },
                            onOverlayChange = { courseOverlay = it },
                        )
                        DongdianTab.Day -> DayScreen(
                            campus, viewModel,
                            onFocus = { toolRoute = CampusToolRoute(CampusTool.Focus, it) },
                            onListOverlayChange = { dayOverlay = it },
                        )
                        DongdianTab.Tools -> ToolsTabScreen(viewModel) { route ->
                            when (route.tool) {
                                CampusTool.Stats -> showStats = true
                                else -> toolRoute = route
                            }
                        }
                        DongdianTab.Profile -> ProfileScreen(
                            viewModel, openSchoolImport,
                            onNestedChange = { profileNested = it },
                        ) { toolRoute = it }
                    }
                    }
                }
            }
        }

        // 排课模式：返回键先退出排课，而不是退出应用
        BackHandler(enabled = arrangeActive) { arrangeActive = false }

        // 主界面防误触：2 秒内连续两次返回才退出应用
        var lastBackAt by remember { mutableStateOf(0L) }
        BackHandler(enabled = toolRoute == null && !showStats && !profileNested && !arrangeActive && !dayOverlay && !courseOverlay) {
            val now = System.currentTimeMillis()
            if (now - lastBackAt in 1L..2000L) {
                (context as? Activity)?.finish()
            } else {
                lastBackAt = now
                Toast.makeText(context, "再按一次退出电院", Toast.LENGTH_SHORT).show()
            }
        }

        // 工具子页面：应用内全屏层（不再使用 Dialog）
        // 使用 Dialog 会独占一个窗口，底部 tab 被遮挡、返回键行为也不受主界面控制。
        BackHandler(enabled = toolRoute != null) { toolRoute = null }
        toolRoute?.let { route ->
            Box(Modifier.fillMaxSize()) {
                CampusToolDialog(route, state.settings.comprehensiveParams, viewModel) { toolRoute = null }
            }
        }

        // 课表统计全屏覆盖层：必须绘制在标签内容之上，否则会被课表/工具箱页盖住
        BackHandler(enabled = showStats) { showStats = false }
        if (showStats) {
            com.fengkao.timetable.ui.discover.DiscoverScreen(viewModel, onBack = { showStats = false })
        }

        // 排课模式收起底栏：底部整块让给排课表单，避免两张卡叠在一起
        // 工具子页面 / 课表统计为全屏层，不需要底栏，避免压住内容
        androidx.compose.animation.AnimatedVisibility(
            visible = !arrangeActive && toolRoute == null && !showStats && !profileNested && !dayOverlay && !courseOverlay,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            GlassBottomBar(
                selected = state.selectedTab,
                onTabSelected = { tab ->
                    // 子工具打开时点 tab：先关闭子页面，再切换，避免子页面盖住新 tab
                    toolRoute = null
                    viewModel.setTab(tab)
                },
                agendaGuide = agendaGuide,
                backdrop = backdrop,
                profileHasUpdate = update.info != null,
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 10.dp),
            )
        }
      }
    }

}

/**
 * 液态玻璃底栏（AndroidLiquidGlass 官方 LiquidBottomTabs 交互）：
 * - 药丸可随手指在选项间无极拖动，松手回弹到最近档位，边缘经过时 lens 色散折射
 * - 手指按下时整体微微放大，药丸带阻尼压缩 + 速度挤压形变
 * - 高光跟随手指位置（AGSL 镜面反射）
 */
@Composable
private fun GlassBottomBar(
    selected: Int,
    onTabSelected: (Int) -> Unit,
    agendaGuide: GuideMessage?,
    backdrop: Backdrop,
    profileHasUpdate: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val tabsBackdrop = rememberLayerBackdrop()
    val barBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / TabsCount
        }

        // 边缘挤压位移：药丸拖到边缘时整体内容被轻微“推挤”
        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selected.toFloat(),
                valueRange = 0f..(TabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 61.5f / 56f, // 按压放大约 1.1 倍（用户要求再降 50%）
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, TabsCount - 1)
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                    onTabSelected(targetIndex)
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (TabsCount - 1).toFloat())
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                },
            )
        }
        // 外部（点击 tab）驱动的选择同步：首次直接落位，之后带弹性动画
        var firstSync by remember { mutableStateOf(true) }
        LaunchedEffect(selected) {
            if (firstSync) {
                firstSync = false
                dampedDragAnimation.updateValue(selected.toFloat())
            } else {
                dampedDragAnimation.animateToValue(selected.toFloat())
            }
        }
        // 镜面高光：高光中心始终跟随药丸当前位置
        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(animationScope = animationScope, position = { size, offset ->
                Offset(
                    if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                    else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset,
                    size.height / 2f,
                )
            })
        }
        // 拖动经过时按压缩放系数提供给 tab 内容
        val tabPressScale = { lerp(1f, 1.1f, dampedDragAnimation.pressProgress) }
        // 手指按在底栏任意位置时整体微微放大
        val barPress = remember { Animatable(0f) }

        CompositionLocalProvider(LocalTabPressScale provides tabPressScale) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(BarHeight)
                .graphicsLayer {
                    val s = 1f + 0.015f * barPress.value
                    scaleX = s
                    scaleY = s
                }
                .pointerInput(animationScope) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        animationScope.launch { barPress.animateTo(1f, spring(1f, 500f, 0.001f)) }
                        waitForUpOrCancellation(PointerEventPass.Initial)
                        animationScope.launch { barPress.animateTo(0f, spring(0.8f, 320f, 0.001f)) }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
                // 1) 隐藏的品牌色内容层：被药丸折射后，选中项呈现品牌色
                Row(
                    Modifier
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer {
                            translationX = panelOffset
                            colorFilter = ColorFilter.tint(Color(0xFF4E6EF2))
                        }
                        .padding(horizontal = 4.dp)
                        .fillMaxWidth()
                        .height(PillHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DongdianTab.entries.forEach { tab ->
                        TabContent(tab.icon, tab.title, BrandGreen, Modifier.weight(1f))
                    }
                }

                // 2) 玻璃底板：统一 LiquidGlassSurface（Chrome 层）；onSurface 三层动态遮罩
                Row(
                    Modifier
                        .graphicsLayer { translationX = panelOffset }
                        .layerBackdrop(barBackdrop)
                        .liquidGlassSurface(
                            backdrop = backdrop,
                            elevation = GlassElevation.Chrome,
                            lensDp = 26.dp,
                            chromatic = true,
                            pressProgress = { dampedDragAnimation.pressProgress },
                            onSurface = {
                                // ① 滚动联动基础遮罩
                                drawRect(
                                    BarScrim.copy(
                                        alpha = BarScrim.alpha + 0.18f * GlassBarState.scrimBoost
                                    )
                                )
                                // ② 分区渲染：中心 80% 内容区垫层，边缘 10% 通透
                                drawRect(
                                    Brush.horizontalGradient(
                                        listOf(
                                            BarCenterVeil.copy(alpha = 0f),
                                            BarCenterVeil,
                                            BarCenterVeil,
                                            BarCenterVeil.copy(alpha = 0f),
                                        ),
                                        startX = 0f,
                                        endX = size.width,
                                    )
                                )
                                // ③ 顶缘 1~2dp 高光条
                                drawRect(
                                    Brush.verticalGradient(
                                        listOf(BarTopGlint, Color.Transparent),
                                        startY = 0f,
                                        endY = 2f.dp.toPx(),
                                    )
                                )
                            },
                        )
                        .then(interactiveHighlight.modifier)
                        .height(BarHeight)
                        .fillMaxWidth(),
                ) {}

                // 3) 可见 tab 文字（可点击），绘制在玻璃板之上
                Row(
                    Modifier
                        .graphicsLayer { translationX = panelOffset }
                        .height(BarHeight)
                        .fillMaxWidth()
                        .padding(4f.dp)
                        .selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DongdianTab.entries.forEach { tab ->
                        SelectableTab(
                            tab, selected == tab.ordinal, onTabSelected, Modifier.weight(1f),
                            guide = agendaGuide.takeIf { tab == DongdianTab.Day },
                            showDot = profileHasUpdate && tab == DongdianTab.Profile,
                        )
                    }
                }

                // 3) 可拖动放大镜药丸：lens 色散折射 + 按压压缩 + 速度形变
                Box(
                    Modifier
                        .padding(horizontal = 4f.dp)
                        .graphicsLayer {
                            translationX =
                                if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                                else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                        }
                        .then(interactiveHighlight.gestureModifier)
                        .then(dampedDragAnimation.modifier)
                        .drawBackdrop(
                            // 场景 + 底栏自身 + 品牌色内容层：透过药丸能看到底栏边缘被折射"缩小"
                            backdrop = rememberCombinedBackdrop(backdrop, barBackdrop, tabsBackdrop),
                            shape = { Capsule() },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                lens(
                                    10f.dp.toPx() * progress,
                                    14f.dp.toPx() * progress,
                                    chromaticAberration = true
                                )
                            },
                            highlight = {
                                val progress = dampedDragAnimation.pressProgress
                                Highlight.Default.copy(alpha = progress)
                            },
                            shadow = {
                                val progress = dampedDragAnimation.pressProgress
                                Shadow(alpha = progress)
                            },
                            innerShadow = {
                                val progress = dampedDragAnimation.pressProgress
                                InnerShadow(
                                    radius = 8f.dp * progress,
                                    alpha = progress
                                )
                            },
                            layerBlock = {
                                scaleX = dampedDragAnimation.scaleX
                                scaleY = dampedDragAnimation.scaleY
                                val velocity = dampedDragAnimation.velocity / 10f
                                scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                                scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                            },
                            onDrawSurface = {
                                val progress = dampedDragAnimation.pressProgress
                                // 底栏自身的奶白层已在折射背景中，这里只补极薄的一层
                                drawRect(
                                    Color.White.copy(alpha = 0.05f),
                                    alpha = 1f - progress
                                )
                                drawRect(Color.Black.copy(alpha = 0.03f * progress))
                            },
                        )
                        .height(PillHeight)
                        .fillMaxWidth(1f / TabsCount)
                )
            }
        }
    }
}

/** 底栏 tab 内容（隐藏层与可见层共用，保证折射对位） */
@Composable
private fun TabContent(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    showDot: Boolean = false,
) {
    val pressScale = LocalTabPressScale.current
    Column(
        modifier.fillMaxSize().graphicsLayer {
            val scale = pressScale()
            scaleX = scale
            scaleY = scale
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(23.dp))
            if (showDot) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(7.dp)
                        .background(Color(0xFFE11D48), androidx.compose.foundation.shape.CircleShape)
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = 11.sp, color = tint, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SelectableTab(
    tab: DongdianTab,
    selected: Boolean,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    guide: GuideMessage? = null,
    showDot: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val background = if (selected) GlassSelectedColor.copy(alpha = 0.78f) else Color.Transparent
    GuideAnchor(guide, modifier, preferAbove = true) { target ->
        TabContent(
            tab.icon,
            tab.title,
            if (selected) BrandGreen else InkMid,
            target.background(background, RoundedCornerShape(30.dp))
                .selectable(selected, interactionSource = interaction, indication = null, role = Role.Tab) {
                    onSelected(tab.ordinal)
                },
            showDot = showDot,
        )
    }
}

/** 解析教务导入页回传的学年/学期（extra key 与原导入链路保持一致）。 */
private fun importedTermFromResult(data: Intent?): TermSpec? {
    val year = data?.getIntExtra("dongdian_year", 0) ?: return null
    val term = data.getIntExtra("dongdian_term", 0)
    if (year !in 2000..2099 || term !in 1..3) return null
    return TermSpec(year, term)
}
