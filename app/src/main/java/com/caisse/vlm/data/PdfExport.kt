package com.caisse.vlm.data

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.text.Normalizer
import java.time.format.DateTimeFormatter
import java.util.zip.Deflater

/**
 * Writes the cash book as a PDF (A4 portrait), one section per year, each starting on a new page:
 * the [letterhead] on top of every page, the year's title, then the table
 * Date | Label | Income | Expense | Balance. The first row is the balance carried over from the previous
 * year; a page that continues ends with a "carried forward" row, and the next page starts with the same
 * balance ("brought forward"). The year ends with the totals and its closing balance.
 *
 * Plain PDF 1.4 written by hand (standard Helvetica fonts, the JPEG embedded as is): no Android API, so
 * the result is the same on every phone and can be checked by the unit tests.
 */
fun writeJournalPdf(out: OutputStream, sheets: List<YearSheet>, labels: ExportLabels, letterhead: Letterhead?) {
    require(sheets.isNotEmpty()) { "Nothing to export" }
    val pages = layoutJournalPdf(sheets, labels, letterhead)
    val pdf = PdfFile()
    val fonts = Font.entries.associateWith { f ->
        pdf.add("<< /Type /Font /Subtype /Type1 /BaseFont /${f.baseName} /Encoding /WinAnsiEncoding >>")
    }
    val left = letterhead?.left?.let { pdf.addImage(it) }
    val right = letterhead?.right?.let { pdf.addImage(it) }
    val resources = buildString {
        append("<< /Font << ")
        fonts.forEach { (f, id) -> append("/${f.resName} $id 0 R ") }
        append(">>")
        if (left != null || right != null) {
            append(" /XObject << ")
            if (left != null) append("/ImL $left 0 R ")
            if (right != null) append("/ImR $right 0 R ")
            append(">>")
        }
        append(" >>")
    }
    val pagesId = pdf.reserve()
    val pageIds = pages.mapIndexed { i, page ->
        val content = pdf.addStream(drawPage(page, i + 1, pages.size, labels, letterhead).toByteArray(Charsets.ISO_8859_1))
        pdf.add("<< /Type /Page /Parent $pagesId 0 R /MediaBox [0 0 $PAGE_W $PAGE_H] /Resources $resources /Contents $content 0 R >>")
    }
    pdf.set(pagesId, "<< /Type /Pages /Kids [${pageIds.joinToString(" ") { "$it 0 R" }}] /Count ${pageIds.size} >>")
    val catalog = pdf.add("<< /Type /Catalog /Pages $pagesId 0 R >>")
    val info = pdf.add("<< /Producer (Caisse VLM) /Title ${pdfString(labels.title(sheets.first().year))} >>")
    pdf.write(out, catalog, info)
}

/**
 * Letterhead of the association's papers, drawn on every page: [left] logo, the [lines] centered in bold,
 * [right] logo. Logos are JPEG files (null or unreadable = left out).
 */
class Letterhead(leftJpeg: ByteArray?, rightJpeg: ByteArray?, val lines: List<String>) {
    internal val left: JpegInfo? = leftJpeg?.let(JpegInfo::read)
    internal val right: JpegInfo? = rightJpeg?.let(JpegInfo::read)
}

// ---------------------------------------------------------------------------------------------------
// Layout: rows placed on pages, in top-down coordinates (points, origin at the top-left corner).

internal const val PAGE_W = 595.28
internal const val PAGE_H = 841.89
private const val MARGIN = 36.0
private const val CONTENT_W = PAGE_W - 2 * MARGIN
private const val HEADER_TOP = 24.0
/** Height of the letterhead band, and largest side of its logos. */
private const val LETTERHEAD_H = 78.0
private const val LOGO_SIZE = 74.0
private const val FOOTER_Y = PAGE_H - 22.0
private const val TABLE_BOTTOM = PAGE_H - 40.0
private const val FONT_SIZE = 8.5
private const val LEADING = 10.5
private const val CELL_PAD = 4.0

/** Column widths: date, label (the rest), income, expense, balance. */
private val COLUMNS: DoubleArray = run {
    val fixed = doubleArrayOf(58.0, 0.0, 78.0, 78.0, 88.0)
    fixed[1] = CONTENT_W - fixed.sum()
    fixed
}

internal enum class RowKind { HEADER, OPENING, BROUGHT_FORWARD, LINE, CARRIED_FORWARD, TOTAL }

