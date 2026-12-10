package com.fengkao.timetable.ui.tools

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fengkao.timetable.ui.glass.GlassCard
import com.fengkao.timetable.ui.profile.SettingsSection
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.GlassSurfaceColor
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkGray
import com.fengkao.timetable.ui.theme.glassRim
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.random.Random
import kotlinx.coroutines.launch

@Serializable
internal data class Meal(val name: String, val category: String, val price: Int, val taste: String)

internal fun pickMeal(meals: List<Meal>, recent: List<String>, random: Random = Random.Default): Meal? =
    meals.filterNot { it.name in recent }.ifEmpty { meals }.randomOrNull(random)

internal fun classroomGroups(names: List<String>, count: Int, random: Random = Random.Default): List<List<String>> =
    if (names.isEmpty()) emptyList() else {
        val groups = count.coerceIn(1, names.size)
        names.shuffled(random).withIndex().groupBy({ it.index % groups }, { it.value }).values.toList()
    }

private val serializer = ListSerializer(Meal.serializer())
private class MealPickerStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("campus_meals", Context.MODE_PRIVATE)
    fun meals(): List<Meal> = runCatching {
        val raw = prefs.getString("menu", null) ?: context.assets.open("campus_meal_samples.json").bufferedReader().use { it.readText() }
        Json.decodeFromString(serializer, raw)
    }.getOrDefault(emptyList())

    fun save(meals: List<Meal>) {
        prefs.edit().putString("menu", Json.encodeToString(serializer, meals)).apply()
    }
    fun recent(): List<String> = prefs.getString("recent", "").orEmpty().split('\n').filter { it.isNotBlank() }
    fun saveRecent(recent: List<String>) { prefs.edit().putString("recent", recent.joinToString("\n")).apply() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MealPickerScreen() {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    val store = remember { MealPickerStore(context) }
    var meals by remember { mutableStateOf(store.meals()) }
    var recent by remember { mutableStateOf(store.recent()) }
    var mode by rememberSaveable { mutableStateOf("吃饭") }
    var category by rememberSaveable { mutableStateOf("不限") }
    var taste by rememberSaveable { mutableStateOf("不限") }
    var budget by rememberSaveable { mutableStateOf("不限") }
    var exclude by rememberSaveable { mutableStateOf(true) }
    var picked by remember { mutableStateOf<Meal?>(null) }
    var turning by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(false) }
    val flip = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val categories = listOf("食堂", "外卖", "饭店")
    val tastes = listOf("清淡", "家常", "辣")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("吃饭", "抽签", "分组").forEach { text ->
            FilterChip(mode == text, { mode = text }, { Text(text) })
        }
    }
    if (mode != "吃饭") {
        RandomNames(mode)
        return
    }
    SettingsSection {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MealChips(listOf("不限") + categories, category) { category = it }
            MealChips(listOf("不限", "15元内", "25元内", "40元内"), budget) { budget = it }
            MealChips(listOf("不限") + tastes, taste) { taste = it }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("避开最近抽过的餐食", Modifier.weight(1f))
                Switch(exclude, { exclude = it })
            }
        }
    }
    val cap = budget.substringBefore("元").toIntOrNull() ?: Int.MAX_VALUE
    val candidates = meals.filter { (category == "不限" || it.category == category) &&
        (taste == "不限" || it.taste == taste) && it.price <= cap }

    // Apple Wallet stacked 3D flip card
    Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp), contentAlignment = Alignment.BottomCenter) {
        val backShape = RoundedCornerShape(24.dp)
        Box(
            Modifier
                .fillMaxWidth(0.86f)
                .height(48.dp)
                .offset(y = 12.dp)
                .clip(backShape)
                .background(GlassSurfaceColor.copy(alpha = 0.45f))
                .border(1.dp, glassRim(), backShape),
        )
        Box(
            Modifier
                .fillMaxWidth(0.93f)
                .height(48.dp)
                .offset(y = 6.dp)
                .clip(backShape)
                .background(GlassSurfaceColor.copy(alpha = 0.68f))
                .border(1.dp, glassRim(), backShape),
        )
        GlassCard(Modifier.fillMaxWidth().graphicsLayer {
            rotationY = flip.value
            cameraDistance = 14f * density
        }) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("🍁 电院美食卡", color = InkGray, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Text(if (exclude) "已避开最近 3 次" else "全量随机", color = InkGray, fontSize = 11.sp)
                }
                Text(picked?.name ?: "翻一张今天的菜单", color = InkDark, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                picked?.let { meal ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "约 ¥${meal.price}",
                            color = Color(0xFFD97706),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFFF59E0B).copy(alpha = 0.15f))
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                        Text(
                            "${meal.category} · ${meal.taste}",
                            color = BrandGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(BrandGreen.copy(alpha = 0.13f))
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (candidates.isEmpty()) Text("当前筛选没有可选餐食。", color = InkGray)
            Button(
                enabled = candidates.isNotEmpty() && !turning,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = CircleShape,
                onClick = {
                    turning = true
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch {
                        try {
                            flip.animateTo(88f, tween(150))
                            picked = pickMeal(candidates, if (exclude) recent else emptyList())
                            picked?.let {
                                recent = (listOf(it.name) + recent).distinct().take(3)
                                store.saveRecent(recent)
                            }
                            flip.snapTo(-88f)
                            flip.animateTo(0f, tween(210))
                        } finally {
                            turning = false
                        }
                    }
                },
            ) { Text("✨ 翻一张看看吃啥", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                picked?.let { meal ->
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(
                                Intent.EXTRA_TEXT, "电院美食安利｜${meal.name} · ${meal.category} · 约 ¥${meal.price} · ${meal.taste}")
                            context.startActivity(Intent.createChooser(intent, "分享美食安利"))
                        },
                    ) { Text("分享美食安利") }
                }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    onClick = { edit = true },
                ) { Text("编辑菜单 (${meals.size})") }
            }
    }
    if (edit) MealEditor(meals, categories, tastes, { meals = it; store.save(it) }, { edit = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealChips(choices: List<String>, selected: String, select: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        choices.forEach { label -> FilterChip(selected == label, { select(label) }, { Text(label) }) }
    }
}

@Composable
private fun MealEditor(meals: List<Meal>, categories: List<String>, tastes: List<String>, save: (List<Meal>) -> Unit, close: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(categories.first()) }
    var taste by remember { mutableStateOf(tastes.first()) }
    var replacing by remember { mutableStateOf<Meal?>(null) }
    val amount = price.toIntOrNull()
    AlertDialog(onDismissRequest = close, title = { Text("编辑本地菜单") },
        text = {
            Column(Modifier.heightIn(max = 425.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(name, { if (it.length <= 45) name = it }, singleLine = true, label = { Text("餐食／店名") })
                OutlinedTextField(price, { if (it.length <= 4) price = it }, singleLine = true, label = { Text("价格（元）") })
                MealChips(categories, category) { category = it }
                MealChips(tastes, taste) { taste = it }
                meals.forEach { meal ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${meal.name} · ¥${meal.price}", Modifier.weight(1f))
                        TextButton(onClick = { replacing = meal; name = meal.name; price = meal.price.toString(); category = meal.category; taste = meal.taste }) { Text("编辑") }
                        TextButton(onClick = { save(meals - meal); if (replacing == meal) replacing = null }) { Text("移除") }
                    }
                }
            }
        }, confirmButton = {
            TextButton(enabled = name.isNotBlank() && amount != null && amount in 0..9999 && (meals.size < 150 || replacing != null),
                onClick = {
                    val meal = Meal(name.trim().replace('\n', ' '), category, checkNotNull(amount), taste)
                    save((meals.filterNot { it == replacing } + meal).distinct())
                    name = ""; price = ""; replacing = null
                }) { Text(if (replacing == null) "添加餐食" else "保存修改") }
        }, dismissButton = { TextButton(onClick = close) { Text("完成") } })
}

