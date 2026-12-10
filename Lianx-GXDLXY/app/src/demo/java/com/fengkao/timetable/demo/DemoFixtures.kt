package com.fengkao.timetable.demo

import com.fengkao.timetable.data.model.CourseBlock
import com.fengkao.timetable.data.model.CourseNote
import com.fengkao.timetable.data.model.NoteKind
import java.time.LocalDate
import java.util.UUID

/**
 * 演示用虚构数据。
 *
 * 只存在于 .demo 变体：课程名、教师、教室都是编的，但结构照真实教学安排来
 * （同一门课一周两次、实验课连堂 3 节、上午满下午空），否则截图一眼假。
 */
object DemoFixtures {

    private fun course(
        name: String,
        place: String,
        teacher: String,
        day: Int,
        first: Int,
        last: Int,
        weeks: List<Int> = (1..16).toList(),
        weeksText: String = "1-16周",
    ) = CourseBlock(
        name = name,
        place = place,
        teacher = teacher,
        campus = "东北电力大学（演示）",
        dayOfWeek = day,
        startPeriod = first,
        endPeriod = last,
        weeks = weeks,
        weeksText = weeksText,
        className = "电气工程（演示班）",
    )

    /** 东北电力大学电气类课程（演示用），覆盖连堂实践和单双周。 */
    val courses: List<CourseBlock> = listOf(
        course("高等数学（上）", "明理楼 A-201", "陈立群", 1, 1, 2),
        course("大学英语（三）", "明理楼 B-305", "黄晓梅", 1, 3, 4),
        course("电力系统分析", "一教 302", "韦老师", 1, 6, 7),
        course("大学体育（三）", "北校区田径场", "李振华", 1, 8, 9),
        course("线性代数", "明理楼 A-203", "陈立群", 2, 1, 2),
        course("电机学实验", "电教 205", "韦老师", 2, 3, 5),
        course("思想道德与法治", "明理楼 C-101", "罗永红", 2, 6, 7),
        course("电力系统分析", "一教 302", "韦老师", 3, 1, 2),
        course("电机学", "电教 201", "覃老师", 3, 3, 4),
        course("大学物理（下）", "明理楼 B-207", "蒙志远", 3, 6, 7),
        course("自动控制原理", "一教 405", "韦老师", 4, 3, 5, (1..15 step 2).toList(), "1–15周（单周）"),
        course("形势与政策", "明理楼 C-102", "罗永红", 4, 6, 7),
        course("中国传统文化", "图书馆 报告厅", "梁文静", 4, 8, 9, (2..8).toList(), "2-8周"),
        course("大学物理（下）", "明理楼 B-207", "蒙志远", 5, 1, 2),
        course("线性代数", "明理楼 A-203", "陈立群", 5, 3, 4),
        course("大学英语（三）", "明理楼 B-305", "黄晓梅", 5, 6, 7),
        course("创新创业基础", "明理楼 C-201", "杨海波", 5, 9, 10, (3..12).toList(), "3-12周"),
    )

    fun notes(today: LocalDate, now: Long): List<CourseNote> {
        val remindAt = today.plusDays(1).atTime(8, 0)
            .atZone(java.time.ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()
        return listOf(
            CourseNote(
                id = UUID.randomUUID().toString(), course = "电力系统分析", kind = NoteKind.HOMEWORK,
                content = "完成第4章潮流计算习题，整理牛顿迭代步骤。",
                remindAt = remindAt, remindText = "明天 8:00",
                createdAt = now - 2 * 86_400_000L, updatedAt = now - 3_600_000L,
            ),
            CourseNote(
                id = UUID.randomUUID().toString(), course = "电力系统分析", kind = NoteKind.NOTE,
                content = "复习标幺值换算、节点导纳矩阵和潮流计算。",
                createdAt = now - 4 * 86_400_000L, updatedAt = now - 4 * 86_400_000L,
            ),
            CourseNote(
                id = UUID.randomUUID().toString(), course = "电力系统分析", kind = NoteKind.POINT,
                content = "复习节点类型与发电机无功功率限值。",
                createdAt = now - 86_400_000L, updatedAt = now - 86_400_000L,
            ),
            CourseNote(
                id = UUID.randomUUID().toString(), course = "大学物理（下）", kind = NoteKind.POINT,
                content = "期中测验范围：第 9-12 章（静电场、稳恒磁场、电磁感应、麦克斯韦方程组）\n" +
                    "11月5日 19:00 明理楼 B-207，闭卷，可带计算器",
                remindAt = today.plusDays(1).atTime(19, 30)
                    .atZone(java.time.ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli(),
                remindText = "明天 19:30",
                createdAt = now - 86_400_000L, updatedAt = now - 86_400_000L,
            ),
        )
    }

    /** 演示版课表待办、活动截止与第14周周末备考提醒。 */
    fun todos(termStart: LocalDate, today: LocalDate, now: Long): List<com.fengkao.timetable.data.todo.CampusTodo> {
        val actDeadline = com.fengkao.timetable.data.todo.CampusTodo.millisOf(today.plusDays(1), 17, 30)
        val examDate = com.fengkao.timetable.data.todo.CampusTodo.dateForTeachingWeek(termStart, 14, 6)
        val examDeadline = com.fengkao.timetable.data.todo.CampusTodo.millisOf(examDate, 9, 0)
        val examEnd = com.fengkao.timetable.data.todo.CampusTodo.millisOf(examDate, 11, 0)
        return listOf(
            com.fengkao.timetable.data.todo.CampusTodo(
                id = "demo_act_1",
                title = "第十八届“挑战杯”竞赛院级申报",
                location = "明理楼A205",
                detail = "电子版发至邮箱 1852752590@qq.com",
                category = com.fengkao.timetable.data.todo.TodoCategory.ACTIVITY,
                deadlineMillis = actDeadline,
                remindLeadMinutes = 120,
                remindAtMillis = com.fengkao.timetable.data.todo.CampusTodo.computeRemindAt(actDeadline, 120),
                createdAt = now - 3_600_000L,
                updatedAt = now - 3_600_000L,
            ),
            com.fengkao.timetable.data.todo.CampusTodo(
                id = "demo_exam_1",
                title = "电机学",
                location = "电教 201",
                detail = "闭卷，重点复习第1-6章，记得带计算器与学生证",
                category = com.fengkao.timetable.data.todo.TodoCategory.EXAM,
                courseName = "电机学",
                deadlineMillis = examDeadline,
                endTimeMillis = examEnd,
                remindLeadMinutes = 7 * 1440,
                remindAtMillis = com.fengkao.timetable.data.todo.CampusTodo.computeRemindAt(examDeadline, 7 * 1440),
                examWeek = 14,
                examDayOfWeek = 6,
                createdAt = now - 7_200_000L,
                updatedAt = now - 7_200_000L,
            ),
        )
    }
}