/** A row of the table. [label] is already wrapped to the column width. */
internal data class PdfRow(
    val kind: RowKind,
    val date: String = "",
    val label: List<String> = emptyList(),
    val income: Long? = null,
    val expense: Long? = null,
    val balance: Long? = null,
) {
    /** The header row holds one title per column, on one line. */
    private val lineCount: Int get() = if (kind == RowKind.HEADER) 1 else maxOf(1, label.size)
    val height: Double get() = 2 * CELL_PAD + lineCount * LEADING - (LEADING - FONT_SIZE)
}

/** [signatures]: the year ends on this page, with the signature block under the table. */
internal data class PdfPage(val year: Int, val tableTop: Double, val rows: List<PdfRow>, val signatures: Boolean = false)

/** Signature block: gap under the table, titles, room to sign, signature line. */
private const val SIGNATURE_GAP = 26.0
private const val SIGNATURE_ROOM = 58.0
internal const val SIGNATURES_H = SIGNATURE_GAP + 12.0 + SIGNATURE_ROOM

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

internal fun layoutJournalPdf(sheets: List<YearSheet>, labels: ExportLabels, letterhead: Letterhead?): List<PdfPage> {
    val tableTop = titleTop(letterhead) + 20.0 + (if (labels.note != null) 12.0 else 0.0)
    val labelWidth = COLUMNS[1] - 2 * CELL_PAD
    fun wrapBold(s: String) = wrap(s, Font.BOLD, labelWidth)
    val headerRow = PdfRow(RowKind.HEADER, label = labels.headers)
    val pages = ArrayList<PdfPage>()
    for (sheet in sheets) {
        var rows = arrayListOf(headerRow, PdfRow(RowKind.OPENING, label = wrapBold(labels.openingLabel(sheet.year - 1)), balance = sheet.carried))
        var y = tableTop + rows.sumOf { it.height }
        var linesOnPage = 0
        var balance = sheet.carried
        val total = PdfRow(RowKind.TOTAL, label = wrapBold(labels.total), income = sheet.totals.totalIn,
            expense = sheet.totals.totalOut, balance = sheet.closing)
        val carryHeight = PdfRow(RowKind.CARRIED_FORWARD, label = wrapBold(labels.carriedForward)).height
        sheet.lines.forEachIndexed { i, m ->
            val row = PdfRow(
                RowKind.LINE,
                date = m.date.format(DATE_FORMAT),
                label = wrap(m.label, Font.REGULAR, labelWidth),
                income = m.amount.takeIf { m.type == MovementType.IN },
                expense = m.amount.takeIf { m.type == MovementType.OUT },
                balance = balance + m.signedAmount,
            )
            // Room for the row and for what must follow it on the same page.
            // The last movement stays with the totals and the signatures.
            val after = if (i == sheet.lines.lastIndex) total.height + SIGNATURES_H else carryHeight
            if (linesOnPage > 0 && y + row.height + after > TABLE_BOTTOM) {
                rows.add(PdfRow(RowKind.CARRIED_FORWARD, label = wrapBold(labels.carriedForward), balance = balance))
                pages.add(PdfPage(sheet.year, tableTop, rows))
                rows = arrayListOf(headerRow, PdfRow(RowKind.BROUGHT_FORWARD, label = wrapBold(labels.broughtForward), balance = balance))
                y = tableTop + rows.sumOf { it.height }
                linesOnPage = 0
            }
            rows.add(row)
            y += row.height
            linesOnPage++
            balance += m.signedAmount
        }
        rows.add(total)
        pages.add(PdfPage(sheet.year, tableTop, rows, signatures = true))
    }
    return pages
}

/** Top of the title block: under the letterhead and its rule. */
private fun titleTop(letterhead: Letterhead?): Double =
    if (letterhead == null) MARGIN else HEADER_TOP + LETTERHEAD_H + 18.0

/** Greedy word wrap; a word wider than the column is cut. */
internal fun wrap(text: String, font: Font, width: Double, size: Double = FONT_SIZE): List<String> {
    val words = pdfText(text).split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return listOf("")
    val lines = ArrayList<String>()
    var line = ""
    for (word in words) {
        val candidate = if (line.isEmpty()) word else "$line $word"
        if (font.width(candidate, size) <= width) {
            line = candidate
            continue
        }
        if (line.isNotEmpty()) lines.add(line)
        var rest = word
        while (font.width(rest, size) > width) {
            var n = rest.length - 1
            while (n > 1 && font.width(rest.take(n), size) > width) n--
            lines.add(rest.take(n))
            rest = rest.drop(n)
        }
        line = rest
    }
    if (line.isNotEmpty()) lines.add(line)
    return lines
}

