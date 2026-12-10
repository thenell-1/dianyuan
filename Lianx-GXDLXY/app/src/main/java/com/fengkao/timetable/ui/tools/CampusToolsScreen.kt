package com.fengkao.timetable.ui.tools

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengkao.timetable.data.TermCalculator
import com.fengkao.timetable.data.comprehensive.ComprehensiveParams
import com.fengkao.timetable.ui.FloatingTabBarClearance
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.profile.SettingsPage
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.GlassSurfaceColor
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.theme.IsDark
import com.fengkao.timetable.ui.theme.glassRim

internal enum class CampusTool(val title: String, val subtitle: String, val icon: ImageVector, val hue: Float, val tag: String) {
    Pdf("Word / 图片转 PDF", "选文件或照片", Icons.Outlined.Description, 217f, "本机转换"),
    Meals("今天吃什么", "随机选一家", Icons.Outlined.Restaurant, 28f, "抽签"),
    Water("喝水提醒", "记录喝水，可设提醒", Icons.Outlined.WaterDrop, 198f, "课表联动"),
    Grade("综测计算", "德育·智育·发展 算总分等级", Icons.Outlined.Calculate, 152f, "综测"),
    Erke("二课成绩评级", "七类学分·4+2·等级换算", Icons.Outlined.EmojiEvents, 45f, "二课"),
    Tizhi("体测成绩评级", "七项成绩·等级·毕业风险", Icons.Outlined.DirectionsRun, 172f, "体测"),
    Photo("证件照压缩", "按大小或尺寸压缩", Icons.Outlined.Photo, 265f, "≤200KB"),
    Focus("番茄专注钟", "设置一段专注时间", Icons.Outlined.Timer, 342f, "专注计时"),
    GroupNotice("群消息提炼", "从群消息一键生成课表待办", Icons.Outlined.ChatBubbleOutline, 245f, "提炼"),
    Holiday("假期历", "法定节假日与调休一看便知", Icons.Outlined.EventAvailable, 245f, "日历"),
    Stats("课表统计", "课程异动与统计洞察", Icons.Outlined.Insights, 220f, "洞察"),
    DocBox("文件匣", "学校红头文件 · 常用规则", Icons.Outlined.FolderOpen, 15f, "文件"),
}

/** 工具箱网格的默认工具与顺序 */
internal val DEFAULT_GRID_TOOLS = listOf(
    CampusTool.Meals, CampusTool.Grade, CampusTool.Erke, CampusTool.Tizhi,
    CampusTool.Holiday, CampusTool.Stats, CampusTool.DocBox,
)

internal data class CampusToolRoute(val tool: CampusTool, val task: String? = null)

@Composable
internal fun ToolsTabScreen(
    viewModel: MainViewModel,
    openTool: (CampusToolRoute) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 13.dp, bottom = FloatingTabBarClearance),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("工具箱", color = InkDark, fontSize = 33.sp, fontWeight = FontWeight.Bold)
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0x1AEA8C1B)) {
                        Text(
                            "BETA",
                            color = Color(0xFFEA8C1B),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text("校园高频小工具 · 离线本机处理", color = InkGray, fontSize = 13.sp)
            }
        }
        item { CampusToolsScreen(openTool, state.settings.toolOrder) }
    }
}

@Composable
internal fun CampusToolsScreen(
    open: (CampusToolRoute) -> Unit,
    order: List<String> = emptyList(),
) {
    val context = LocalContext.current
    val todayCups = remember { CampusToolAlarms.glasses(context, TermCalculator.today()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 校园直达：教务系统入口
        CampusPortalCard(
            title = CampusWebLinks.JWXT_TITLE,
            subtitle = "查课表、成绩与考试安排",
            badge = "校内直达",
            icon = Icons.Outlined.AccountBalance,
            hue = 208f,
            modifier = Modifier.fillMaxWidth(),
        ) {
            CampusWebActivity.open(
                context = context,
                title = CampusWebLinks.JWXT_TITLE,
                url = CampusWebLinks.JWXT_URL,
                hint = CampusWebLinks.JWXT_HINT,
            )
        }

        // 暂隐藏入口（代码保留，后续可恢复）：Pdf(Word/图片转PDF) / Water(喝水) / Photo(证件照) / Focus(番茄)
        // 2-Column Apple Bento Grid：今天吃什么 / 综测计算
        val gridTools = remember(order) {
            if (order.isEmpty()) DEFAULT_GRID_TOOLS
            else {
                val byName = DEFAULT_GRID_TOOLS.associateBy { it.name }
                val ordered = order.mapNotNull { byName[it] }
                ordered + DEFAULT_GRID_TOOLS.filter { it !in ordered }
            }
        }
        gridTools.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { tool ->
                    val dynamicTag = if (tool == CampusTool.Water) "$todayCups/8 杯" else tool.tag
                    val fillFraction = if (tool == CampusTool.Water) (todayCups / 8f).coerceIn(0f, 1f) else 0f
                    CampusToolCard(tool, dynamicTag, fillFraction, Modifier.weight(1f)) {
                        open(CampusToolRoute(tool))
                    }
                }
            }
        }
    }
}

