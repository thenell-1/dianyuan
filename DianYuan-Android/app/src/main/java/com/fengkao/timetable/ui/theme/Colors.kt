package com.fengkao.timetable.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color

// ---------------- 柔釉皮肤（12 套，浅/深各一套自动派生） ----------------

/**
 * 一套「柔釉」皮肤：只声明画布色相与强调色相，其余层级色按固定明度阶梯派生。
 * 好处是 12 套皮肤不必手写 24 组十六进制值，正文/次级文字的对比度由明度保证，
 * 不会出现浅釉背景下灰字读不清的情况。
 */
data class SkinSpec(
    val id: String,
    val name: String,
    /** 画布色相（背景、卡片、玻璃底） */
    val hue: Float,
    /** 强调色相（按钮、选中态、进度） */
    val accentHue: Float = hue,
    /** 画布饱和度系数，越小越接近月白那种极淡的釉色 */
    val canvasSat: Float = 1f,
)

/** 12 套柔釉皮肤；首项为默认「海盐薄荷」。 */
val Skins: List<SkinSpec> = listOf(
    SkinSpec("salt-mint", "海盐薄荷", 168f, 172f),
    SkinSpec("sakura", "樱花奶油", 340f, 344f),
    SkinSpec("matcha", "抹茶拿铁", 108f, 142f),
    SkinSpec("haze-blue", "雾霾蓝", 212f, 214f),
    SkinSpec("caramel", "焦糖布丁", 32f, 26f),
    SkinSpec("grape", "葡萄气泡", 268f, 272f),
    SkinSpec("peach", "蜜桃乌龙", 12f, 8f),
    SkinSpec("pine", "松林夜色", 150f, 152f),
    SkinSpec("moon", "月白", 220f, 210f, canvasSat = 0.34f),
    SkinSpec("celadon", "青瓷", 186f, 190f),
    SkinSpec("sunset", "落日橘", 22f, 18f),
    SkinSpec("ink-jade", "墨玉", 200f, 205f, canvasSat = 0.7f),
)

val DefaultSkin: SkinSpec = Skins.first()

fun skinOf(id: String?): SkinSpec = Skins.firstOrNull { it.id == id } ?: DefaultSkin

// ---------------- 动态主题状态（TimetableTheme 按 system dark / 皮肤更新，全部组合期读取） ----------------
private var themeDark by mutableStateOf(false)
private var themeSkin by mutableStateOf(DefaultSkin)

/** 当前是否深色模式 */
val IsDark: Boolean get() = themeDark

/** 当前皮肤，供设置页展示「使用中」 */
val CurrentSkin: SkinSpec get() = themeSkin

fun updateThemeDark(dark: Boolean) {
    themeDark = dark
}

fun updateThemeSkin(id: String?) {
    themeSkin = skinOf(id)
}

private fun hsl(h: Float, s: Float, l: Float): Color =
    Color.hsl(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))

private val canvasSat: Float get() = themeSkin.canvasSat

// ---------------- 画布 / 卡片 ----------------
val SageBg: Color
    get() = if (themeDark) hsl(themeSkin.hue, 0.18f * canvasSat + 0.04f, 0.07f)
    else hsl(themeSkin.hue, 0.42f * canvasSat, 0.96f)

val CardWhite: Color
    get() = if (themeDark) hsl(themeSkin.hue, 0.14f * canvasSat + 0.03f, 0.13f)
    else hsl(themeSkin.hue, 0.30f * canvasSat, 0.995f)

val Hairline: Color
    get() = if (themeDark) Color.White.copy(alpha = 0.14f)
    else hsl(themeSkin.hue, 0.26f * canvasSat, 0.87f)

// ---------------- 文字（系统语义色：label / secondary / tertiary） ----------------
val InkDark: Color
    get() = if (themeDark) hsl(themeSkin.hue, 0.16f * canvasSat, 0.96f)
    else hsl(themeSkin.hue, 0.30f * canvasSat, 0.12f)

val InkMid: Color
    get() = if (themeDark) hsl(themeSkin.hue, 0.13f * canvasSat, 0.84f)
    else hsl(themeSkin.hue, 0.20f * canvasSat, 0.30f)

val InkGray: Color
    get() = if (themeDark) hsl(themeSkin.hue, 0.12f * canvasSat, 0.68f)
    else hsl(themeSkin.hue, 0.16f * canvasSat, 0.42f)

// 主强调色沿用原接口，组件在浅色与深色下各用一档。
val BrandGreen: Color
    get() = if (themeDark) hsl(themeSkin.accentHue, 0.78f, 0.73f)
    else hsl(themeSkin.accentHue, 0.66f, 0.44f)

val BrandGreenSoft: Color
    get() = if (themeDark) hsl(themeSkin.accentHue, 0.30f, 0.21f)
    else hsl(themeSkin.accentHue, 0.70f, 0.92f)

// ---------------- 玻璃材质分层（亮：白系；暗：深釉 tile 系） ----------------
val GlassSurfaceColor: Color
    get() = if (themeDark) hsl(themeSkin.hue, 0.16f * canvasSat + 0.04f, 0.15f).copy(alpha = 0.86f)
    else Color.White.copy(alpha = 0.65f)

val GlassControlColor: Color
    get() = if (themeDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.44f)

val GlassElevatedColor: Color
    get() = if (themeDark) hsl(themeSkin.hue, 0.14f * canvasSat + 0.04f, 0.18f)
    else Color.White.copy(alpha = 0.88f)