// ---------------------------------------------------------------------------------------------------
// Drawing.

private fun drawPage(page: PdfPage, number: Int, count: Int, labels: ExportLabels, letterhead: Letterhead?): String {
    val c = PdfCanvas()
    if (letterhead != null) drawLetterhead(c, letterhead)
    val top = titleTop(letterhead)
    c.text(MARGIN, top + 12, labels.title(page.year), Font.BOLD, 13.0)
    if (labels.note != null) {
        c.text(MARGIN, top + 25, ellipsize(labels.note, Font.REGULAR, 8.0, CONTENT_W), Font.REGULAR, 8.0, gray = 0.35)
    }

    var y = page.tableTop
    for (row in page.rows) {
        drawRow(c, row, y)
        y += row.height
    }
    if (page.signatures) drawSignatures(c, labels.signatures, y + SIGNATURE_GAP)

    c.line(MARGIN, FOOTER_Y - 10, PAGE_W - MARGIN, FOOTER_Y - 10, 0.4, 0.6)
    c.text(MARGIN, FOOTER_Y, ellipsize(labels.footer, Font.REGULAR, 7.5, CONTENT_W - 80), Font.REGULAR, 7.5, gray = 0.4)
    val pageText = pdfText(labels.pageNumber(number, count))
    c.text(PAGE_W - MARGIN - Font.REGULAR.width(pageText, 7.5), FOOTER_Y, pageText, Font.REGULAR, 7.5, gray = 0.4)
    return c.toString()
}

/**
 * Like the association's letterhead: the logos at both ends, slightly inset, and between them the lines
 * centered on the page, in bold capitals, as large as the space allows (11 pt at most).
 */
private fun drawLetterhead(c: PdfCanvas, lh: Letterhead) {
    val inset = 8.0
    fun logo(name: String, img: JpegInfo, alignLeft: Boolean) {
        val scale = minOf(LOGO_SIZE / img.width, LOGO_SIZE / img.height)
        val w = img.width * scale
        val h = img.height * scale
        val x = if (alignLeft) MARGIN + inset + (LOGO_SIZE - w) / 2 else PAGE_W - MARGIN - inset - LOGO_SIZE + (LOGO_SIZE - w) / 2
        c.image(name, x, HEADER_TOP + (LETTERHEAD_H - h) / 2, w, h)
    }
    lh.left?.let { logo("ImL", it, alignLeft = true) }
    lh.right?.let { logo("ImR", it, alignLeft = false) }

    val lines = lh.lines.map(::pdfText).filter { it.isNotBlank() }
    if (lines.isNotEmpty()) {
        // The text sits between the logo slots, centered on the page.
        val room = CONTENT_W - 2 * (inset + LOGO_SIZE + 10.0)
        val widest = lines.maxOf { Font.BOLD.width(it, 1.0) }
        val size = minOf(11.0, room / widest)
        val leading = size * 1.45
        val capHeight = size * 0.72
        val blockHeight = (lines.size - 1) * leading + capHeight
        var baseline = HEADER_TOP + (LETTERHEAD_H - blockHeight) / 2 + capHeight
        for (line in lines) {
            c.text((PAGE_W - Font.BOLD.width(line, size)) / 2, baseline, line, Font.BOLD, size)
            baseline += leading
        }
    }
    val rule = HEADER_TOP + LETTERHEAD_H + 8
    c.line(MARGIN, rule, PAGE_W - MARGIN, rule, 0.8, 0.35)
}

/** One column per signatory: title centered, room to sign, then a line to sign on. */
private fun drawSignatures(c: PdfCanvas, titles: List<String>, top: Double) {
    if (titles.isEmpty()) return
    val col = CONTENT_W / titles.size
    titles.forEachIndexed { i, raw ->
        val x = MARGIN + i * col
        val title = ellipsize(raw, Font.BOLD, 9.5, col - 8)
        c.text(x + (col - Font.BOLD.width(title, 9.5)) / 2, top + 9.5, title, Font.BOLD, 9.5)
        val lineY = top + 12.0 + SIGNATURE_ROOM
        c.line(x + col * 0.15, lineY, x + col * 0.85, lineY, 0.6, 0.45)
    }
}

