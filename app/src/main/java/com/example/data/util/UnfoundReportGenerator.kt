package com.example.data.util

import com.example.data.model.BarcodeScanLogEntry
import com.example.ui.screens.formatCurrency
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Builds audit-ready reports (text summary, CSV, and Excel .xlsx) for unfound scanned barcodes
 * and what each unfound item is supposed to be.
 */
object UnfoundReportGenerator {

    val REPORT_HEADERS = listOf(
        "BARCODE",
        "SCAN COUNT",
        "STATUS",
        "EXPECTED DESCRIPTION",
        "CATEGORY",
        "NET COST",
        "PRICE #1",
        "PRICE #2",
        "PRICE #3",
        "EXPECTED QTY",
        "NOTES",
        "REPORTED BY",
        "FIRST SCANNED",
        "LAST SCANNED",
    )

    fun statusLabel(entry: BarcodeScanLogEntry): String = when {
        entry.resolved -> "Resolved"
        entry.hasDetailsInput -> "Details Ready"
        else -> "Needs Details"
    }

    fun buildSummaryText(
        storeName: String,
        currencySymbol: String,
        entries: List<BarcodeScanLogEntry>,
        generatedAtMillis: Long = System.currentTimeMillis(),
    ): String {
        val unfound = entries.filter { !it.matched }
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val totalScans = unfound.sumOf { it.scanCount }
        val detailsReadyCount = unfound.count { !it.resolved && it.hasDetailsInput }
        val needsDetailsCount = unfound.count { !it.resolved && !it.hasDetailsInput }
        val resolvedCount = unfound.count { it.resolved }

        return buildString {
            appendLine("UNFOUND BARCODE ITEMS REPORT")
            appendLine("Store: ${storeName.ifBlank { "Main Store" }}")
            appendLine("Generated: ${fmt.format(Date(generatedAtMillis))}")
            appendLine("========================================")
            appendLine("Total Unfound Items: ${unfound.size} ($totalScans total scans)")
            appendLine("Needs Details: $needsDetailsCount | Details Ready: $detailsReadyCount | Resolved: $resolvedCount")
            appendLine("========================================")
            if (unfound.isEmpty()) {
                appendLine("No unfound items recorded.")
            } else {
                unfound.forEachIndexed { idx, item ->
                    appendLine()
                    appendLine("${idx + 1}. Barcode: ${item.scannedCode} (${item.scanCount}x) [${statusLabel(item)}]")
                    appendLine("   Supposed Item: ${item.expectedName.ifBlank { "(Not specified)" }}")
                    if (item.expectedCategory.isNotBlank()) {
                        appendLine("   Category: ${item.expectedCategory}")
                    }
                    val priceParts = buildList {
                        item.expectedPrice1?.let { add("P1: ${formatCurrency(it, currencySymbol)}") }
                        item.expectedPrice2?.let { add("P2: ${formatCurrency(it, currencySymbol)}") }
                        item.expectedPrice3?.let { add("P3: ${formatCurrency(it, currencySymbol)}") }
                        item.expectedNetCost?.let { add("Cost: ${formatCurrency(it, currencySymbol)}") }
                    }
                    if (priceParts.isNotEmpty()) {
                        appendLine("   Pricing: ${priceParts.joinToString(" | ")}")
                    }
                    item.expectedQty?.let {
                        appendLine("   Expected Qty: $it")
                    }
                    if (item.notes.isNotBlank()) {
                        appendLine("   Notes: ${item.notes}")
                    }
                    if (item.reportedBy.isNotBlank()) {
                        appendLine("   Reported By: ${item.reportedBy} | Last Scanned: ${fmt.format(Date(item.lastScannedAtMillis))}")
                    }
                }
            }
        }.trimEnd()
    }

