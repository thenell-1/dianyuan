package com.fengkao.timetable.ui.tools

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream
import kotlin.math.ceil
import kotlin.math.max

internal sealed interface DocxBlock {
    data class Paragraph(val text: String, val headingLevel: Int = 0, val bold: Boolean = false) : DocxBlock
    data class Table(val rows: List<List<String>>) : DocxBlock
}

internal data class DocxDocument(
    val fileName: String,
    val blocks: List<DocxBlock>,
    val charCount: Int,
    val estimatedPages: Int,
)

internal object LocalDocxTools {
    private const val MaxXmlBytes = 4 * 1024 * 1024
    private const val PageWidth = 595
    private const val PageHeight = 842
    private const val MarginX = 46f
    private const val MarginTop = 50f
    private const val MarginBottom = 50f
    private const val ContentWidth = (PageWidth - MarginX * 2).toInt()

    fun displayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx).orEmpty().ifBlank { "文档.docx" }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "文档.docx" } ?: "文档.docx"
    }

    fun parse(context: Context, uri: Uri): DocxDocument {
        val name = displayName(context, uri)
        val xmlBytes = context.contentResolver.openInputStream(uri)?.use(::extractDocumentXml)
            ?: throw IllegalArgumentException("无法读取所选文档")
        val blocks = parseDocumentXml(xmlBytes.inputStream())
        require(blocks.isNotEmpty()) { "文档中没有可提取的文字或表格内容" }
        val chars = blocks.sumOf { block ->
            when (block) {
                is DocxBlock.Paragraph -> block.text.length
                is DocxBlock.Table -> block.rows.sumOf { r -> r.sumOf { it.length } }
            }
        }
        val estPages = max(1, ceil(chars / 720.0 + blocks.count { it is DocxBlock.Table } * 0.35).toInt())
        return DocxDocument(name, blocks, chars, estPages)
    }

    internal fun parseDocumentXml(stream: InputStream): List<DocxBlock> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser().apply { setInput(stream, "UTF-8") }
        val result = mutableListOf<DocxBlock>()

        var inTable = false
        var currentRows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        var inCell = false
        val cellBuf = StringBuilder()

        var inParagraph = false
        var headingLevel = 0
        var runBold = false
        var allBold = true
        var hasText = false
        val paraBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = parser.name
            when (event) {
                XmlPullParser.START_TAG -> when (tag) {
                    "tbl" -> {
                        inTable = true
                        currentRows = mutableListOf()
                    }
                    "tr" -> if (inTable) {
                        currentRow = mutableListOf()
                    }
                    "tc" -> if (inTable) {
                        inCell = true
                        cellBuf.clear()
                    }
                    "p" -> {
                        inParagraph = true
                        headingLevel = 0
                        allBold = true
                        hasText = false
                        paraBuf.clear()
                    }
                    "pStyle" -> if (inParagraph) {
                        val style = (0 until parser.attributeCount)
                            .firstOrNull { parser.getAttributeName(it) == "val" }
                            ?.let { parser.getAttributeValue(it) }
                            .orEmpty()
                        headingLevel = detectHeading(style)
                    }
                    "r" -> runBold = false
                    "b" -> {
                        val v = (0 until parser.attributeCount)
                            .firstOrNull { parser.getAttributeName(it) == "val" }
                            ?.let { parser.getAttributeValue(it) }
                        runBold = v != "0" && v != "false"
                    }
                    "t" -> if (inParagraph) {
                        val text = parser.nextText()
                        if (text.isNotEmpty()) {
                            paraBuf.append(text)
                            if (text.isNotBlank()) {
                                hasText = true
                                if (!runBold) allBold = false
                            }
                        }
                    }
                    "tab" -> if (inParagraph) paraBuf.append("    ")
                    "br", "cr" -> if (inParagraph) paraBuf.append('\n')
                }
                XmlPullParser.END_TAG -> when (tag) {
                    "p" -> {
                        val text = paraBuf.toString().trimEnd()
                        if (inCell) {
                            if (text.isNotBlank()) {
                                if (cellBuf.isNotEmpty()) cellBuf.append('\n')
                                cellBuf.append(text)
                            }
                        } else if (text.isNotBlank()) {
                            result.add(DocxBlock.Paragraph(text, headingLevel, hasText && allBold))
                        }
                        inParagraph = false
                    }
                    "tc" -> if (inTable && inCell) {
                        currentRow.add(cellBuf.toString().trim())
                        inCell = false
                    }
                    "tr" -> if (inTable) {
                        if (currentRow.any { it.isNotBlank() }) currentRows.add(currentRow.toList())
                    }
                    "tbl" -> if (inTable) {
                        if (currentRows.isNotEmpty()) result.add(DocxBlock.Table(currentRows.toList()))
                        inTable = false
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun detectHeading(style: String): Int {
        val lower = style.lowercase()
        return when {
            lower.contains("title") -> 1
            lower.contains("heading1") || lower.contains("heading 1") || style == "1" || style.contains("标题 1") || style.contains("标题1") -> 1
            lower.contains("heading2") || lower.contains("heading 2") || style == "2" || style.contains("标题 2") || style.contains("标题2") -> 2
            lower.contains("heading") || style.contains("标题") -> 3
            else -> 0
        }
    }

    private fun extractDocumentXml(stream: InputStream): ByteArray {
        ZipInputStream(stream).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.name == "word/document.xml") {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = zis.read(buf)
                        if (n == -1) return out.toByteArray()
                        require(out.size() + n <= MaxXmlBytes) { "文档体积过大，超出本机解析上限" }
                        out.write(buf, 0, n)
                    }
                }
            }
        }
        throw IllegalArgumentException("不是有效的 .docx Word 文档")
    }

    fun exportPdf(doc: DocxDocument, out: OutputStream): Int {
        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PageWidth, PageHeight, pageNum).create())
        var canvas = page.canvas
        canvas.drawColor(Color.WHITE)
        var y = MarginTop

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 11.2f
        }
        val boldPaint = TextPaint(bodyPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val h1Paint = TextPaint(boldPaint).apply {
            color = Color.parseColor("#0F172A")
            textSize = 17f
        }
        val h2Paint = TextPaint(boldPaint).apply {
            color = Color.parseColor("#1E3A8A")
            textSize = 14f
        }
        val h3Paint = TextPaint(boldPaint).apply {
            color = Color.parseColor("#1E293B")
            textSize = 12.2f
        }
        val tableBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EFF6FF")
            style = Paint.Style.FILL
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 9f
            textAlign = Paint.Align.CENTER
        }

        fun finishAndStartNext() {
            canvas.drawText("— $pageNum —", PageWidth / 2f, PageHeight - 24f, footerPaint)
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PageWidth, PageHeight, pageNum).create())
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            y = MarginTop
        }

        try {
            val maxY = PageHeight - MarginBottom
            for (block in doc.blocks) {
                when (block) {
                    is DocxBlock.Paragraph -> {
                        val paint = when {
                            block.headingLevel == 1 -> h1Paint
                            block.headingLevel == 2 -> h2Paint
                            block.headingLevel >= 3 -> h3Paint
                            block.bold -> boldPaint
                            else -> bodyPaint
                        }
                        val layout = StaticLayout.Builder.obtain(block.text, 0, block.text.length, paint, ContentWidth)
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(4f, 1.15f)
                            .build()
                        val spaceBefore = when (block.headingLevel) {
                            1 -> 10f
                            2 -> 8f
                            else -> 2f
                        }
                        if (y + spaceBefore + layout.height > maxY && y > MarginTop + 10f) {
                            finishAndStartNext()
                        }
                        y += spaceBefore
                        canvas.save()
                        canvas.translate(MarginX, y)
                        layout.draw(canvas)
                        canvas.restore()
                        y += layout.height + if (block.headingLevel > 0) 7f else 5f
                    }
                    is DocxBlock.Table -> {
                        val cols = block.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
                        val colWidth = ContentWidth.toFloat() / cols
                        y += 4f
                        block.rows.forEachIndexed { rowIdx, row ->
                            val cellLayouts = (0 until cols).map { c ->
                                val txt = row.getOrElse(c) { "" }
                                val p = if (rowIdx == 0) boldPaint else bodyPaint
                                StaticLayout.Builder.obtain(txt, 0, txt.length, p, (colWidth - 10f).toInt().coerceAtLeast(24))
                                    .setLineSpacing(2f, 1.08f)
                                    .build()
                            }
                            val rowH = (cellLayouts.maxOfOrNull { it.height } ?: 14) + 12f
                            if (y + rowH > maxY && y > MarginTop + 10f) {
                                finishAndStartNext()
                            }
                            for (c in 0 until cols) {
                                val left = MarginX + c * colWidth
                                val rect = RectF(left, y, left + colWidth, y + rowH)
                                if (rowIdx == 0) canvas.drawRect(rect, headerBg)
                                canvas.drawRect(rect, tableBorder)
                                canvas.save()
                                canvas.translate(left + 5f, y + 6f)
                                cellLayouts[c].draw(canvas)
                                canvas.restore()
                            }
                            y += rowH
                        }
                        y += 8f
                    }
                }
            }
            canvas.drawText("— $pageNum —", PageWidth / 2f, PageHeight - 24f, footerPaint)
            pdf.finishPage(page)
            pdf.writeTo(out)
            return pageNum
        } finally {
            pdf.close()
        }
    }
}
