package com.example.netlogger

/** What goes on the page: a heading, a few lines of information, and one table. */
class PdfTable(
    val title: String,
    val infoLines: List<String>,
    val headers: List<String>,
    /** Column widths in points; they should add up to 720 for a landscape letter page. */
    val widths: List<Int>,
    val rows: List<List<String>>,
    /** Shown at the bottom left of every page. */
    val footer: String,
)

/**
 * A small PDF writer with no dependencies, so the same code runs on desktop and Android.
 * It makes landscape US Letter pages with one table, in the standard Helvetica fonts.
 */
object PdfWriter {
    private const val PAGE_W = 792
    private const val PAGE_H = 612
    private const val MARGIN = 36
    private const val BOTTOM = 48
    private const val SIZE = 8
    private const val LINE = 10
    private const val PAD = 3

    // Helvetica widths (1000 units per em) for the characters 32..126.
    private val WIDTHS = intArrayOf(
        278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278,
        556, 556, 556, 556, 556, 556, 556, 556, 556, 556,
        278, 278, 584, 584, 584, 556, 1015,
        667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778, 667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611,
        278, 278, 278, 469, 556, 333,
        556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556, 556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500,
        334, 260, 334, 584,
    )

    /** Only plain ASCII goes into the file; anything else is replaced. */
    private fun clean(text: String): String = buildString {
        for (ch in text) {
            when {
                ch == '\u00b7' || ch == '\u2013' || ch == '\u2014' -> append('-')
                ch == '\u2018' || ch == '\u2019' -> append('\'')
                ch == '\u201c' || ch == '\u201d' -> append('"')
                ch.code in 32..126 -> append(ch)
                ch == '\t' || ch == '\n' || ch == '\r' -> append(' ')
                else -> append('?')
            }
        }
    }

    private fun width(text: String, size: Int, bold: Boolean = false): Double {
        var total = 0
        for (ch in text) total += WIDTHS[(ch.code - 32).coerceIn(0, WIDTHS.lastIndex)]
        return total * size / 1000.0 * (if (bold) 1.06 else 1.0)
    }

    private fun escape(text: String): String =
        text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")

    /** Breaks [text] into lines no wider than [maxWidth], splitting a very long word if it has to. */
    private fun wrap(text: String, maxWidth: Double, size: Int): List<String> {
        val lines = mutableListOf<String>()
        for (paragraph in text.split('\n').map { clean(it) }) {
            var line = ""
            for (word in paragraph.split(' ').filter { it.isNotEmpty() }) {
                var w = word
                while (width(w, size) > maxWidth && w.length > 1) {
                    var cut = w.length - 1
                    while (cut > 1 && width(w.substring(0, cut), size) > maxWidth) cut--
                    if (line.isNotEmpty()) {
                        lines += line
                        line = ""
                    }
                    lines += w.substring(0, cut)
                    w = w.substring(cut)
                }
                val candidate = if (line.isEmpty()) w else "$line $w"
                if (width(candidate, size) <= maxWidth) {
                    line = candidate
                } else {
                    if (line.isNotEmpty()) lines += line
                    line = w
                }
            }
            lines += line
        }
        return lines.ifEmpty { listOf("") }
    }

    /** One page of drawing operations, positioned from the top-left corner. */
    private class Page {
        val ops = StringBuilder()

        fun text(x: Int, top: Int, text: String, size: Int, bold: Boolean = false) {
            val y = PAGE_H - top
            ops.append("BT /${if (bold) "F2" else "F1"} $size Tf $x $y Td (${escape(text)}) Tj ET\n")
        }

        fun fill(x: Int, top: Int, w: Int, h: Int, gray: String) {
            ops.append("$gray g $x ${PAGE_H - top - h} $w $h re f 0 g\n")
        }

        fun line(x1: Int, x2: Int, top: Int) {
            val y = PAGE_H - top
            ops.append("0.75 G 0.5 w $x1 $y m $x2 $y l S 0 G\n")
        }
    }

    fun build(t: PdfTable): ByteArray {
        val pages = mutableListOf<Page>()
        var page = Page().also { pages += it }
        var y = MARGIN

        page.text(MARGIN, y + 16, clean(t.title), 16, bold = true)
        y += 26
        t.infoLines.forEachIndexed { i, info ->
            page.text(MARGIN, y + 10, clean(info), if (i == 0) 11 else 10)
            y += if (i == 0) 17 else 14
        }
        y += 8

        val tableLeft = MARGIN
        val tableRight = MARGIN + t.widths.sum()

        fun headerRow() {
            page.fill(tableLeft, y, t.widths.sum(), 15, "0.85")
            var x = tableLeft
            t.headers.forEachIndexed { i, h ->
                page.text(x + PAD, y + 10, clean(h), SIZE, bold = true)
                x += t.widths[i]
            }
            y += 15
        }

        headerRow()
        t.rows.forEachIndexed { index, row ->
            val cells = row.mapIndexed { i, cell -> wrap(cell, t.widths[i] - 2.0 * PAD, SIZE) }
            val height = (cells.maxOfOrNull { it.size } ?: 1) * LINE + 2 * PAD
            if (y + height > PAGE_H - BOTTOM) {
                page = Page().also { pages += it }
                y = MARGIN
                headerRow()
            }
            if (index % 2 == 1) page.fill(tableLeft, y, t.widths.sum(), height, "0.96")
            var x = tableLeft
            cells.forEachIndexed { i, lines ->
                lines.forEachIndexed { n, text ->
                    if (text.isNotEmpty()) page.text(x + PAD, y + PAD + SIZE + n * LINE - 1, text, SIZE)
                }
                x += t.widths[i]
            }
            y += height
            page.line(tableLeft, tableRight, y)
        }
        if (t.rows.isEmpty()) {
            page.text(tableLeft + PAD, y + 12, "Nothing was logged.", SIZE)
        }

        pages.forEachIndexed { i, p ->
            p.text(MARGIN, PAGE_H - 24, clean(t.footer), 8)
            val label = "Page ${i + 1} of ${pages.size}"
            p.text(PAGE_W - MARGIN - width(label, 8).toInt(), PAGE_H - 24, label, 8)
        }
        return assemble(pages)
    }

    private fun assemble(pages: List<Page>): ByteArray {
        val objects = mutableListOf<String>()
        objects += "<< /Type /Catalog /Pages 2 0 R >>"
        val kids = pages.indices.joinToString(" ") { "${5 + 2 * it} 0 R" }
        objects += "<< /Type /Pages /Kids [$kids] /Count ${pages.size} >>"
        objects += "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>"
        objects += "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>"
        pages.forEachIndexed { i, p ->
            objects += "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $PAGE_W $PAGE_H] " +
                "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents ${6 + 2 * i} 0 R >>"
            val body = p.ops.toString()
            objects += "<< /Length ${body.length} >>\nstream\n$body\nendstream"
        }

        val out = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        objects.forEachIndexed { i, o ->
            offsets += out.length
            out.append("${i + 1} 0 obj\n$o\nendobj\n")
        }
        val xref = out.length
        out.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { out.append(it.toString().padStart(10, '0')).append(" 00000 n \n") }
        out.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return out.toString().encodeToByteArray()
    }
}