    fun buildCsv(entries: List<BarcodeScanLogEntry>): String {
        val unfound = entries.filter { !it.matched }
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sb = StringBuilder()
        sb.appendLine(REPORT_HEADERS.joinToString(",") { escapeCsv(it) })
        for (item in unfound) {
            val row = toRowValues(item, fmt)
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    fun writeCsv(outputStream: OutputStream, entries: List<BarcodeScanLogEntry>) {
        val csv = buildCsv(entries)
        outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(csv) }
    }

    fun writeXlsx(
        outputStream: OutputStream,
        entries: List<BarcodeScanLogEntry>,
        sheetName: String = "UNFOUND_ITEMS",
    ) {
        val unfound = entries.filter { !it.matched }
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val dataRows = unfound.map { toRowValues(it, fmt) }
        val allRows = listOf(REPORT_HEADERS) + dataRows
        val numericCols = setOf(1, 5, 6, 7, 8, 9) // SCAN COUNT, NET COST, PRICE #1..#3, QTY

        ZipOutputStream(outputStream).use { zos ->
            fun addEntry(name: String, xml: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            addEntry(
                "[Content_Types].xml",
                """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
                </Types>
                """.trimIndent()
            )

            addEntry(
                "_rels/.rels",
                """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>
                """.trimIndent()
            )

            addEntry(
                "xl/_rels/workbook.xml.rels",
                """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
                </Relationships>
                """.trimIndent()
            )

            addEntry(
                "xl/workbook.xml",
                """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="${escapeXml(sheetName.take(31).ifBlank { "UNFOUND_ITEMS" })}" sheetId="1" r:id="rId1"/>
                  </sheets>
                </workbook>
                """.trimIndent()
            )

            addEntry(
                "xl/styles.xml",
                """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <fonts count="2">
                    <font><sz val="11"/><name val="Calibri"/></font>
                    <font><b/><sz val="11"/><color rgb="FF000000"/><name val="Calibri"/></font>
                  </fonts>
                  <fills count="3">
                    <fill><patternFill patternType="none"/></fill>
                    <fill><patternFill patternType="gray125"/></fill>
                    <fill><patternFill patternType="solid"><fgColor rgb="FFFEF3C7"/></patternFill></fill>
                  </fills>
                  <borders count="1">
                    <border><left/><right/><top/><bottom/><diagonal/></border>
                  </borders>
                  <cellStyleXfs count="1">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
                  </cellStyleXfs>
                  <cellXfs count="2">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
                  </cellXfs>
                </styleSheet>
                """.trimIndent()
            )

            val sheetXml = StringBuilder()
            sheetXml.append(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>
  <sheetData>
"""
            )

            allRows.forEachIndexed { rIdx, row ->
                val rowNum = rIdx + 1
                sheetXml.append("    <row r=\"").append(rowNum).append("\">\n")
                row.forEachIndexed { cIdx, rawValue ->
                    val colRef = columnLetter(cIdx) + rowNum
                    val styleAttr = if (rIdx == 0) " s=\"1\"" else ""
                    val trimmed = rawValue.trim()
                    val asNumber = if (rIdx > 0 && cIdx in numericCols) trimmed.toDoubleOrNull() else null
                    if (asNumber != null) {
                        sheetXml.append("      <c r=\"").append(colRef).append("\"")
                            .append(styleAttr).append("><v>").append(trimmed)
                            .append("</v></c>\n")
                    } else if (trimmed.isNotEmpty() || rIdx == 0) {
                        sheetXml.append("      <c r=\"").append(colRef).append("\"")
                            .append(styleAttr).append(" t=\"inlineStr\"><is><t>")
                            .append(escapeXml(trimmed))
                            .append("</t></is></c>\n")
                    }
                }
                sheetXml.append("    </row>\n")
            }

            sheetXml.append("  </sheetData>\n</worksheet>\n")
            addEntry("xl/worksheets/sheet1.xml", sheetXml.toString())
        }
    }

    private fun toRowValues(item: BarcodeScanLogEntry, fmt: SimpleDateFormat): List<String> = listOf(
        item.scannedCode,
        item.scanCount.toString(),
        statusLabel(item),
        item.expectedName,
        item.expectedCategory,
        item.expectedNetCost?.let { formatDecimal(it) }.orEmpty(),
        item.expectedPrice1?.let { formatDecimal(it) }.orEmpty(),
        item.expectedPrice2?.let { formatDecimal(it) }.orEmpty(),
        item.expectedPrice3?.let { formatDecimal(it) }.orEmpty(),
        item.expectedQty?.toString().orEmpty(),
        item.notes,
        item.reportedBy,
        fmt.format(Date(item.firstScannedAtMillis)),
        fmt.format(Date(item.lastScannedAtMillis)),
    )

    private fun columnLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun formatDecimal(value: Double): String =
        String.format(Locale.US, "%.2f", value)

    private fun escapeCsv(value: String): String {
        val clean = value.trim()
        return if (clean.contains(',') || clean.contains('"') || clean.contains('\n') || clean.contains('\r')) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }

    private fun escapeXml(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') append(ch)
            }
        }
    }
}
