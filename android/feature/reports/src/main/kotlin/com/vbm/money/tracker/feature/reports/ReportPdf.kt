package com.vbm.money.tracker.feature.reports

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.vbm.money.tracker.core.designsystem.component.formatMoney
import com.vbm.money.tracker.core.model.ExportLine
import com.vbm.money.tracker.core.model.Report
import com.vbm.money.tracker.core.model.TransactionType
import java.io.ByteArrayOutputStream
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Words the PDF needs, read from string resources by the screen so they can be translated. */
data class PdfLabels(
    val title: String,
    val period: String,
    val income: String,
    val spending: String,
    val net: String,
    val byCategory: String,
    val bySource: String,
    val transactions: String,
    val moneyIn: String,
    val moneyOut: String,
    val page: (Int) -> String,
    val uncategorised: String,
)

/**
 * Draws a report as an A4 PDF with the phone's own PDF writer: totals, spending by category,
 * sources and every transaction, over as many pages as it needs. No network, so it works for
 * guests and offline too.
 */
object ReportPdf {
    private const val WIDTH = 595 // A4 at 72 dpi
    private const val HEIGHT = 842
    private const val MARGIN = 40f
    private const val LINE = 16f

    fun write(report: Report, lines: List<ExportLine>, labels: PdfLabels): ByteArray {
        val doc = PdfDocument()
        val writer = Writer(doc, labels)
        writer.heading(labels.title, 20f)
        writer.text(labels.period, quiet = true)
        writer.gap()

        writer.row(labels.income, formatMoney(report.totals.income), bold = true)
        writer.row(labels.spending, formatMoney(report.totals.expense), bold = true)
        writer.row(labels.net, formatMoney(report.net), bold = true)
        writer.gap()

        if (report.expenseByCategory.isNotEmpty()) {
            writer.heading(labels.byCategory, 14f)
            val total = report.totals.expense.coerceAtLeast(1)
            report.expenseByCategory.forEach { c ->
                writer.row("${c.name}  (${c.amount * 100 / total}%)", formatMoney(c.amount))
            }
            writer.gap()
        }
        if (report.bySource.isNotEmpty()) {
            writer.heading(labels.bySource, 14f)
            report.bySource.forEach { s ->
                writer.row(s.name, "${labels.moneyIn} ${formatMoney(s.inflow)}   ${labels.moneyOut} ${formatMoney(s.outflow)}")
            }
            writer.gap()
        }
        if (lines.isNotEmpty()) {
            writer.heading(labels.transactions, 14f)
            lines.forEach { l ->
                val what = listOfNotNull(l.payee, l.category ?: labels.uncategorised.takeIf { l.type == TransactionType.EXPENSE || l.type == TransactionType.INCOME }, l.note)
                    .distinct().joinToString(" · ")
                val signed = when (l.type) {
                    TransactionType.EXPENSE, TransactionType.LEND -> -l.amount
                    else -> l.amount
                }
                val where = when (l.type) {
                    TransactionType.TRANSFER -> "${l.from.orEmpty()} → ${l.to.orEmpty()}"
                    TransactionType.EXPENSE, TransactionType.LEND -> l.from.orEmpty()
                    TransactionType.INCOME, TransactionType.BORROW -> l.to.orEmpty()
                }
                writer.row("${l.date.format(day)}   $what", formatMoney(signed), detail = where)
            }
        }
        writer.finish()
        return ByteArrayOutputStream().use { out ->
            doc.writeTo(out)
            doc.close()
            out.toByteArray()
        }
    }

    private val day = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

    private class Writer(private val doc: PdfDocument, private val labels: PdfLabels) {
        private var number = 0
        private var page: PdfDocument.Page? = null
        private lateinit var canvas: Canvas
        private var y = 0f

        private val body = Paint().apply { textSize = 10.5f; isAntiAlias = true; color = 0xFF1C1B1F.toInt() }
        private val quiet = Paint(body).apply { color = 0xFF5F6368.toInt(); textSize = 9.5f }
        private val bold = Paint(body).apply { typeface = Typeface.DEFAULT_BOLD }
        private val rule = Paint().apply { color = 0xFFE0E0E0.toInt(); strokeWidth = 0.6f }

        init {
            newPage()
        }

        private fun newPage() {
            page?.let(::close)
            number++
            page = doc.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create())
            canvas = page!!.canvas
            y = MARGIN + 6f
        }

        private fun close(p: PdfDocument.Page) {
            p.canvas.drawText(labels.page(number), MARGIN, HEIGHT - MARGIN / 2, quiet)
            doc.finishPage(p)
        }

        private fun room(height: Float) {
            if (y + height > HEIGHT - MARGIN) newPage()
        }

        fun heading(text: String, size: Float) {
            room(size + LINE)
            val p = Paint(bold).apply { textSize = size }
            y += size
            canvas.drawText(text, MARGIN, y, p)
            y += LINE / 2
        }

        fun text(text: String, quiet: Boolean = false) {
            room(LINE)
            y += LINE
            canvas.drawText(text, MARGIN, y, if (quiet) this.quiet else body)
        }

        fun row(left: String, right: String, bold: Boolean = false, detail: String? = null) {
            val height = if (detail.isNullOrBlank()) LINE + 2 else LINE * 2
            room(height)
            y += LINE
            val p = if (bold) this.bold else body
            val rightWidth = p.measureText(right)
            canvas.drawText(fit(left, p, WIDTH - 2 * MARGIN - rightWidth - 12f), MARGIN, y, p)
            canvas.drawText(right, WIDTH - MARGIN - rightWidth, y, p)
            if (!detail.isNullOrBlank()) {
                y += LINE - 4
                canvas.drawText(fit(detail, quiet, WIDTH - 2 * MARGIN), MARGIN, y, quiet)
            }
            y += 4
            canvas.drawLine(MARGIN, y, WIDTH - MARGIN, y, rule)
        }

        fun gap() {
            y += LINE / 2
        }

        fun finish() {
            page?.let(::close)
            page = null
        }

        /** Shortens [text] with an ellipsis so it fits in [width]. */
        private fun fit(text: String, p: Paint, width: Float): String {
            if (p.measureText(text) <= width) return text
            var end = text.length
            while (end > 1 && p.measureText(text, 0, end) + p.measureText("…") > width) end--
            return text.substring(0, end) + "…"
        }
    }
}
