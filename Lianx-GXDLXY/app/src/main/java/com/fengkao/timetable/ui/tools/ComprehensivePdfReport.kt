package com.fengkao.timetable.ui.tools

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.fengkao.timetable.data.comprehensive.ComprehensiveResult
import com.fengkao.timetable.data.comprehensive.ComprehensiveState
import com.fengkao.timetable.data.comprehensive.E42Result
import com.fengkao.timetable.data.comprehensive.f2
import com.fengkao.timetable.data.comprehensive.fn
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 综测 PDF 报告生成（系统 android.graphics.pdf.PdfDocument，无第三方依赖）。
 * 内容：综测结果 / 分数构成 / 课程明细 / 4+2 核对 / 生成时间；
 * 每页斜向水印 "仅供参考 · 非校方版本"，页脚声明 "非校方版本，仅供参考"。
 */
internal object ComprehensivePdfReport {
    private const val PW = 595
    private const val PH = 842
    private const val MX = 46f
    private const val MT = 50f
    private const val MB = 56f
    private val CW = (PW - MX * 2).toInt()
    private const val LINE = 17.5f

    private const val INK = "#0F172A"
    private const val GRAY = "#64748B"
    private const val ACCENT = "#1D4ED8"
    private const val GREEN = "#047857"
    private const val RED = "#B91C1C"