@Composable
private fun RandomNames(mode: String) {
    val haptics = LocalHapticFeedback.current
    var names by rememberSaveable { mutableStateOf("") }
    var groupCount by rememberSaveable { mutableStateOf("2") }
    var result by remember { mutableStateOf("") }
    val pool = names.split(Regex("[,，、\\n]+")).map(String::trim).filter(String::isNotBlank).distinct().take(300)
    OutlinedTextField(names, { if (it.length <= 10_000) names = it }, Modifier.fillMaxWidth(),
        label = { Text("名单或签项，每行一个") }, minLines = 3, maxLines = 6)
    if (mode == "分组") OutlinedTextField(groupCount, { if (it.length <= 2) groupCount = it }, label = { Text("组数") })
    Button(enabled = pool.isNotEmpty() && (mode != "分组" || (groupCount.toIntOrNull() ?: 0) in 2..minOf(99, pool.size)), onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        result = if (mode == "抽签") pool.random()
        else classroomGroups(pool, checkNotNull(groupCount.toIntOrNull())).mapIndexed { index, group ->
            "第 ${index + 1} 组 · ${group.joinToString("、")}"
        }.joinToString("\n")
    }) { Text(if (mode == "抽签") "随机抽取" else "随机分组") }
    if (result.isNotEmpty()) SettingsSection { Text(result, Modifier.padding(15.dp)) }
}