private fun drawRow(c: PdfCanvas, row: PdfRow, top: Double) {
    val h = row.height
    val fill = when (row.kind) {
        RowKind.HEADER -> 0.85
        RowKind.TOTAL -> 0.88
        RowKind.OPENING, RowKind.BROUGHT_FORWARD, RowKind.CARRIED_FORWARD -> 0.95
        RowKind.LINE -> null
    }
    if (fill != null) c.fillRect(MARGIN, top, CONTENT_W, h, fill)
    var x = MARGIN
    for (w in COLUMNS) {
        c.strokeRect(x, top, w, h)
        x += w
    }
    val baseline = top + CELL_PAD + FONT_SIZE * 0.8
    val bold = row.kind != RowKind.LINE
    val font = if (bold) Font.BOLD else Font.REGULAR
    val xs = DoubleArray(COLUMNS.size).also { a -> var acc = MARGIN; COLUMNS.forEachIndexed { i, w -> a[i] = acc; acc += w } }

    if (row.kind == RowKind.HEADER) {
        row.label.forEachIndexed { i, title ->
            val t = ellipsize(title, Font.BOLD, FONT_SIZE, COLUMNS[i] - 2 * CELL_PAD)
            c.text(xs[i] + (COLUMNS[i] - Font.BOLD.width(t, FONT_SIZE)) / 2, baseline, t, Font.BOLD, FONT_SIZE)
        }
        return
    }
    if (row.date.isNotEmpty()) c.text(xs[0] + CELL_PAD, baseline, row.date, font, FONT_SIZE)
    row.label.forEachIndexed { i, line -> c.text(xs[1] + CELL_PAD, baseline + i * LEADING, line, font, FONT_SIZE) }
    fun amount(col: Int, v: Long?, red: Boolean = false) {
        if (v == null) return
        val t = formatAmount(v)
        val tx = xs[col] + COLUMNS[col] - CELL_PAD - font.width(t, FONT_SIZE)
        c.text(tx, baseline, t, font, FONT_SIZE, red = red && v < 0)
    }
    amount(2, row.income)
    amount(3, row.expense)
    amount(4, row.balance, red = true)
}

/** "4 115 400", "-12 000". */
internal fun formatAmount(v: Long): String {
    val digits = kotlin.math.abs(v).toString().reversed().chunked(3).joinToString(" ").reversed()
    return if (v < 0) "-$digits" else digits
}

private fun ellipsize(text: String, font: Font, size: Double, width: Double): String {
    val t = pdfText(text)
    if (font.width(t, size) <= width) return t
    var n = t.length
    while (n > 0 && font.width(t.take(n) + "…", size) > width) n--
    return t.take(n).trimEnd() + "…"
}

/** Content-stream operators, in top-down coordinates. */
private class PdfCanvas {
    private val sb = StringBuilder()
    private fun n(v: Double) = "%.2f".format(java.util.Locale.ROOT, v)
    private fun fy(y: Double) = PAGE_H - y

    fun fillRect(x: Double, top: Double, w: Double, h: Double, gray: Double) {
        sb.append("${n(gray)} g ${n(x)} ${n(fy(top + h))} ${n(w)} ${n(h)} re f\n")
    }

    fun strokeRect(x: Double, top: Double, w: Double, h: Double) {
        sb.append("0.5 w 0.45 G ${n(x)} ${n(fy(top + h))} ${n(w)} ${n(h)} re S\n")
    }

    fun line(x1: Double, y1: Double, x2: Double, y2: Double, width: Double, gray: Double) {
        sb.append("${n(width)} w ${n(gray)} G ${n(x1)} ${n(fy(y1))} m ${n(x2)} ${n(fy(y2))} l S\n")
    }

    fun text(x: Double, baseline: Double, text: String, font: Font, size: Double, gray: Double = 0.0, red: Boolean = false) {
        val color = if (red) "0.75 0 0 rg" else "${n(gray)} g"
        sb.append("BT $color /${font.resName} ${n(size)} Tf ${n(x)} ${n(fy(baseline))} Td ${pdfString(text)} Tj ET\n")
    }

    fun image(name: String, x: Double, top: Double, w: Double, h: Double) {
        sb.append("q ${n(w)} 0 0 ${n(h)} ${n(x)} ${n(fy(top + h))} cm /$name Do Q\n")
    }

    override fun toString() = sb.toString()
}

// ---------------------------------------------------------------------------------------------------
// Fonts: the standard Helvetica of every PDF reader, WinAnsi encoding (French and Malagasy letters).