val GlassSelectedColor: Color
    get() = if (themeDark) hsl(themeSkin.accentHue, 0.30f, 0.28f)
    else hsl(themeSkin.accentHue, 0.62f, 0.90f)

val GlassEdge: Color
    get() = if (themeDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.86f)

val SheetColor: Color
    get() = if (themeDark) hsl(themeSkin.hue, 0.14f * canvasSat + 0.03f, 0.16f).copy(alpha = 0.97f)
    else Color.White.copy(alpha = 0.97f)

// 底栏遮罩：接近不透明的毛玻璃实底，避免滚动内容透过底栏形成「半截文字」观感（P2-04）
val BarScrim: Color get() = if (themeDark) Color(0xFF1B222C).copy(alpha = 0.94f) else Color(0xFFF8FBF9).copy(alpha = 0.94f)
val BarCenterVeil: Color get() = if (themeDark) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.30f)

/** 底栏顶缘高光条颜色（1~2dp，白 15%） */
val BarTopGlint: Color get() = if (themeDark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.15f)

/** 玻璃高光描边（三段：顶亮 / 中弱 / 底亮） */
fun glassRim(): Brush = if (themeDark)
    Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.34f),
            Color.White.copy(alpha = 0.08f),
            Color.White.copy(alpha = 0.22f),
        )
    )
else
    Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.95f),
            Color.White.copy(alpha = 0.25f),
            Color.White.copy(alpha = 0.55f),
        )
    )

/** 柔釉画布：四段同色相渐变，浅色像上了一层薄釉，深色像磨砂玻璃背光。 */
fun appBackground(): Brush = Brush.linearGradient(
    if (themeDark) listOf(
        hsl(themeSkin.hue, 0.16f * canvasSat + 0.04f, 0.13f),
        hsl(themeSkin.hue, 0.18f * canvasSat + 0.05f, 0.07f),
        hsl(themeSkin.hue, 0.15f * canvasSat + 0.04f, 0.16f),
    )
    else listOf(
        hsl(themeSkin.hue, 0.46f * canvasSat, 0.97f),
        hsl(themeSkin.hue, 0.52f * canvasSat, 0.905f),
        hsl(themeSkin.hue, 0.44f * canvasSat, 0.985f),
        hsl(themeSkin.hue, 0.50f * canvasSat, 0.915f),
    ),
)

/** Shared icon surfaces use the same solid brand color as the SVG. */
fun brandGradient(): Brush = SolidColor(BrandGreen)

// ---------------- 课程色（Apple 系统色降饱和 50%，明暗通用） ----------------
data class CoursePalette(
    val container: Color,
    val title: Color,
    val body: Color,
    val dot: Color,
)

/** 马卡龙色：淡色底 + 同色系深色字（参考 WakeUp 课程表配色） */
private fun macaron(h: Float) = CoursePalette(
    container = Color.hsl(h, 0.57f, 0.91f),
    title = Color.hsl(h, 0.33f, 0.22f),
    body = Color.hsl(h, 0.23f, 0.36f),
    dot = Color.hsl(h, 0.69f, 0.60f),
)

val CoursePalettes = listOf(212f, 153f, 27f, 257f, 337f, 185f, 45f, 226f, 112f, 293f, 3f, 172f).map { macaron(it) }

/**
 * 按学期课程表分配颜色：同一周内出现的两门不同课程绝不撞色（贪心选第一个不冲突色）。
 * 排序保证分配结果稳定，同名课跨页面/周次同色。
 */
fun paletteMapForCourses(courses: List<com.fengkao.timetable.data.model.CourseBlock>): Map<String, CoursePalette> {
    val byName = courses.groupBy { it.name }
    val result = linkedMapOf<String, CoursePalette>()
    byName.keys.sorted().forEach { name ->
        val weeks = byName[name]!!.fold(emptySet<Int>()) { a, b -> a + b.weeks }
        val used = mutableSetOf<Int>()
        result.forEach { (other, pal) ->
            val otherWeeks = byName[other]!!.fold(emptySet<Int>()) { a, b -> a + b.weeks }
            if (otherWeeks.intersect(weeks).isNotEmpty()) used += CoursePalettes.indexOf(pal)
        }
        val fallback = ((byName.keys.sorted().indexOf(name) % CoursePalettes.size) + CoursePalettes.size) % CoursePalettes.size
        val idx = (0 until CoursePalettes.size).firstOrNull { it !in used } ?: fallback
        result[name] = CoursePalettes[idx]
    }
    return result
}

/** 按索引直接取色（星期图例、环形图等固定顺序场景） */
fun paletteAt(index: Int): CoursePalette {
    val idx = ((index % CoursePalettes.size) + CoursePalettes.size) % CoursePalettes.size
    return CoursePalettes[idx]
}

/**
 * 为一批课程名分配互不相同的颜色（≤12 门时绝不撞色；超出按名排序循环）。
 * 排序保证同一门课在不同页面/周次颜色稳定。
 */
fun paletteMapFor(names: Collection<String>): Map<String, CoursePalette> =
    names.distinct().sorted().mapIndexed { i, n -> n to paletteAt(i) }.toMap()

fun paletteFor(name: String): CoursePalette {
    val idx = ((name.hashCode() % CoursePalettes.size) + CoursePalettes.size) % CoursePalettes.size
    return CoursePalettes[idx]
}
