package com.example.catatan.backup

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.catatan.data.NoticeActivityLog
import com.example.catatan.data.NoticeItem
import com.example.catatan.data.NoticePriority
import com.example.catatan.ui.util.formatEpochDate
import com.example.catatan.ui.util.formatFileTimestamp
import com.example.catatan.ui.util.formatTimestampFull
import java.io.ByteArrayOutputStream
import java.io.File

object PdfReportGenerator {
    private const val PAGE_WIDTH = 595 // A4 points
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_H * 2)

    private val TEAL = Color.rgb(15, 76, 92)
    private val AMBER = Color.rgb(217, 107, 39)
    private val SAGE = Color.rgb(46, 125, 91)
    private val RED = Color.rgb(201, 59, 43)
    private val INK = Color.rgb(23, 33, 38)
    private val MUTED = Color.rgb(92, 106, 114)
    private val LINE = Color.rgb(220, 216, 208)
    private val SOFT_BG = Color.rgb(248, 246, 241)

    fun buildSingleNoticeFileName(notice: NoticeItem): String {
        val stamp = formatFileTimestamp(notice.updatedAtMillis)
        val slug = notice.title
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifEmpty { "notice" }
        return "Notice_${stamp}_$slug.pdf"
    }

    fun buildSummaryFileName(timestampMillis: Long = System.currentTimeMillis()): String {
        return "Laporan_CatatNotice_${formatFileTimestamp(timestampMillis)}.pdf"
    }

    fun generateSingleNoticePdf(
        notice: NoticeItem,
        activities: List<NoticeActivityLog>,
    ): ByteArray {
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEAL }
        val whiteBold = textPaint(16f, Color.WHITE, bold = true)
        val whiteSub = textPaint(9.5f, Color.rgb(214, 235, 240))
        val labelPaint = textPaint(9f, MUTED, bold = true)
        val valuePaint = textPaint(10.5f, INK)
        val titlePaint = textPaint(15f, INK, bold = true)
        val bodyPaint = textPaint(10.5f, INK)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = LINE
            strokeWidth = 0.9f
        }

        // Top compact header stripe (pure vector, tiny file size)
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 66f, headerPaint)
        canvas.drawText("CatatNotice — Laporan Aktivitas", MARGIN_H, 30f, whiteBold)
        canvas.drawText(
            "Dicetak: ${formatTimestampFull(System.currentTimeMillis())}",
            MARGIN_H,
            48f,
            whiteSub,
        )

        var y = 92f

        // Priority & status chip badges
        val prioColor = when (notice.priorityEnum) {
            NoticePriority.TINGGI -> RED
            NoticePriority.SEDANG -> AMBER
            NoticePriority.RENDAH -> TEAL
        }
        drawBadge(canvas, MARGIN_H, y - 12f, "Prioritas: ${notice.priorityEnum.labelId}", prioColor)
        drawBadge(canvas, MARGIN_H + 118f, y - 12f, "Status: ${notice.statusEnum.labelId}", TEAL)
        drawBadge(canvas, MARGIN_H + 228f, y - 12f, notice.categoryEnum.labelId, SAGE)
        y += 22f

        // Title
        y = drawWrappedText(canvas, notice.title, MARGIN_H, y, CONTENT_WIDTH, titlePaint, 19f)
        y += 6f
        canvas.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, linePaint)
        y += 18f

        // Metadata table (compact 2-column)
        val col2X = MARGIN_H + CONTENT_WIDTH / 2f
        canvas.drawText("WAKTU DICATAT", MARGIN_H, y, labelPaint)
        canvas.drawText("DIPERBARUI TERAKHIR", col2X, y, labelPaint)
        y += 14f
        canvas.drawText(formatTimestampFull(notice.createdAtMillis), MARGIN_H, y, valuePaint)
        canvas.drawText(formatTimestampFull(notice.updatedAtMillis), col2X, y, valuePaint)
        y += 22f

        canvas.drawText("SUMBER / LOKASI", MARGIN_H, y, labelPaint)
        canvas.drawText("TARGET TINDAK LANJUT", col2X, y, labelPaint)
        y += 14f
        canvas.drawText(notice.source.ifBlank { "-" }, MARGIN_H, y, valuePaint)
        val dueText = notice.dueDateMillis?.takeIf { it > 0L }?.let { formatEpochDate(it) } ?: "-"
        canvas.drawText(dueText, col2X, y, valuePaint)
        y += 24f

        // Description box
        canvas.drawText("RINCIAN AKTIVITAS", MARGIN_H, y, labelPaint)
        y += 10f
        val descText = notice.description.ifBlank { "(Tidak ada rincian tambahan)" }
        val descLines = wrapText(descText, bodyPaint, CONTENT_WIDTH - 24f)
        val boxHeight = (descLines.size * 15f) + 20f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SOFT_BG }
        canvas.drawRoundRect(
            RectF(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + boxHeight),
            6f,
            6f,
            bgPaint,
        )
        var innerY = y + 18f
        for (line in descLines) {
            canvas.drawText(line, MARGIN_H + 12f, innerY, bodyPaint)
            innerY += 15f
        }
        y += boxHeight + 20f

        // Follow-up note
        if (notice.followUpNote.isNotBlank()) {
            canvas.drawText("CATATAN TINDAK LANJUT", MARGIN_H, y, labelPaint)
            y += 14f
            y = drawWrappedText(canvas, notice.followUpNote, MARGIN_H, y, CONTENT_WIDTH, bodyPaint, 15f)
            y += 18f
        }

        // Activity log timeline
        if (activities.isNotEmpty()) {
            canvas.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, linePaint)
            y += 18f
            canvas.drawText("RIWAYAT AKTIVITAS (${activities.size})", MARGIN_H, y, labelPaint)
            y += 14f
            val logHeaderPaint = textPaint(9.5f, TEAL, bold = true)
            val logTimePaint = textPaint(8.5f, MUTED)
            val logBodyPaint = textPaint(9.5f, INK)
            for (log in activities.take(18)) {
                if (y > PAGE_HEIGHT - 60f) break
                canvas.drawText(
                    "${log.actionEnum.labelId}  •  ",
                    MARGIN_H,
                    y,
                    logHeaderPaint,
                )
                val offset = logHeaderPaint.measureText("${log.actionEnum.labelId}  •  ")
                canvas.drawText(formatTimestampFull(log.createdAtMillis), MARGIN_H + offset, y, logTimePaint)
                y += 13f
                y = drawWrappedText(canvas, log.summary, MARGIN_H + 8f, y, CONTENT_WIDTH - 8f, logBodyPaint, 13f)
                y += 8f
            }
        }

        // Footer
        val footerPaint = textPaint(8f, MUTED)
        canvas.drawLine(MARGIN_H, PAGE_HEIGHT - 36f, PAGE_WIDTH - MARGIN_H, PAGE_HEIGHT - 36f, linePaint)
        canvas.drawText(
            "ID Notice: ${notice.id.take(12)}  |  PDF vektor ringan oleh CatatNotice",
            MARGIN_H,
            PAGE_HEIGHT - 20f,
            footerPaint,
        )

        pdf.finishPage(page)
        return ByteArrayOutputStream().use { out ->
            pdf.writeTo(out)
            pdf.close()
            out.toByteArray()
        }
    }

    fun generateSummaryReportPdf(
        reportTitle: String,
        notices: List<NoticeItem>,
    ): ByteArray {
        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEAL }
        val whiteBold = textPaint(15f, Color.WHITE, bold = true)
        val whiteSub = textPaint(9f, Color.rgb(214, 235, 240))
        val itemTitlePaint = textPaint(10.5f, INK, bold = true)
        val itemMetaPaint = textPaint(8.5f, MUTED)
        val itemBodyPaint = textPaint(9.5f, INK)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = LINE
            strokeWidth = 0.7f
        }
        val footerPaint = textPaint(8f, MUTED)

        fun drawHeader(c: Canvas) {
            c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 58f, headerPaint)
            c.drawText(reportTitle, MARGIN_H, 26f, whiteBold)
            c.drawText(
                "Total: ${notices.size} notice  •  Dicetak: ${formatTimestampFull(System.currentTimeMillis())}",
                MARGIN_H,
                44f,
                whiteSub,
            )
        }

        fun drawFooter(c: Canvas, num: Int) {
            c.drawLine(MARGIN_H, PAGE_HEIGHT - 32f, PAGE_WIDTH - MARGIN_H, PAGE_HEIGHT - 32f, linePaint)
            c.drawText("CatatNotice — Laporan Vektor Ringan  |  Halaman $num", MARGIN_H, PAGE_HEIGHT - 17f, footerPaint)
        }

        drawHeader(canvas)
        var y = 82f

        if (notices.isEmpty()) {
            canvas.drawText("Belum ada aktivitas notice untuk dilaporkan.", MARGIN_H, y, itemBodyPaint)
        } else {
            notices.forEachIndexed { idx, item ->
                val descLines = if (item.description.isNotBlank()) {
                    wrapText(item.description.take(280), itemBodyPaint, CONTENT_WIDTH - 12f)
                } else {
                    emptyList()
                }
                val estimatedHeight = 46f + (descLines.size * 12.5f) +
                    if (item.followUpNote.isNotBlank()) 16f else 0f

                if (y + estimatedHeight > PAGE_HEIGHT - 46f) {
                    drawFooter(canvas, pageNum)
                    pdf.finishPage(page)
                    pageNum += 1
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    canvas = page.canvas
                    drawHeader(canvas)
                    y = 82f
                }

                canvas.drawText(
                    "${idx + 1}. ${item.title.take(78)}",
                    MARGIN_H,
                    y,
                    itemTitlePaint,
                )
                y += 13f
                val meta = buildString {
                    append(item.categoryEnum.labelId)
                    append(" • ")
                    append(item.priorityEnum.labelId)
                    append(" • ")
                    append(item.statusEnum.labelId)
                    if (item.source.isNotBlank()) {
                        append(" • ")
                        append(item.source)
                    }
                    append(" • ")
                    append(formatTimestampFull(item.updatedAtMillis))
                }
                canvas.drawText(meta, MARGIN_H + 8f, y, itemMetaPaint)
                y += 13f

                for (line in descLines) {
                    canvas.drawText(line, MARGIN_H + 8f, y, itemBodyPaint)
                    y += 12.5f
                }
                if (item.followUpNote.isNotBlank()) {
                    y = drawWrappedText(
                        canvas,
                        "Tindak lanjut: ${item.followUpNote.take(180)}",
                        MARGIN_H + 8f,
                        y,
                        CONTENT_WIDTH - 12f,
                        itemMetaPaint,
                        12f,
                    )
                }
                y += 6f
                canvas.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, linePaint)
                y += 14f
            }
        }

        drawFooter(canvas, pageNum)
        pdf.finishPage(page)
        return ByteArrayOutputStream().use { out ->
            pdf.writeTo(out)
            pdf.close()
            out.toByteArray()
        }
    }

    fun sharePdf(context: Context, fileName: String, bytes: ByteArray) {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(reportsDir, fileName)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName.removeSuffix(".pdf"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Bagikan Laporan PDF")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun drawBadge(canvas: Canvas, x: Float, y: Float, text: String, color: Int) {
        val textPaint = textPaint(8.5f, color, bold = true)
        val width = textPaint.measureText(text) + 14f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.argb(30, Color.red(color), Color.green(color), Color.blue(color))
        }
        canvas.drawRoundRect(RectF(x, y, x + width, y + 17f), 5f, 5f, bgPaint)
        canvas.drawText(text, x + 7f, y + 11.5f, textPaint)
    }

    private fun textPaint(size: Float, color: Int, bold: Boolean = false): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.textSize = size
            this.color = color
            this.typeface = if (bold) Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            else Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint,
        lineHeight: Float,
    ): Float {
        var y = startY
        for (line in wrapText(text, paint, maxWidth)) {
            canvas.drawText(line, x, y, paint)
            y += lineHeight
        }
        return y
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val lines = mutableListOf<String>()
        text.split('\n').forEach { paragraph ->
            val words = paragraph.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) {
                lines.add("")
                return@forEach
            }
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) lines.add(current.toString())
                    current = StringBuilder(word)
                }
            }
            if (current.isNotEmpty()) lines.add(current.toString())
        }
        return lines
    }
}
