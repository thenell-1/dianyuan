package com.fengkao.timetable.data.local

import android.content.Context

/**
 * 首页每日励志短句。
 *
 * 采用「洗牌牌堆」：一轮内不重复，全部展示完后再重新洗牌，并避免新牌堆第一句与上一句重复。
 * 牌堆状态持久化在 SharedPreferences，重启应用也不会从同一句开始。
 */
internal object MotivationalQuotes {
    private const val PREFS = "quote_deck"
    private const val KEY_REMAINING = "remaining"
    private const val KEY_LAST = "last"

    private val quotes = listOf(
        // 中文短句：不超过 14 字，保证首页完整显示不被省略
        "慢慢来，比较快。",
        "先完成，再完美。",
        "今天也要全力以赴。",
        "别急，你在变好。",
        "行动治愈焦虑。",
        "每一步都算数。",
        "与其仰望，不如出发。",
        "今天的努力，是明天的底气。",
        "专注当下，答案在路上。",
        "把日子过得滚烫一点。",
        "允许慢，但别停下。",
        "热爱可抵岁月漫长。",
        "把喜欢的事做到极致。",
        "自律给你真正的自由。",
        "读书让你有更多选择。",
        "别怕慢，只怕原地站。",
        "心之所向，素履以往。",
        "努力真的会有回声。",
        "时间花在哪，花开在哪。",
        "与其抱怨，不如点灯。",
        "保持热爱，奔赴山海。",
        "认真听，认真做。",
        "今天多学一点。",
        "把大目标拆成小事。",
        "现在就开始，别等。",
        "你正在成为更好的自己。",
        "坚持在悄悄拉开差距。",
        "每一次早起都是伏笔。",
        "去做，别只想。",
        "慢一点，也没关系。",
        "优秀是长期的结果。",
        "不发光，也要温暖。",
        "把今天过好。",
        "出发，就是答案。",
        "你的努力，终有回响。",
        "别让犹豫偷走时间。",
        "认真的人，运气不差。",
        "一点点，也是进步。",
        "先开始，再变好。",
        "把小事做到极致。",
        // 英文短句：不超过 48 字符
        "The best time to start is now.",
        "Small steps every day.",
        "Believe you can.",
        "Progress, not perfection.",
        "Your only limit is you.",
        "Dream big. Start small. Act now.",
        "Don't watch the clock. Keep going.",
        "It's never too late.",
        "Fall seven times, stand up eight.",
        "Stay hungry, stay foolish.",
        "Work hard in silence.",
        "Start before you're ready.",
        "Keep going, keep growing.",
        "Little by little.",
        "Make today count.",
    )

    fun next(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getInt(KEY_LAST, -1)
        val deck = prefs.getString(KEY_REMAINING, null)
            ?.split(',')
            ?.mapNotNull(String::toIntOrNull)
            ?.filter { it in quotes.indices }
            ?.toMutableList()
            ?: mutableListOf()

        if (deck.isEmpty()) {
            deck.addAll(quotes.indices.filter { it != last }.shuffled())
        }
        val index = deck.removeAt(0)
        prefs.edit()
            .putString(KEY_REMAINING, deck.joinToString(","))
            .putInt(KEY_LAST, index)
            .apply()
        return quotes[index]
    }
}
