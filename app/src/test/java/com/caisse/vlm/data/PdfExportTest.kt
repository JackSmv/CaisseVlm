package com.caisse.vlm.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate

class PdfExportTest {
    private var seq = 0L
    private fun m(date: LocalDate, type: MovementType, amount: Long, label: String = "x", cls: Long? = null, event: Long? = null) =
        Movement(id = ++seq, date = date, label = label, type = type, amount = amount, classificationId = cls, eventId = event,
            createdAt = seq)

    /** 2023: 150 lines (several pages), some with long labels; 2024: 3 lines. */
    private val movements: List<Movement> = buildList {
        add(m(LocalDate.of(2022, 12, 31), MovementType.OPENING, 4_115_400, "Solde au 31/12/2022"))
        for (i in 0 until 150) {
            val d = LocalDate.of(2023, 1, 1).plusDays(i * 2L)
            val label = if (i % 7 == 0) "Rakitra samedi $i — très long libellé pour vérifier le retour à la ligne (Sitraka & Onja)" else "Ligne $i"
            add(m(d, if (i % 3 == 0) MovementType.OUT else MovementType.IN, 1_000L * (i + 1), label, cls = (i % 2).toLong()))
        }
        add(m(LocalDate.of(2024, 2, 4), MovementType.IN, 29_300, "Rakitra", cls = 1))
        add(m(LocalDate.of(2024, 3, 4), MovementType.OUT, 300, "Taxi", cls = 0, event = 9))
        add(m(LocalDate.of(2024, 4, 4), MovementType.OUT, 5_000, "Gâteau œuf", cls = null))
    }

    private val header = Letterhead(
        File("src/main/assets/pdf_logo_flm.jpg").readBytes(),
        File("src/main/assets/pdf_logo_vlm.jpg").readBytes(),
        listOf("FIANGONANA LOTERANA MALAGASY", "KOMITY FANKALAZANA NY JOBILY 40-20 SAMPANA VLM 67HA"),
    )

    @Test
    fun letterheadLogosAreReadable() {
        assertNotNull(header.left)
        assertNotNull(header.right)
        assertEquals(3, header.left!!.components)
        assertEquals(3, header.right!!.components)
    }

    @Test
    fun everyPageEndsWithTheBalanceTheNextOneStartsWith() {
        val sheets = yearSheets(movements, listOf(2023, 2024))
        val pages = layoutJournalPdf(sheets, ExportLabels(), header)
        val y2023 = pages.filter { it.year == 2023 }
        assertTrue("2023 should span several pages", y2023.size >= 3)
        assertEquals(2024, pages.last().year)
        assertEquals(1, pages.count { it.year == 2024 })

        for ((i, page) in y2023.withIndex()) {
            assertEquals(RowKind.HEADER, page.rows.first().kind)
            val start = page.rows[1]
            if (i == 0) {
                assertEquals(RowKind.OPENING, start.kind)
                assertEquals(4_115_400L, start.balance)
            } else {
                assertEquals(RowKind.BROUGHT_FORWARD, start.kind)
                // Brought forward = carried forward of the page before.
                val previous = y2023[i - 1].rows.last()
                assertEquals(RowKind.CARRIED_FORWARD, previous.kind)
                assertEquals(previous.balance, start.balance)
            }
            // Carried forward = balance of the last movement of the page.
            val end = page.rows.last()
            val lastLine = page.rows.last { it.kind == RowKind.LINE }
            if (i < y2023.lastIndex) assertEquals(lastLine.balance, end.balance)
            else assertEquals(RowKind.TOTAL, end.kind)
            // Nothing below the table bottom, signatures included on the year's last page.
            assertEquals(i == y2023.lastIndex, page.signatures)
            val bottom = page.tableTop + page.rows.sumOf { it.height } + (if (page.signatures) SIGNATURES_H else 0.0)
            assertTrue("page ${i + 1} overflows: $bottom", bottom <= PAGE_H - 40.0)
        }
        // Every movement is printed once, in order, and the total closes on the year's balance.
        val lines = y2023.flatMap { p -> p.rows.filter { it.kind == RowKind.LINE } }
        assertEquals(150, lines.size)
        val total = y2023.last().rows.last()
        assertEquals(sheets[0].closing, total.balance)
        assertEquals(sheets[0].closing, lines.last().balance)
        assertEquals(sheets[0].totals.totalIn, total.income)
        // 2024 opens with 2023's closing balance.
        assertEquals(sheets[0].closing, pages.last().rows[1].balance)
    }

    @Test
    fun longLabelsWrapAndExoticCharactersAreReplaced() {
        val lines = wrap("Rakitra samedi — très long libellé pour vérifier le retour à la ligne (Sitraka & Onja) encore et encore",
            Font.REGULAR, 150.0)
        assertTrue(lines.size >= 2)
        assertTrue(lines.all { Font.REGULAR.width(it, 8.5) <= 150.0 })
        assertEquals("Café œuf ? ok", pdfText("Café œuf 😀 ok"))
        assertEquals("4 115 400", formatAmount(4_115_400))
        assertEquals("-12 000", formatAmount(-12_000))
    }

    @Test
    fun pdfFileIsWellFormed() {
        val out = ByteArrayOutputStream()
        writeJournalPdf(out, yearSheets(movements, listOf(2023, 2024)), ExportLabels(), header)
        val bytes = out.toByteArray()
        val text = String(bytes, Charsets.ISO_8859_1)
        assertTrue(text.startsWith("%PDF-1.4"))
        assertTrue(text.trimEnd().endsWith("%%EOF"))
        val pages = layoutJournalPdf(yearSheets(movements, listOf(2023, 2024)), ExportLabels(), header).size
        assertTrue(text.contains("/Count $pages"))
        assertEquals(2, Regex("/Filter /DCTDecode").findAll(text).count())
        assertTrue(text.contains("/ImL ") && text.contains("/ImR "))
        // The cross-reference table points at each object.
        val xref = text.substringAfterLast("startxref\n").trim().removeSuffix("%%EOF").trim().toInt()
        assertTrue(text.startsWith("xref", xref))
        val offsets = Regex("""(\d{10}) 00000 n """).findAll(text.substring(xref)).map { it.groupValues[1].toInt() }.toList()
        offsets.forEachIndexed { i, o -> assertTrue("object ${i + 1}", text.startsWith("${i + 1} 0 obj", o)) }
    }

    @Test
    fun selectionKeepsOnlyChosenMovements() {
        val sel = ExportSelection(classificationIds = setOf(1L), eventIds = null)
        val sheets = yearSheets(movements, listOf(2024), sel)
        val s = sheets.single()
        assertEquals(listOf("Rakitra"), s.lines.map { it.label })
        // Carried = selected movements of the years before (no "Report" line).
        val before = movements.filter { it.date.year < 2024 && it.classificationId == 1L && it.type != MovementType.OPENING }
        assertEquals(before.sumOf { it.signedAmount }, s.carried)

        val noClass = yearSheets(movements, listOf(2024), ExportSelection(classificationIds = setOf(null))).single()
        assertEquals(listOf("Gâteau œuf"), noClass.lines.map { it.label })
        val withEvent = yearSheets(movements, listOf(2024), ExportSelection(eventIds = setOf(9L))).single()
        assertEquals(listOf("Taxi"), withEvent.lines.map { it.label })
        assertEquals(0L, withEvent.carried)
    }
}
