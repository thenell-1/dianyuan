package com.fengkao.timetable.ui.tools

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengkao.timetable.data.comprehensive.ComprehensiveParams
import com.fengkao.timetable.ui.FloatingTabBarClearance
import com.fengkao.timetable.ui.MainViewModel
import com.fengkao.timetable.ui.profile.ComprehensiveParamsEditorDialog
import com.fengkao.timetable.ui.profile.SettingsPage
import com.fengkao.timetable.ui.profile.ToolOrderPage
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.GlassSurfaceColor
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.theme.InkMid
import com.fengkao.timetable.ui.theme.IsDark
import com.fengkao.timetable.ui.theme.glassRim

internal enum class CampusTool(val title: String, val subtitle: String, val icon: ImageVector, val hue: Float, val tag: String) {
    Meals("今天吃什么", "随机选一家", Icons.Outlined.Restaurant, 28f, "抽签"),
    Grade("综测计算", "德育·智育·发展 算总分等级", Icons.Outlined.Calculate, 152f, "综测"),
    Erke("二课成绩评级", "六类学分·4+2·等级换算", Icons.Outlined.EmojiEvents, 45f, "二课"),
    Tizhi("体测成绩评级", "七项成绩·等级·毕业风险", Icons.Outlined.DirectionsRun, 172f, "体测"),
    Focus("番茄专注钟", "设置一段专注时间", Icons.Outlined.Timer, 342f, "专注计时"),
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
    val context = LocalContext.current
    val settings = state.settings
    var editing by remember { mutableStateOf(false) }

    // 按用户排序重排默认工具；未出现在排序里的工具保持原相对顺序
    val ordered = remember(settings.toolOrder) {
        val order = settings.toolOrder
        if (order.isEmpty()) DEFAULT_GRID_TOOLS
        else DEFAULT_GRID_TOOLS.sortedBy { order.indexOf(it.name).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
    }
    fun pick(vararg tools: CampusTool): List<CampusTool> = ordered.filter { it in tools }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 13.dp, bottom = FloatingTabBarClearance),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("工具箱", color = InkDark, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("校园高频工具 · 部分功能需联网", color = InkGray, fontSize = 13.sp)
                }
                TextButton(onClick = { editing = !editing }) {
                    Text(if (editing) "完成" else "编辑", color = BrandGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (editing) {
            item { ToolOrderPage(settings, viewModel) }
        } else {
            val academic = pick(CampusTool.Grade, CampusTool.Erke, CampusTool.Tizhi, CampusTool.Stats)
            val life = pick(CampusTool.Meals, CampusTool.Holiday)
            val docs = pick(CampusTool.DocBox)

            // 教务系统：常用入口提级到工具箱最上方，紧接标题，不再压在最底部
            item {
                ToolRow(
                    title = CampusWebLinks.JWXT_TITLE,
                    subtitle = "查课表、成绩与考试安排 · 需联网登录",
                    icon = Icons.Outlined.AccountBalance,
                    hue = 208f,
                    tag = "教务直达",
                ) {
                    CampusWebActivity.open(
                        context = context,
                        title = CampusWebLinks.JWXT_TITLE,
                        url = CampusWebLinks.JWXT_URL,
                        hint = CampusWebLinks.JWXT_HINT,
                    )
                }
            }

            item { ToolGroupLabel("学业成绩") }
            academic.chunked(2).forEach { pair ->
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { tool ->
                            ToolSmallCard(
                                tool = tool,
                                badge = if (tool == CampusTool.Grade || tool == CampusTool.Erke || tool == CampusTool.Tizhi) "BETA" else tool.tag,
                                modifier = Modifier.weight(1f),
                            ) { openTool(CampusToolRoute(tool)) }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            if (life.isNotEmpty()) {
                item { ToolGroupLabel("校园生活") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        life.forEach { tool ->
                            ToolRow(tool) { openTool(CampusToolRoute(tool)) }
                        }
                    }
                }
            }

            if (docs.isNotEmpty()) {
                item { ToolGroupLabel("文档与效率") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        docs.forEach { tool ->
                            ToolRow(tool) { openTool(CampusToolRoute(tool)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolGroupLabel(text: String) {
    Text(
        text,
        color = InkGray,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

/** 学业工具小卡：图标 + 标题 + 副标题，一屏可见全部工具 */
@Composable
private fun ToolSmallCard(
    tool: CampusTool,
    badge: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .97f else 1f, label = "工具小卡")
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(18.dp)
    val badgeBg = Color.hsl(tool.hue, if (IsDark) .34f else .55f, if (IsDark) .25f else .92f)
    val accent = Color.hsl(tool.hue, .68f, if (IsDark) .76f else .36f)

    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(GlassSurfaceColor)
            .border(1.dp, glassRim(), shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).background(badgeBg, RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(tool.icon, contentDescription = null, modifier = Modifier.size(19.dp), tint = accent)
            }
            Spacer(Modifier.weight(1f))
            Text(
                badge,
                color = if (badge == "BETA") Color(0xFFEA8C1B) else accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (badge == "BETA") Color(0x1AEA8C1B) else badgeBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(tool.title, color = InkDark, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(tool.subtitle, color = InkGray, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 紧凑行：52dp 左右，图标 + 标题 + 副标题 + 箭头 */
@Composable
private fun ToolRow(tool: CampusTool, onClick: () -> Unit) {
    ToolRow(tool.title, tool.subtitle, tool.icon, tool.hue, tool.tag, onClick)
}

@Composable
private fun ToolRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    hue: Float,
    tag: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .98f else 1f, label = "工具行")
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(16.dp)
    val badgeBg = Color.hsl(hue, if (IsDark) .34f else .55f, if (IsDark) .25f else .92f)
    val accent = Color.hsl(hue, .68f, if (IsDark) .76f else .36f)

    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(GlassSurfaceColor)
            .border(1.dp, glassRim(), shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).background(badgeBg, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp), tint = accent)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, color = InkDark, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(subtitle, color = InkGray, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(tag, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(4.dp))
        Text("›", fontSize = 16.sp, color = InkGray)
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
    var showParams by remember { mutableStateOf(false) }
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
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // 综测规则参数从「我的」迁到综测工具页内
                if (route.tool == CampusTool.Grade) {
                    PillAction("规则参数") { showParams = true }
                }
                openRules?.let { onClick -> PillAction("详情/细则") { onClick() } }
            }
        },
    ) {
        if (route.tool == CampusTool.Grade || route.tool == CampusTool.Erke || route.tool == CampusTool.Tizhi) {
            BetaDisclaimer()
        }
        when (route.tool) {
            CampusTool.Meals -> MealPickerScreen()
            CampusTool.Focus -> FocusTimerScreen(route.task)
            CampusTool.Grade -> ComprehensiveScoreScreen(params)
            CampusTool.Erke -> ErkeGradeScreen()
            CampusTool.Tizhi -> TizhiGradeScreen(viewModel)
            CampusTool.DocBox -> DocBoxScreen()
            CampusTool.Holiday -> HolidayCalendarScreen(viewModel)
            CampusTool.Stats -> Unit
        }
    }
    if (showParams) {
        ComprehensiveParamsEditorDialog(params, { showParams = false }) {
            viewModel.setComprehensiveParams(it)
            showParams = false
        }
    }
}

@Composable
private fun PillAction(text: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = BrandGreen.copy(alpha = 0.12f),
        modifier = Modifier.clickable { onClick() },
    ) {
        Text(
            text,
            color = InkDark,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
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