internal enum class Font(val baseName: String, val resName: String, private val widths: IntArray) {
    REGULAR("Helvetica", "F1", HELVETICA_WIDTHS),
    BOLD("Helvetica-Bold", "F2", HELVETICA_BOLD_WIDTHS);

    /** Width in points of [text] (already passed through [pdfText]). */
    fun width(text: String, size: Double): Double =
        text.sumOf { ch -> widths[(winAnsi(ch) ?: '?'.code) - 32] } * size / 1000.0
}

/** WinAnsi code of [c], or null when the standard fonts cannot show it. */
private fun winAnsi(c: Char): Int? = when (c.code) {
    in 0x20..0x7E, in 0xA0..0xFF -> c.code
    else -> WIN_ANSI_EXTRA[c]
}

private val WIN_ANSI_EXTRA = mapOf(
    '€' to 0x80, '‚' to 0x82, 'ƒ' to 0x83, '„' to 0x84, '…' to 0x85, '†' to 0x86, '‡' to 0x87, 'ˆ' to 0x88,
    '‰' to 0x89, 'Š' to 0x8A, '‹' to 0x8B, 'Œ' to 0x8C, 'Ž' to 0x8E, '‘' to 0x91, '’' to 0x92, '“' to 0x93,
    '”' to 0x94, '•' to 0x95, '–' to 0x96, '—' to 0x97, '˜' to 0x98, '™' to 0x99, 'š' to 0x9A, '›' to 0x9B,
    'œ' to 0x9C, 'ž' to 0x9E, 'Ÿ' to 0x9F,
)

/** Text the standard fonts can show: composed accents, single spaces, "?" for the rest. */
internal fun pdfText(s: String): String = buildString {
    for (ch in Normalizer.normalize(s, Normalizer.Form.NFC)) {
        when {
            ch == '\n' || ch == '\r' || ch == '\t' -> append(' ')
            ch.isISOControl() -> Unit
            ch.isLowSurrogate() -> Unit
            ch.isHighSurrogate() -> append('?')
            winAnsi(ch) != null -> append(ch)
            else -> append('?')
        }
    }
}

/** PDF literal string in WinAnsi bytes, non-ASCII written as octal escapes. */
private fun pdfString(s: String): String = buildString {
    append('(')
    for (ch in pdfText(s)) {
        val code = winAnsi(ch) ?: '?'.code
        when {
            code == '('.code || code == ')'.code || code == '\\'.code -> append('\\').append(code.toChar())
            code in 0x20..0x7E -> append(code.toChar())
            else -> append('\\').append(code.toString(8).padStart(3, '0'))
        }
    }
    append(')')
}

private val HELVETICA_WIDTHS = intArrayOf(
        278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278,
        556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556,
        1015, 667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778,
        667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556,
        333, 556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556,
        556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584, 761,
        556, 0, 222, 556, 333, 1000, 556, 556, 333, 1000, 667, 333, 1000, 0, 611, 0,
        0, 222, 222, 333, 333, 350, 556, 1000, 333, 1000, 500, 333, 944, 0, 500, 667,
        278, 333, 556, 556, 556, 556, 260, 556, 333, 737, 370, 556, 584, 333, 737, 333,
        400, 584, 333, 333, 333, 556, 537, 278, 333, 333, 365, 556, 834, 834, 834, 611,
        667, 667, 667, 667, 667, 667, 1000, 722, 667, 667, 667, 667, 278, 278, 278, 278,
        722, 722, 778, 778, 778, 778, 778, 584, 778, 722, 722, 722, 722, 667, 667, 611,
        556, 556, 556, 556, 556, 556, 889, 500, 556, 556, 556, 556, 278, 278, 278, 278,
        556, 556, 556, 556, 556, 556, 556, 584, 611, 556, 556, 556, 556, 500, 556, 500,
)

