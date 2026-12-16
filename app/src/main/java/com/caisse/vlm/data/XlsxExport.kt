package com.caisse.vlm.data

import java.io.OutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes the cash book as an .xlsx workbook, one tab per year, laid out like the association's sheet
 * ("Caisse 31déc2023"), with column titles on top: row 1 = titles (frozen), row 2 = carried balance
 * ("Solde au 31/12/2022" in B, amount in E), then one row per movement (A date, B label, C income,
 * D expense, E balance formula "=E2+C3-D3"), then the totals.
 *
 * Formulas carry their computed value, so the file reads right even where nothing recalculates.
 */
fun writeJournalXlsx(out: OutputStream, sheets: List<YearSheet>, labels: ExportLabels) {
    require(sheets.isNotEmpty()) { "Nothing to export" }
    val names = uniqueSheetNames(sheets.map { labels.sheetName(it.year) })
    ZipOutputStream(out).use { zip ->
        fun put(path: String, content: String) {
            zip.putNextEntry(ZipEntry(path))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        put("[Content_Types].xml", contentTypes(sheets.size))
        put("_rels/.rels", ROOT_RELS)
        put("xl/workbook.xml", workbook(names))
        put("xl/_rels/workbook.xml.rels", workbookRels(sheets.size))
        put("xl/styles.xml", STYLES)
        sheets.forEachIndexed { i, s -> put("xl/worksheets/sheet${i + 1}.xml", worksheet(s, labels)) }
    }
}

// ---------------------------------------------------------------------------------------------------
// Workbook parts.

private const val XML_HEAD = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
private const val NS_MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val NS_REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

private fun contentTypes(n: Int) = buildString {
    append(XML_HEAD)
    append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
    append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
    append("""<Default Extension="xml" ContentType="application/xml"/>""")
    append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
    append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
    for (i in 1..n) {
        append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
    }
    append("</Types>")
}

private const val ROOT_RELS = XML_HEAD +
    """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
    """<Relationship Id="rId1" Type="$NS_REL/officeDocument" Target="xl/workbook.xml"/>""" +
    "</Relationships>"

private fun workbook(names: List<String>) = buildString {
    append(XML_HEAD)
    append("""<workbook xmlns="$NS_MAIN" xmlns:r="$NS_REL">""")
    // The last tab (most recent year) opens first.
    append("""<bookViews><workbookView activeTab="${names.size - 1}"/></bookViews><sheets>""")
    names.forEachIndexed { i, name -> append("""<sheet name="${xml(name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""") }
    append("""</sheets><calcPr calcId="191029" fullCalcOnLoad="1"/></workbook>""")
}

private fun workbookRels(n: Int) = buildString {
    append(XML_HEAD)
    append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
    for (i in 1..n) append("""<Relationship Id="rId$i" Type="$NS_REL/worksheet" Target="worksheets/sheet$i.xml"/>""")
    append("""<Relationship Id="rId${n + 1}" Type="$NS_REL/styles" Target="styles.xml"/>""")
    append("</Relationships>")
}

/**
 * Styles of the association's sheet: Calibri 10, thin borders around the cash-book cells, amounts as
 * "4 115 400" (accounting format, "-" for zero), dates as dd/mm/yyyy.
 */
private object Style {
    const val BORDER = 1          // empty bordered cell
    const val BOLD = 2            // B1 "Solde au …"
    const val BOLD_AMOUNT = 3     // E1 carried balance
    const val DATE = 4            // column A
    const val TEXT = 5            // column B
    const val AMOUNT = 6          // columns C, D, E
    const val TOTAL_AMOUNT = 7    // totals row
    const val TOTAL_LABEL = 8
    const val HEADER = 9          // column titles
}

