package com.caisse.vlm

import com.caisse.vlm.data.Movement
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.ExportLabels
import com.caisse.vlm.data.exportableYears
import com.caisse.vlm.data.writeJournalXlsx
import com.caisse.vlm.data.yearSheets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream

class XlsxExportTest {
    private var seq = 0L
    private fun m(date: String, type: MovementType, amount: Long, label: String = "x") =
        Movement(id = ++seq, date = LocalDate.parse(date), label = label, type = type, amount = amount, createdAt = seq)

    private val movements = listOf(
        m("2022-12-31", MovementType.OPENING, 4_115_400, "Solde au 31/12/2022"),
        m("2023-01-28", MovementType.OUT, 100_000, "Agenda cadeau"),
        m("2023-01-29", MovementType.IN, 18_000, "T-shirt <Cristina> & co"),
        m("2024-02-04", MovementType.IN, 29_300, "Rakitra"),
        m("2025-03-01", MovementType.OUT, 5_000, "Taxi"),
    )

    @Test
    fun yearsSkipOpeningOnlyYears() {
        assertEquals(listOf(2023, 2024, 2025), exportableYears(movements))
    }

    @Test
    fun eachYearStartsWithThePreviousClosingBalance() {
        val sheets = yearSheets(movements, listOf(2025, 2023, 2024))
        assertEquals(listOf(2023, 2024, 2025), sheets.map { it.year })
        assertEquals(4_115_400, sheets[0].carried)
        assertEquals(4_033_400, sheets[0].closing)
        assertEquals(sheets[0].closing, sheets[1].carried)
        assertEquals(sheets[1].closing, sheets[2].carried)
        assertTrue(sheets.all { s -> s.lines.none { it.type == MovementType.OPENING } })
        // A year exported alone still gets its carried balance.
        assertEquals(4_062_700, yearSheets(movements, listOf(2025)).single().carried)
    }

    @Test
    fun workbookHasOneTabPerYearWithTheSheetLayout() {
        val out = ByteArrayOutputStream()
        val labels = ExportLabels(sheetName = { "Caisse $it" }, openingLabel = { "Solde au 31/12/$it" }, total = "Total",
            headers = listOf("Date", "Libellé", "Entrée", "Sortie", "Solde"))
        writeJournalXlsx(out, yearSheets(movements, listOf(2023, 2024)), labels)
        val entries = HashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                entries[e.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        assertTrue(entries.keys.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml",
            "xl/_rels/workbook.xml.rels", "xl/styles.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml")))
        val wb = entries.getValue("xl/workbook.xml")
        assertTrue(wb.contains("""name="Caisse 2023""""))
        assertTrue(wb.contains("""name="Caisse 2024""""))

        val s1 = entries.getValue("xl/worksheets/sheet1.xml")
        // Row 1: column titles, frozen.
        listOf("A1" to "Date", "B1" to "Libellé", "C1" to "Entrée", "D1" to "Sortie", "E1" to "Solde").forEach { (ref, title) ->
            assertTrue(title, s1.contains("""<c r="$ref" s="9" t="inlineStr"><is><t xml:space="preserve">$title</t></is></c>"""))
        }
        assertTrue(s1.contains("""ySplit="1" topLeftCell="A2""""))
        // Row 2: carried balance.
        assertTrue(s1.contains("""<c r="B2" s="2" t="inlineStr"><is><t xml:space="preserve">Solde au 31/12/2022</t>"""))
        assertTrue(s1.contains("""<c r="E2" s="3"><v>4115400</v></c>"""))
        // 28/01/2023 = Excel day 44954.
        assertTrue(s1.contains("""<c r="A3" s="4"><v>44954</v></c>"""))
        assertTrue(s1.contains("""<c r="D3" s="6"><v>100000</v></c>"""))
        assertTrue(s1.contains("""<f>E2+C3-D3</f><v>4015400</v>"""))
        assertTrue(s1.contains("T-shirt &lt;Cristina&gt; &amp; co"))
        assertTrue(s1.contains("""<f>SUM(C3:C4)</f><v>18000</v>"""))
        assertTrue(s1.contains("""<f>SUM(D3:D4)</f><v>100000</v>"""))

        val s2 = entries.getValue("xl/worksheets/sheet2.xml")
        assertTrue(s2.contains("Solde au 31/12/2023"))
        assertTrue(s2.contains("""<c r="E2" s="3"><v>4033400</v></c>"""))
    }
}