private val HELVETICA_BOLD_WIDTHS = intArrayOf(
        278, 333, 474, 556, 556, 889, 722, 238, 333, 333, 389, 584, 278, 333, 278, 278,
        556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 333, 333, 584, 584, 584, 611,
        975, 722, 722, 722, 722, 667, 611, 778, 722, 278, 556, 722, 611, 833, 722, 778,
        667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 333, 278, 333, 584, 556,
        333, 556, 611, 556, 611, 556, 333, 611, 611, 278, 278, 556, 278, 889, 611, 611,
        611, 611, 389, 556, 333, 611, 556, 778, 556, 556, 500, 389, 280, 389, 584, 761,
        556, 0, 278, 556, 500, 1000, 556, 556, 333, 1000, 667, 333, 1000, 0, 611, 0,
        0, 278, 278, 500, 500, 350, 556, 1000, 333, 1000, 556, 333, 944, 0, 500, 667,
        278, 333, 556, 556, 556, 556, 280, 556, 333, 737, 370, 556, 584, 333, 737, 333,
        400, 584, 333, 333, 333, 611, 556, 278, 333, 333, 365, 556, 834, 834, 834, 611,
        722, 722, 722, 722, 722, 722, 1000, 722, 667, 667, 667, 667, 278, 278, 278, 278,
        722, 722, 778, 778, 778, 778, 778, 584, 778, 722, 722, 722, 722, 667, 667, 611,
        556, 556, 556, 556, 556, 556, 889, 556, 556, 556, 556, 556, 278, 278, 278, 278,
        611, 611, 611, 611, 611, 611, 611, 584, 611, 611, 611, 611, 611, 556, 611, 556,
)

// ---------------------------------------------------------------------------------------------------
// File structure.

/** Size and colors of a baseline / progressive JPEG, read from its SOF segment. */
internal class JpegInfo(val bytes: ByteArray, val width: Int, val height: Int, val components: Int) {
    companion object {
        fun read(bytes: ByteArray): JpegInfo? {
            fun u8(i: Int) = bytes[i].toInt() and 0xFF
            fun u16(i: Int) = (u8(i) shl 8) or u8(i + 1)
            if (bytes.size < 4 || u8(0) != 0xFF || u8(1) != 0xD8) return null
            var i = 2
            while (i + 9 < bytes.size) {
                if (u8(i) != 0xFF) return null
                val marker = u8(i + 1)
                if (marker == 0xFF) { i++; continue }
                if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                    val components = u8(i + 9)
                    if (components != 1 && components != 3) return null
                    return JpegInfo(bytes, width = u16(i + 7), height = u16(i + 5), components = components)
                }
                i += 2 + u16(i + 2)
            }
            return null
        }
    }
}

private class PdfFile {
    private val objects = ArrayList<ByteArray?>()

    fun reserve(): Int {
        objects.add(null)
        return objects.size
    }

    fun set(id: Int, body: String) {
        objects[id - 1] = body.toByteArray(Charsets.ISO_8859_1)
    }

    fun add(body: String): Int = reserve().also { set(it, body) }

    private fun addRaw(dict: String, data: ByteArray): Int {
        val o = ByteArrayOutputStream()
        o.write("$dict\nstream\n".toByteArray(Charsets.ISO_8859_1))
        o.write(data)
        o.write("\nendstream".toByteArray(Charsets.ISO_8859_1))
        objects.add(o.toByteArray())
        return objects.size
    }

    fun addStream(data: ByteArray): Int {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        deflater.setInput(data)
        deflater.finish()
        val o = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!deflater.finished()) o.write(buf, 0, deflater.deflate(buf))
        deflater.end()
        val z = o.toByteArray()
        return addRaw("<< /Length ${z.size} /Filter /FlateDecode >>", z)
    }

    fun addImage(jpeg: JpegInfo): Int {
        val space = if (jpeg.components == 1) "/DeviceGray" else "/DeviceRGB"
        return addRaw("<< /Type /XObject /Subtype /Image /Width ${jpeg.width} /Height ${jpeg.height} " +
            "/ColorSpace $space /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpeg.bytes.size} >>", jpeg.bytes)
    }

    fun write(out: OutputStream, root: Int, info: Int) {
        val o = ByteArrayOutputStream()
        o.write("%PDF-1.4\n%âãÏÓ\n".toByteArray(Charsets.ISO_8859_1))
        val offsets = IntArray(objects.size)
        objects.forEachIndexed { i, body ->
            offsets[i] = o.size()
            o.write("${i + 1} 0 obj\n".toByteArray(Charsets.ISO_8859_1))
            o.write(checkNotNull(body) { "object ${i + 1} not written" })
            o.write("\nendobj\n".toByteArray(Charsets.ISO_8859_1))
        }
        val xref = o.size()
        val sb = StringBuilder("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { sb.append(it.toString().padStart(10, '0')).append(" 00000 n \n") }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root $root 0 R /Info $info 0 R >>\nstartxref\n$xref\n%%EOF\n")
        o.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
        out.write(o.toByteArray())
        out.flush()
    }
}