private const val STYLES = XML_HEAD +
    """<styleSheet xmlns="$NS_MAIN">""" +
    """<numFmts count="2">""" +
    """<numFmt numFmtId="164" formatCode="_-* #,##0_-;\-* #,##0_-;_-* &quot;-&quot;_-;_-@_-"/>""" +
    """<numFmt numFmtId="165" formatCode="dd/mm/yyyy"/>""" +
    "</numFmts>" +
    """<fonts count="2">""" +
    """<font><sz val="10"/><name val="Calibri"/><family val="2"/></font>""" +
    """<font><b/><sz val="10"/><name val="Calibri"/><family val="2"/></font>""" +
    "</fonts>" +
    """<fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>""" +
    """<fill><patternFill patternType="solid"><fgColor rgb="FFD9D9D9"/><bgColor indexed="64"/></patternFill></fill></fills>""" +
    """<borders count="2">""" +
    "<border><left/><right/><top/><bottom/><diagonal/></border>" +
    """<border><left style="thin"><color auto="1"/></left><right style="thin"><color auto="1"/></right>""" +
    """<top style="thin"><color auto="1"/></top><bottom style="thin"><color auto="1"/></bottom><diagonal/></border>""" +
    "</borders>" +
    """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
    """<cellXfs count="10">""" +
    """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
    """<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>""" +
    """<xf numFmtId="0" fontId="1" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1"/>""" +
    """<xf numFmtId="164" fontId="1" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1"/>""" +
    """<xf numFmtId="165" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"/>""" +
    """<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="left"/></xf>""" +
    """<xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center"/></xf>""" +
    """<xf numFmtId="164" fontId="1" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1" applyAlignment="1"><alignment horizontal="center"/></xf>""" +
    """<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment horizontal="right"/></xf>""" +
    """<xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>""" +
    "</cellXfs>" +
    """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
    "</styleSheet>"

private fun worksheet(s: YearSheet, labels: ExportLabels): String = buildString {
    append(XML_HEAD)
    append("""<worksheet xmlns="$NS_MAIN" xmlns:r="$NS_REL">""")
    // Column titles stay visible while scrolling.
    append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>""")
    append("""<selection pane="bottomLeft" activeCell="A2" sqref="A2"/></sheetView></sheetViews>""")
    append("""<sheetFormatPr defaultRowHeight="12.75"/>""")
    append("<cols>")
    listOf(11.0, 45.29, 12.43, 12.43, 17.14).forEachIndexed { i, w ->
        append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""")
    }
    append("</cols><sheetData>")

    // Row 1: column titles.
    row(1, height = 18.0) {
        labels.headers.forEachIndexed { i, h -> text("${'A' + i}1", h, Style.HEADER) }
    }

    // Row 2: balance carried over from the previous year.
    row(2) {
        blank("A2", Style.BORDER)
        text("B2", labels.openingLabel(s.year - 1), Style.BOLD)
        blank("C2", Style.BORDER)
        blank("D2", Style.BORDER)
        number("E2", s.carried, Style.BOLD_AMOUNT)
    }

    var balance = s.carried
    s.lines.forEachIndexed { i, m ->
        val r = i + 3
        balance += m.signedAmount
        row(r) {
            date("A$r", m.date)
            text("B$r", m.label, Style.TEXT)
            if (m.type == MovementType.IN) number("C$r", m.amount, Style.AMOUNT) else blank("C$r", Style.AMOUNT)
            if (m.type == MovementType.OUT) number("D$r", m.amount, Style.AMOUNT) else blank("D$r", Style.AMOUNT)
            formula("E$r", "E${r - 1}+C$r-D$r", balance, Style.AMOUNT)
        }
    }

    // Totals, one row below the last movement.
    val last = s.lines.size + 2
    val t = last + 2
    val totals = s.totals
    row(t) {
        text("B$t", labels.total, Style.TOTAL_LABEL)
        if (s.lines.isEmpty()) {
            number("C$t", 0, Style.TOTAL_AMOUNT)
            number("D$t", 0, Style.TOTAL_AMOUNT)
        } else {
            formula("C$t", "SUM(C3:C$last)", totals.totalIn, Style.TOTAL_AMOUNT)
            formula("D$t", "SUM(D3:D$last)", totals.totalOut, Style.TOTAL_AMOUNT)
        }
        formula("E$t", "E$last", s.closing, Style.TOTAL_AMOUNT)
    }

    append("</sheetData>")
    append("""<pageMargins left="0.7" right="0.7" top="0.75" bottom="0.75" header="0.3" footer="0.3"/>""")
    append("</worksheet>")
}

private class RowWriter(private val sb: StringBuilder) {
    fun blank(ref: String, style: Int) {
        sb.append("""<c r="$ref" s="$style"/>""")
    }

    fun text(ref: String, value: String, style: Int) {
        sb.append("""<c r="$ref" s="$style" t="inlineStr"><is><t xml:space="preserve">${xml(value)}</t></is></c>""")
    }

    fun number(ref: String, value: Long, style: Int) {
        sb.append("""<c r="$ref" s="$style"><v>$value</v></c>""")
    }

    fun date(ref: String, d: LocalDate) {
        sb.append("""<c r="$ref" s="${Style.DATE}"><v>${excelSerial(d)}</v></c>""")
    }

    fun formula(ref: String, f: String, cached: Long, style: Int) {
        sb.append("""<c r="$ref" s="$style"><f>$f</f><v>$cached</v></c>""")
    }
}

private fun StringBuilder.row(r: Int, height: Double? = null, cells: RowWriter.() -> Unit) {
    append(if (height == null) """<row r="$r">""" else """<row r="$r" ht="$height" customHeight="1">""")
    RowWriter(this).cells()
    append("</row>")
}

/** Excel day number (1900 date system): days since 30/12/1899. */
internal fun excelSerial(d: LocalDate): Long = d.toEpochDay() + 25569

/** Escapes XML text and drops the control characters XML 1.0 refuses. */
private fun xml(s: String): String = buildString(s.length) {
    for (c in s) when {
        c == '&' -> append("&amp;")
        c == '<' -> append("&lt;")
        c == '>' -> append("&gt;")
        c == '"' -> append("&quot;")
        c < ' ' && c != '\t' && c != '\n' && c != '\r' -> Unit
        else -> append(c)
    }
}

/** Excel tab names: at most 31 characters, none of []:*?/\, unique ignoring case. */
private fun uniqueSheetNames(wanted: List<String>): List<String> {
    val used = HashSet<String>()
    return wanted.map { raw ->
        val base = raw.replace(Regex("""[\[\]:*?/\\]"""), "-").trim().ifEmpty { "Sheet" }.take(31)
        var name = base
        var n = 2
        while (!used.add(name.lowercase())) name = base.take(28) + " (" + n++ + ")"
        name
    }
}
