package com.example.catatan.backup

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.catatan.data.NoticeActivityLog
import com.example.catatan.data.NoticeItem
import com.example.catatan.data.NoticePriority
import com.example.catatan.ui.util.formatEpochDate
import com.example.catatan.ui.util.formatFileTimestamp
import com.example.catatan.ui.util.formatTimestampFull
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Deflater

/**
 * Ultra-lightweight pure PDF 1.4 vector generator.
 * Uses built-in PDF Standard 14 fonts (Helvetica & Helvetica-Bold) with ZERO embedded
 * font programs plus maximum zlib FlateDecode stream compression (~1-3 KB per single PDF).
 */
object PdfReportGenerator {
    private const val PAGE_WIDTH = 595 // A4 points
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_H * 2)

    private const val TEAL = "0.059 0.298 0.361"
    private const val AMBER = "0.851 0.420 0.153"
    private const val SAGE = "0.180 0.490 0.357"
    private const val RED = "0.788 0.231 0.169"
    private const val INK = "0.090 0.129 0.149"
    private const val MUTED = "0.361 0.416 0.447"
    private const val LINE = "0.863 0.847 0.816"
    private const val SOFT_BG = "0.973 0.965 0.945"
    private const val RED_SOFT_BG = "0.988 0.933 0.925"
    private const val WHITE = "1 1 1"
    private const val WHITE_SUB = "0.839 0.922 0.941"

    private const val FONT_REGULAR = "F1"
    private const val FONT_BOLD = "F2"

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
        val page = PdfPageStream()

        // Top compact header stripe (pure vector)
        page.fillRect(0f, PAGE_HEIGHT - 64f, PAGE_WIDTH.toFloat(), 64f, TEAL)
        page.drawText("CatatNotice — Laporan Aktivitas", MARGIN_H, PAGE_HEIGHT - 29f, 15.5f, true, WHITE)
        page.drawText(
            "Dicetak: ${formatTimestampFull(System.currentTimeMillis())}",
            MARGIN_H,
            PAGE_HEIGHT - 47f,
            9.2f,
            false,
            WHITE_SUB,
        )

        var y = 90f

        // Priority, status & category badges
        val prioColor = when (notice.priorityEnum) {
            NoticePriority.TINGGI -> RED
            NoticePriority.SEDANG -> AMBER
            NoticePriority.RENDAH -> TEAL
        }
        var badgeX = MARGIN_H
        badgeX += page.drawBadge(badgeX, y - 11f, "Prioritas: ${notice.priorityEnum.labelId}", prioColor, SOFT_BG) + 8f
        badgeX += page.drawBadge(badgeX, y - 11f, "Status: ${notice.statusEnum.labelId}", TEAL, SOFT_BG) + 8f
        badgeX += page.drawBadge(badgeX, y - 11f, notice.categoryEnum.labelId, SAGE, SOFT_BG) + 8f
        if (notice.possiblyDeleted) {
            page.drawBadge(badgeX, y - 11f, "Mungkin Dihapus", RED, RED_SOFT_BG)
        }
        y += 22f

        // Title
        y = page.drawWrappedText(notice.title, MARGIN_H, y, CONTENT_WIDTH, 14.5f, true, INK, 18f)
        y += 6f
        page.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, 0.8f, LINE)
        y += 18f

        // Compact 2-column metadata
        val col2X = MARGIN_H + CONTENT_WIDTH / 2f
        page.drawTextTop("WAKTU DICATAT", MARGIN_H, y, 8.5f, true, MUTED)
        page.drawTextTop("DIPERBARUI TERAKHIR", col2X, y, 8.5f, true, MUTED)
        y += 13f
        page.drawTextTop(formatTimestampFull(notice.createdAtMillis), MARGIN_H, y, 10f, false, INK)
        page.drawTextTop(formatTimestampFull(notice.updatedAtMillis), col2X, y, 10f, false, INK)
        y += 21f

        page.drawTextTop("SUMBER / LOKASI", MARGIN_H, y, 8.5f, true, MUTED)
        page.drawTextTop("TARGET TINDAK LANJUT", col2X, y, 8.5f, true, MUTED)
        y += 13f
        page.drawTextTop(notice.source.ifBlank { "-" }, MARGIN_H, y, 10f, false, INK)
        val dueText = notice.dueDateMillis?.takeIf { it > 0L }?.let { formatEpochDate(it) } ?: "-"
        page.drawTextTop(dueText, col2X, y, 10f, false, INK)
        y += 22f

        // Description box
        page.drawTextTop("RINCIAN AKTIVITAS", MARGIN_H, y, 8.5f, true, MUTED)
        y += 12f
        val descText = notice.description.ifBlank { "(Tidak ada rincian tambahan)" }
        val descLines = wrapText(descText, 10f, false, CONTENT_WIDTH - 22f)
        val boxHeight = (descLines.size * 14f) + 18f
        page.fillRect(MARGIN_H, PAGE_HEIGHT - (y + boxHeight), CONTENT_WIDTH, boxHeight, SOFT_BG)
        var innerY = y + 10f
        for (line in descLines) {
            page.drawTextTop(line, MARGIN_H + 11f, innerY, 10f, false, INK)
            innerY += 14f
        }
        y += boxHeight + 18f

        // Deleted-message detection callout if flagged
        if (notice.possiblyDeleted) {
            val alertText = buildString {
                append(notice.deletedReason.ifBlank { "Notifikasi ditarik atau diganti pemberitahuan penghapusan." })
                if (notice.originalDescription.isNotBlank() && notice.originalDescription != notice.description) {
                    append("\nTeks asli tersimpan: ")
                    append(notice.originalDescription)
                }
            }
            val alertLines = wrapText(alertText, 9.2f, false, CONTENT_WIDTH - 22f)
            val alertHeight = (alertLines.size * 13f) + 30f
            if (y + alertHeight < PAGE_HEIGHT - 48f) {
                page.fillRect(MARGIN_H, PAGE_HEIGHT - (y + alertHeight), CONTENT_WIDTH, alertHeight, RED_SOFT_BG)
                page.drawTextTop("KEMUNGKINAN PESAN DIHAPUS", MARGIN_H + 11f, y + 9f, 8.5f, true, RED)
                var alertY = y + 23f
                for (line in alertLines) {
                    page.drawTextTop(line, MARGIN_H + 11f, alertY, 9.2f, false, INK)
                    alertY += 13f
                }
                y += alertHeight + 16f
            }
        }

        // Follow-up note
        if (notice.followUpNote.isNotBlank() && y < PAGE_HEIGHT - 90f) {
            page.drawTextTop("CATATAN TINDAK LANJUT", MARGIN_H, y, 8.5f, true, MUTED)
            y += 14f
            y = page.drawWrappedText(notice.followUpNote, MARGIN_H, y, CONTENT_WIDTH, 9.8f, false, INK, 14f)
            y += 16f
        }

        // Activity log timeline
        if (activities.isNotEmpty() && y < PAGE_HEIGHT - 90f) {
            page.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, 0.7f, LINE)
            y += 16f
            page.drawTextTop("RIWAYAT AKTIVITAS (${activities.size})", MARGIN_H, y, 8.5f, true, MUTED)
            y += 14f
            for (log in activities.take(18)) {
                if (y > PAGE_HEIGHT - 56f) break
                val prefix = "${log.actionEnum.labelId}  •  "
                page.drawTextTop(prefix, MARGIN_H, y, 9.2f, true, TEAL)
                val offset = estimateTextWidth(prefix, 9.2f, true)
                page.drawTextTop(formatTimestampFull(log.createdAtMillis), MARGIN_H + offset, y, 8.5f, false, MUTED)
                y += 12.5f
                y = page.drawWrappedText(log.summary, MARGIN_H + 8f, y, CONTENT_WIDTH - 8f, 9.2f, false, INK, 12.5f)
                y += 7f
            }
        }

        // Footer
        page.drawLine(MARGIN_H, PAGE_HEIGHT - 36f, PAGE_WIDTH - MARGIN_H, PAGE_HEIGHT - 36f, 0.6f, LINE)
        page.drawTextTop(
            "ID Notice: ${notice.id.take(12)}  |  PDF ultra-ringan oleh CatatNotice",
            MARGIN_H,
            PAGE_HEIGHT - 26f,
            8f,
            false,
            MUTED,
        )

        return assemblePdfDocument(listOf(page.buildBytes()))
    }

    fun generateSummaryReportPdf(
        reportTitle: String,
        notices: List<NoticeItem>,
    ): ByteArray {
        val pages = mutableListOf<ByteArray>()
        var pageNum = 1
        var page = PdfPageStream()

        fun drawHeader(p: PdfPageStream) {
            p.fillRect(0f, PAGE_HEIGHT - 56f, PAGE_WIDTH.toFloat(), 56f, TEAL)
            p.drawText(reportTitle, MARGIN_H, PAGE_HEIGHT - 26f, 14.5f, true, WHITE)
            p.drawText(
                "Total: ${notices.size} notice  •  Dicetak: ${formatTimestampFull(System.currentTimeMillis())}",
                MARGIN_H,
                PAGE_HEIGHT - 43f,
                8.8f,
                false,
                WHITE_SUB,
            )
        }

        fun drawFooter(p: PdfPageStream, num: Int) {
            p.drawLine(MARGIN_H, PAGE_HEIGHT - 32f, PAGE_WIDTH - MARGIN_H, PAGE_HEIGHT - 32f, 0.6f, LINE)
            p.drawTextTop(
                "CatatNotice — Laporan Ultra-Ringan  |  Halaman $num",
                MARGIN_H,
                PAGE_HEIGHT - 23f,
                8f,
                false,
                MUTED,
            )
        }

        drawHeader(page)
        var y = 78f

        if (notices.isEmpty()) {
            page.drawTextTop("Belum ada aktivitas notice untuk dilaporkan.", MARGIN_H, y, 10f, false, INK)
        } else {
            notices.forEachIndexed { idx, item ->
                val descLines = if (item.description.isNotBlank()) {
                    wrapText(item.description.take(280), 9.2f, false, CONTENT_WIDTH - 12f)
                } else {
                    emptyList()
                }
                val estimatedHeight = 42f + (descLines.size * 12f) +
                    if (item.followUpNote.isNotBlank()) 15f else 0f

                if (y + estimatedHeight > PAGE_HEIGHT - 44f) {
                    drawFooter(page, pageNum)
                    pages.add(page.buildBytes())
                    pageNum += 1
                    page = PdfPageStream()
                    drawHeader(page)
                    y = 78f
                }

                val deletedTag = if (item.possiblyDeleted) " [Mungkin Dihapus]" else ""
                page.drawTextTop(
                    "${idx + 1}. ${item.title.take(74)}$deletedTag",
                    MARGIN_H,
                    y,
                    10f,
                    true,
                    if (item.possiblyDeleted) RED else INK,
                )
                y += 12.5f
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
                page.drawTextTop(meta, MARGIN_H + 8f, y, 8.2f, false, MUTED)
                y += 12.5f

                for (line in descLines) {
                    page.drawTextTop(line, MARGIN_H + 8f, y, 9.2f, false, INK)
                    y += 12f
                }
                if (item.followUpNote.isNotBlank()) {
                    y = page.drawWrappedText(
                        "Tindak lanjut: ${item.followUpNote.take(180)}",
                        MARGIN_H + 8f,
                        y,
                        CONTENT_WIDTH - 12f,
                        8.3f,
                        false,
                        MUTED,
                        11.5f,
                    )
                }
                y += 5f
                page.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, 0.5f, LINE)
                y += 12f
            }
        }

        drawFooter(page, pageNum)
        pages.add(page.buildBytes())
        return assemblePdfDocument(pages)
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

    /**
     * Minimal PDF 1.4 content stream builder using top-down coordinates for readability
     * and emitting compact PDF operators to keep compressed streams tiny.
     */
    private class PdfPageStream {
        private val sb = StringBuilder(2048)

        fun fillRect(x: Float, bottomY: Float, w: Float, h: Float, rgb: String) {
            sb.append(rgb).append(" rg ")
                .append(fmt(x)).append(' ').append(fmt(bottomY)).append(' ')
                .append(fmt(w)).append(' ').append(fmt(h)).append(" re f\n")
        }

        fun drawLine(x1: Float, topY1: Float, x2: Float, topY2: Float, width: Float, rgb: String) {
            val y1 = PAGE_HEIGHT - topY1
            val y2 = PAGE_HEIGHT - topY2
            sb.append(rgb).append(" RG ")
                .append(fmt(width)).append(" w ")
                .append(fmt(x1)).append(' ').append(fmt(y1)).append(" m ")
                .append(fmt(x2)).append(' ').append(fmt(y2)).append(" l S\n")
        }

        fun drawText(text: String, x: Float, pdfBaselineY: Float, size: Float, bold: Boolean, rgb: String) {
            val safe = sanitizeForWinAnsi(text)
            if (safe.isEmpty()) return
            sb.append("BT /").append(if (bold) FONT_BOLD else FONT_REGULAR).append(' ')
                .append(fmt(size)).append(" Tf ")
                .append(rgb).append(" rg ")
                .append(fmt(x)).append(' ').append(fmt(pdfBaselineY)).append(" Td (")
                .append(escapePdfString(safe)).append(") Tj ET\n")
        }

        fun drawTextTop(text: String, x: Float, topY: Float, size: Float, bold: Boolean, rgb: String) {
            val pdfBaselineY = PAGE_HEIGHT - topY - (size * 0.8f)
            drawText(text, x, pdfBaselineY, size, bold, rgb)
        }

        fun drawBadge(x: Float, topY: Float, text: String, fgRgb: String, bgRgb: String): Float {
            val fontSize = 8.2f
            val width = estimateTextWidth(text, fontSize, true) + 12f
            val height = 16f
            fillRect(x, PAGE_HEIGHT - topY - height, width, height, bgRgb)
            drawTextTop(text, x + 6f, topY + 4f, fontSize, true, fgRgb)
            return width
        }

        fun drawWrappedText(
            text: String,
            x: Float,
            startTopY: Float,
            maxWidth: Float,
            size: Float,
            bold: Boolean,
            rgb: String,
            lineHeight: Float,
        ): Float {
            var y = startTopY
            for (line in wrapText(text, size, bold, maxWidth)) {
                drawTextTop(line, x, y, size, bold, rgb)
                y += lineHeight
            }
            return y
        }

        fun buildBytes(): ByteArray = sb.toString().toByteArray(Charsets.ISO_8859_1)
    }

    private fun assemblePdfDocument(pageStreams: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream(2048)
        val offsets = mutableListOf<Int>()
        offsets.add(0) // object 0 (free)

        fun writeAscii(s: String) {
            out.write(s.toByteArray(Charsets.ISO_8859_1))
        }

        fun beginObj(id: Int) {
            offsets.add(out.size())
            writeAscii("$id 0 obj\n")
        }

        fun endObj() {
            writeAscii("\nendobj\n")
        }

        // Binary comment marker signals binary-safe PDF
        writeAscii("%PDF-1.4\n")
        out.write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))

        // Object layout:
        // 1: Catalog
        // 2: Pages
        // 3: Font F1 (Helvetica)
        // 4: Font F2 (Helvetica-Bold)
        // For each page i: contentObj = 5 + i*2, pageObj = 6 + i*2
        val pageObjIds = pageStreams.indices.map { 6 + (it * 2) }

        beginObj(1)
        writeAscii("<< /Type /Catalog /Pages 2 0 R >>")
        endObj()

        beginObj(2)
        writeAscii("<< /Type /Pages /Kids [${pageObjIds.joinToString(" ") { "$it 0 R" }}] /Count ${pageObjIds.size} >>")
        endObj()

        beginObj(3)
        writeAscii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        endObj()

        beginObj(4)
        writeAscii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>")
        endObj()

        pageStreams.forEachIndexed { idx, rawStream ->
            val contentId = 5 + (idx * 2)
            val pageId = 6 + (idx * 2)
            val compressed = deflateMax(rawStream)

            beginObj(contentId)
            writeAscii("<< /Length ${compressed.size} /Filter /FlateDecode >>\nstream\n")
            out.write(compressed)
            writeAscii("\nendstream")
            endObj()

            beginObj(pageId)
            writeAscii(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $PAGE_WIDTH $PAGE_HEIGHT] " +
                    "/Resources << /Font << /$FONT_REGULAR 3 0 R /$FONT_BOLD 4 0 R >> >> " +
                    "/Contents $contentId 0 R >>",
            )
            endObj()
        }

        val xrefStart = out.size()
        val totalObjs = offsets.size
        writeAscii("xref\n0 $totalObjs\n")
        writeAscii("0000000000 65535 f \n")
        for (i in 1 until totalObjs) {
            writeAscii(String.format(java.util.Locale.US, "%010d 00000 n \n", offsets[i]))
        }
        writeAscii(
            "trailer\n<< /Size $totalObjs /Root 1 0 R >>\n" +
                "startxref\n$xrefStart\n%%EOF\n",
        )
        return out.toByteArray()
    }

    private fun deflateMax(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        return try {
            deflater.setInput(data)
            deflater.finish()
            val buffer = ByteArray(1024)
            val out = ByteArrayOutputStream(data.size / 2 + 64)
            while (!deflater.finished()) {
                val count = deflater.deflate(buffer)
                if (count > 0) out.write(buffer, 0, count)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    /**
     * Converts Unicode text to valid single-byte WinAnsiEncoding characters for Standard 14 Helvetica.
     * Drops emojis/unsupported surrogate pairs cleanly so streams stay valid and ultra-compact.
     */
    private fun sanitizeForWinAnsi(input: String): String {
        val out = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                ch == '\r' || ch == '\n' || ch == '\t' -> out.append(' ')
                ch.code in 0x20..0x7E -> out.append(ch)
                ch == '•' -> out.append(0x95.toChar())
                ch == '–' -> out.append(0x96.toChar())
                ch == '—' -> out.append(0x97.toChar())
                ch == '…' -> out.append(0x85.toChar())
                ch == '‘' -> out.append(0x91.toChar())
                ch == '’' -> out.append(0x92.toChar())
                ch == '“' -> out.append(0x93.toChar())
                ch == '”' -> out.append(0x94.toChar())
                ch == '·' -> out.append(0xB7.toChar())
                ch.code in 0xA0..0xFF -> out.append(ch)
                Character.isHighSurrogate(ch) && i + 1 < input.length -> {
                    i += 1 // skip surrogate pair (emoji)
                }
                else -> Unit // skip unsupported symbols cleanly
            }
            i += 1
        }
        return out.toString()
    }

    private fun escapePdfString(winAnsi: String): String {
        val out = StringBuilder(winAnsi.length + 8)
        for (ch in winAnsi) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '(' -> out.append("\\(")
                ')' -> out.append("\\)")
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    private fun wrapText(text: String, fontSize: Float, bold: Boolean, maxWidth: Float): List<String> {
        val lines = mutableListOf<String>()
        text.split('\n').forEach { paragraph ->
            val cleanParagraph = sanitizeForWinAnsi(paragraph).trim()
            if (cleanParagraph.isEmpty()) {
                lines.add("")
                return@forEach
            }
            val words = cleanParagraph.split(Regex("\\s+")).filter { it.isNotEmpty() }
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (estimateTextWidth(candidate, fontSize, bold) <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) lines.add(current.toString())
                    if (estimateTextWidth(word, fontSize, bold) > maxWidth) {
                        var chunk = StringBuilder()
                        for (c in word) {
                            val next = "$chunk$c"
                            if (estimateTextWidth(next, fontSize, bold) > maxWidth && chunk.isNotEmpty()) {
                                lines.add(chunk.toString())
                                chunk = StringBuilder().append(c)
                            } else {
                                chunk.append(c)
                            }
                        }
                        current = chunk
                    } else {
                        current = StringBuilder(word)
                    }
                }
            }
            if (current.isNotEmpty()) lines.add(current.toString())
        }
        return lines
    }

    private fun estimateTextWidth(text: String, fontSize: Float, bold: Boolean): Float {
        var units = 0f
        for (ch in sanitizeForWinAnsi(text)) {
            units += when (ch) {
                ' ', 'i', 'l', 'I', '!', '.', ',', ':', ';', '\'', '|', 'j', 't', 'f', 'r' -> 0.30f
                '(', ')', '[', ']', '-', 0x95.toChar(), 0xB7.toChar() -> 0.36f
                'W', 'M', 'm', 'w', 0x97.toChar() -> 0.85f
                in 'A'..'Z', 0x85.toChar() -> 0.67f
                else -> 0.54f
            }
        }
        val boldFactor = if (bold) 1.07f else 1.0f
        return units * fontSize * boldFactor
    }

    private fun fmt(v: Float): String {
        val rounded = (v * 10f).toInt() / 10f
        return if (rounded == rounded.toInt().toFloat()) {
            rounded.toInt().toString()
        } else {
            rounded.toString()
        }
    }
}