@Composable
private fun CampusPortalCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    hue: Float,
    modifier: Modifier,
    open: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .965f else 1f, label = "校园直达卡片")
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(22.dp)
    val badgeBg = Color.hsl(hue, if (IsDark) .36f else .58f, if (IsDark) .25f else .92f)
    val accent = Color.hsl(hue, .70f, if (IsDark) .78f else .35f)

    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(GlassSurfaceColor)
            .border(1.dp, glassRim(), shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                open()
            }
            .height(124.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).background(badgeBg, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = accent)
            }
            Text(
                badge,
                color = accent,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeBg)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = InkDark, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(subtitle, color = InkGray, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HeroDocWorkshopCard(open: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .975f else 1f, label = "文档工坊")
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(24.dp)
    val gradient = Brush.linearGradient(
        if (IsDark) listOf(Color(0xFF1D4ED8), Color(0xFF2563EB), Color(0xFF1E3A8A))
        else listOf(Color(0xFF2563EB), Color(0xFF3B82F6), Color(0xFF60A5FA)),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(gradient)
            .border(1.dp, Color.White.copy(alpha = 0.25f), shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                open()
            }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "选 Word 文件或照片",
                    color = Color.White,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.20f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
                Text("Word / 图片转 PDF", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("支持 .docx 报告预览导出与多图 A4 扫描", color = Color(0xFFDBEAFE), fontSize = 12.sp)
            }
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Description, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black.copy(alpha = 0.16f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("纯本机排版引擎 · 飞行模式可用", color = Color.White.copy(alpha = 0.92f), fontSize = 11.5.sp)
            Text("立即使用 ›", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CampusToolCard(
    tool: CampusTool,
    badgeLabel: String,
    waterFill: Float,
    modifier: Modifier,
    open: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .965f else 1f, label = "工具卡片")
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(22.dp)
    val badgeBg = Color.hsl(tool.hue, if (IsDark) .34f else .55f, if (IsDark) .25f else .92f)
    val accent = Color.hsl(tool.hue, .68f, if (IsDark) .76f else .36f)

    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(GlassSurfaceColor)
            .border(1.dp, glassRim(), shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                open()
            }
            .height(132.dp),
    ) {
        if (waterFill > 0f) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(waterFill)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF38BDF8).copy(alpha = 0.16f), Color(0xFF0284C7).copy(alpha = 0.24f)),
                        ),
                    ),
            )
        }
        Column(
            Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).background(badgeBg, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(tool.icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = accent)
                }
                Text(
                    badgeLabel,
                    color = accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tool.title, color = InkDark, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(tool.subtitle, color = InkGray, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun WideFocusCard(open: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .975f else 1f, label = "专注卡片")
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(20.dp)
    val badgeBg = Color.hsl(342f, if (IsDark) .34f else .55f, if (IsDark) .25f else .92f)
    val accent = Color.hsl(342f, .68f, if (IsDark) .76f else .42f)

    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(GlassSurfaceColor)
            .border(1.dp, glassRim(), shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                open()
            }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(38.dp).background(badgeBg, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Timer, contentDescription = null, modifier = Modifier.size(20.dp), tint = accent)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("番茄专注钟", color = InkDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("可计时，也可从日程待办直接开始专注", color = InkGray, fontSize = 12.sp)
        }
        Text("开始 ›", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BetaDisclaimer() {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0x1AEA8C1B),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "BETA",
                color = Color(0xFFEA8C1B),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(Color(0x33EA8C1B), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("非校方计算，结果仅供参考", color = InkGray, fontSize = 11.sp)
        }
    }
}

@Composable
internal fun CampusToolDialog(
    route: CampusToolRoute,
    params: ComprehensiveParams,
    viewModel: MainViewModel,
    dismiss: () -> Unit,
) {
    // 应用内页面层：由 MainScaffold 负责返回键与底部导航，不再使用 Dialog 独占窗口。
    val toolContext = LocalContext.current
    SettingsPage(
        title = route.tool.title,
        onBack = dismiss,
        trailing = {
            val openRules: (() -> Unit)? = when (route.tool) {
                CampusTool.Tizhi -> ({ openTizhiRules(toolContext) })
                CampusTool.Erke -> ({ openErkeRules(toolContext) })
                CampusTool.Grade -> ({ openComprehensiveRules(toolContext) })
                else -> null
            }
            openRules?.let { onClick ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = BrandGreen.copy(alpha = 0.12f),
                    modifier = Modifier.clickable { onClick() },
                ) {
                    Text(
                        "详情/细则",
                        color = InkDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        },
    ) {
        if (route.tool == CampusTool.Grade || route.tool == CampusTool.Erke || route.tool == CampusTool.Tizhi) {
            BetaDisclaimer()
        }
        when (route.tool) {
            CampusTool.Pdf -> DocWorkshopScreen()
            CampusTool.Meals -> MealPickerScreen()
            CampusTool.Water -> HydrationScreen()
            CampusTool.Focus -> FocusTimerScreen(route.task)
            CampusTool.Photo -> PhotoCompressionScreen()
            CampusTool.Grade -> ComprehensiveScoreScreen(params)
            CampusTool.Erke -> ErkeGradeScreen()
            CampusTool.Tizhi -> TizhiGradeScreen(viewModel)
            CampusTool.DocBox -> DocBoxScreen()
            // 群消息提炼已下线：入口已移除，保留枚举以恢复；此分支不会被触达
            CampusTool.GroupNotice -> Unit
            CampusTool.Holiday -> HolidayCalendarScreen(viewModel)
            CampusTool.Stats -> Unit
        }
    }
}