    fun write(state: ComprehensiveState, r: ComprehensiveResult, e42: E42Result, out: OutputStream): Int {
        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PW, PH, pageNum).create())
        var canvas = page.canvas
        var y = 0f

        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(INK); textSize = 11f
        }
        val bold = TextPaint(body).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val title = TextPaint(bold).apply { color = Color.parseColor(INK); textSize = 20f }
        val section = TextPaint(bold).apply { color = Color.parseColor(ACCENT); textSize = 13.5f }
        val small = TextPaint(body).apply { color = Color.parseColor(GRAY); textSize = 9.5f }
        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(GRAY); textSize = 9f; textAlign = Paint.Align.CENTER
        }
        val big = TextPaint(bold).apply { textSize = 26f; color = Color.parseColor(GREEN) }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1"); style = Paint.Style.STROKE; strokeWidth = 0.8f
        }
        val headBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EFF6FF"); style = Paint.Style.FILL
        }

        fun startFresh() {
            canvas.drawColor(Color.WHITE)
            drawWatermark(canvas)
            y = MT
        }
        fun nextPage() {
            drawFooter(canvas, pageNum)
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PW, PH, pageNum).create())
            canvas = page.canvas
            startFresh()
        }
        fun ensure(h: Float) {
            if (y + h > PH - MB) nextPage()
        }
        startFresh()

        // —— 标题 + 生成信息 ——
        ensure(28f)
        canvas.drawText("综合素质测评报告", MX, y + title.textSize, title)
        y += 28f
        val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
        val who = listOfNotNull(
            state.name.takeIf { it.isNotBlank() }?.let { "姓名 $it" },
            state.klass.takeIf { it.isNotBlank() }?.let { "班级 $it" },
            state.year.takeIf { it.isNotBlank() }?.let { "学年 $it" },
        ).joinToString("   ")
        small.let { p ->
            ensure(14f)
            canvas.drawText("生成时间 $time" + if (who.isNotBlank()) "    $who" else "", MX, y + p.textSize, p)
            y += 14f
        }
        ensure(6f); y += 6f
        // 分隔线
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0"); strokeWidth = 1f }
        canvas.drawLine(MX, y, PW - MX, y, linePaint); y += 10f

        fun sectionTitle(t: String) {
            ensure(26f)
            canvas.drawText(t, MX, y + section.textSize, section)
            y += 22f
        }
        fun kvRow(key: String, value: String, valueColor: String = INK) {
            ensure(LINE)
            canvas.drawText(key, MX, y + body.textSize, body)
            val vp = TextPaint(bold).apply { color = Color.parseColor(valueColor); textAlign = Paint.Align.RIGHT }
            canvas.drawText(value, PW - MX, y + body.textSize, vp)
            y += LINE
        }
        fun noteLine(text: String, hex: String = GRAY) {
            ensure(LINE)
            val p = TextPaint(body).apply { color = Color.parseColor(hex) }
            canvas.drawText(text, MX, y + body.textSize, p)
            y += LINE
        }

        // —— 一、综测结果 ——
        sectionTitle("一、综测结果")
        ensure(34f)
        canvas.drawText("总分", MX, y + big.textSize, section)
        canvas.drawText("${f2(r.total)} 分", MX + 70f, y + big.textSize, big)
        val gradeColor = when (r.grade) {
            "优秀" -> GREEN; "良好" -> ACCENT; "合格" -> "#B45309"; else -> RED
        }
        val gp = TextPaint(bold).apply { color = Color.parseColor(gradeColor); textSize = 26f; textAlign = Paint.Align.RIGHT }
        canvas.drawText(r.grade, PW - MX, y + big.textSize, gp)
        y += 34f
        if (r.gradeNote.isNotBlank()) noteLine("备注：${r.gradeNote}", gradeColor)
        kvRow("德育得分", "${f2(r.moral)} 分" + if (r.moralOK) "" else "（低于达标线，综测不达标）", if (r.moralOK) INK else RED)
        kvRow("智育得分（${if (state.acaMode == "weight") "加权" else "算术"}）", "${f2(r.aca)} 分")
        kvRow("发展得分", "${f2(r.dev)} 分" + if (r.dev >= state.devCap && state.devCapOn) "（已封顶）" else "")
        kvRow("课程门数 / 不及格", "${r.rows} 门 / ${r.fail} 门")
        kvRow("算术平均 / 加权平均", "${f2(r.arith)} / ${f2(r.weight)}")
        kvRow("最低分", "${f2(r.minV)} 分", if (r.rows > 0 && r.minV < state.line.fail) RED else INK)
        y += 4f

        // —— 二、分数构成 ——
        sectionTitle("二、分数构成（总分 = 德育×${state.w.moral}% ＋ 智育×${state.w.aca}% ＋ 发展×${state.w.dev}%）")
        kvRow("德育贡献", "${f2(r.moral * state.w.moral / 100.0)} 分  =  ${f2(r.moral)} × ${state.w.moral}%")
        kvRow("智育贡献", "${f2(r.aca * state.w.aca / 100.0)} 分  =  ${f2(r.aca)} × ${state.w.aca}%")
        kvRow("发展贡献", "${f2(r.dev * state.w.dev / 100.0)} 分  =  ${f2(r.dev)} × ${state.w.dev}%")
        kvRow("总分", "${f2(r.total)} 分", GREEN)
        y += 4f

        // —— 三、课程明细 ——
        sectionTitle("三、课程明细（按录入顺序）")
        val cols = floatArrayOf(CW - 95f, 55f, 40f)
        ensure(22f)
        // 表头
        var rowY = y
        var x = MX
        for ((i, w) in cols.withIndex()) {
            val rect = RectF(x, rowY, x + w, rowY + 20f)
            canvas.drawRect(rect, headBg)
            canvas.drawRect(rect, border)
            val t = listOf("课程名称", "成绩", "学分")[i]
            canvas.drawText(t, x + 6f, rowY + 14f, bold)
            x += w
        }
        y = rowY + 20f
        if (state.courses.isEmpty()) {
            noteLine("（尚未录入课程）")
        } else {
            state.courses.forEachIndexed { idx, c ->
                val name = c.name.ifBlank { "课程 ${idx + 1}" }
                val score = c.score.ifBlank { "—" }
                val credit = c.credit.ifBlank { "—" }
                val fail = c.score.toDoubleOrNull()?.let { it < state.line.fail } == true
                ensure(19f)
                rowY = y; x = MX
                val cells = listOf(name, score, credit)
                for ((i, w) in cols.withIndex()) {
                    val rect = RectF(x, rowY, x + w, rowY + 19f)
                    canvas.drawRect(rect, border)
                    val p = when (i) {
                        0 -> body
                        1 -> TextPaint(body).apply {
                            color = Color.parseColor(if (fail) RED else INK)
                            textAlign = Paint.Align.RIGHT
                        }
                        else -> TextPaint(body).apply { textAlign = Paint.Align.RIGHT }
                    }
                    // 课程名过长则截断
                    var txt = cells[i]
                    if (i == 0) {
                        var tw = p.measureText(txt)
                        while (tw > w - 12f && txt.length > 3) { txt = txt.dropLast(1); tw = p.measureText(txt) }
                        if (txt != cells[i]) txt += "…"
                    }
                    val bx = if (p.textAlign == Paint.Align.RIGHT) x + w - 6f else x + 6f
                    canvas.drawText(txt, bx, rowY + 13.5f, p)
                    x += w
                }
                y = rowY + 19f
            }
        }
        y += 6f

        // —— 四、4+2 毕业学分核对 ——
        sectionTitle("四、4+2 毕业学分核对（仅供参考）")
        noteLine("规则：前 4 类各 ≥1 学分 · 后 3 类合计 ≥2 学分 · 总计 ≥6 学分")
        (e42.first4 + e42.last3).forEach { item ->
            kvRow("${item.name}（${if (item in e42.first4) "必选" else "后三"}）",
                "${fn(item.value)} 学分" + if (item in e42.first4) if (item.ok) "  ✓" else "  ✗ 还差 ${fn(1.0 - item.value)}" else "",
                if (item in e42.first4) (if (item.ok) GREEN else RED) else INK)
        }
        kvRow("后三类合计 / 总计", "${fn(e42.last3Sum)} / ${fn(e42.total)}")
        ensure(LINE)
        val banner = if (e42.allOK) "✓ 4+2 学分已达标（仅供参考，最终以校方审核为准）"
        else "✗ 4+2 学分未达标：" + e42.miss.joinToString("；")
        val bp = TextPaint(body).apply { color = Color.parseColor(if (e42.allOK) GREEN else RED) }
        // 长文自动换行
        val layout = StaticLayout.Builder.obtain(banner, 0, banner.length, bp, CW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1.1f).build()
        ensure(layout.height + 2f)
        canvas.save(); canvas.translate(MX, y); layout.draw(canvas); canvas.restore()
        y += layout.height + 6f

        // —— 尾部声明 ——
        val closing = "本报告由「电院」App 依据你录入的数据生成，非校方正式版本，仅供参考；最终成绩与综测结果以学校教务系统及官方公示为准。"
        val cl = StaticLayout.Builder.obtain(closing, 0, closing.length, small, CW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1.15f).build()
        ensure(cl.height + 10f)
        canvas.save(); canvas.translate(MX, y); cl.draw(canvas); canvas.restore()

        drawFooter(canvas, pageNum)
        pdf.finishPage(page)
        pdf.writeTo(out)
        return pageNum
    }

    private fun drawFooter(canvas: Canvas, pageNum: Int) {
        canvas.drawText("非校方版本，仅供参考 · 第 $pageNum 页", PW / 2f, PH - 22f, footerPaint())
    }

    private fun footerPaint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(GRAY); textSize = 9f; textAlign = Paint.Align.CENTER
    }

    /** 整页斜向平铺水印：低透明度，不遮挡正文。 */
    private fun drawWatermark(canvas: Canvas) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(14, 0x1E, 0x29, 0x3B)
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val text = "仅供参考 · 非校方版本"
        canvas.save()
        canvas.rotate(-28f, PW / 2f, PH / 2f)
        val stepX = 210f
        val stepY = 135f
        val range = 1400f
        var yy = -range
        while (yy < range) {
            var xx = -range
            while (xx < range) {
                canvas.drawText(text, PW / 2f + xx, PH / 2f + yy, paint)
                xx += stepX
            }
            yy += stepY
        }
        canvas.restore()
    }
}
