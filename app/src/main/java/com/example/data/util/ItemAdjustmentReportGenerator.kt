package com.example.data.util

import com.example.data.model.ItemAdjustmentEntry
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates Item Adjustment Record reports (text summary, CSV, and Excel .xlsx)
 * with exact columns: NBC, Description, POS Qty, Actual Qty, Branch Name, Remarks.
 */
object ItemAdjustmentReportGenerator {

    val REPORT_HEADERS = listOf(
        "NBC",
        "Description",
        "POS Qty",
        "Actual Qty",
        "Branch Name",
        "Remarks",
    )

    fun buildSummaryText(
        sourceStoreName: String,
        entries: List<ItemAdjustmentEntry>,
        generatedAtMillis: Long = System.currentTimeMillis(),
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val totalPosQty = entries.sumOf { it.posQty }
        val totalActualQty = entries.sumOf { it.actualQty }
        val netVariance = totalActualQty - totalPosQty
        val netVarianceLabel = if (netVariance > 0) "+$netVariance" else netVariance.toString()
        val branches = entries.map { it.branchName.trim() }.filter { it.isNotEmpty() }.distinct()

        return buildString {
            appendLine("ITEM ADJUSTMENT RECORD REPORT")
            appendLine("Store: ${sourceStoreName.ifBlank { "Main Store" }}")
            appendLine("Generated: ${fmt.format(Date(generatedAtMillis))}")
            appendLine("========================================")
            appendLine("Total Adjusted Items: ${entries.size}")
            appendLine("Total POS Qty: $totalPosQty | Total Actual Qty: $totalActualQty | Net Diff: $netVarianceLabel")
            if (branches.isNotEmpty()) {
                appendLine("Branch(es): ${branches.joinToString(", ")}")
            }
            appendLine("========================================")
            if (entries.isEmpty()) {
                appendLine("No item adjustment records logged.")
            } else {
                entries.forEachIndexed { idx, item ->
                    val diff = item.variance
                    val diffLabel = if (diff > 0) "+$diff" else diff.toString()
                    appendLine()
                    appendLine("${idx + 1}. NBC: ${item.nbc}")
                    appendLine("   Description: ${item.description}")
                    appendLine("   POS Qty: ${item.posQty} | Actual Qty: ${item.actualQty} | Diff: $diffLabel")
                    appendLine("   Branch Name: ${item.branchName}")
                    appendLine("   Remarks: ${item.remarks.ifBlank { "-" }}")
                }
            }
        }.trimEnd()
    }

    fun buildCsv(entries: List<ItemAdjustmentEntry>): String {
        val sb = StringBuilder()
        sb.appendLine(REPORT_HEADERS.joinToString(",") { escapeCsv(it) })
        for (item in entries) {
            sb.appendLine(toRowValues(item).joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    fun writeCsv(
        outputStream: OutputStream,
        entries: List<ItemAdjustmentEntry>,
    ) {
        val csv = buildCsv(entries)
        outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(csv) }
    }

    fun writeXlsx(
        outputStream: OutputStream,
        entries: List<ItemAdjustmentEntry>,
        sheetName: String = "ITEM_ADJUSTMENT_RECORD",
    ) {
        val dataRows = entries.map { toRowValues(it) }
        val allRows = listOf(REPORT_HEADERS) + dataRows
        val numericCols = setOf(2, 3) // POS Qty, Actual Qty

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
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-officedocument.relationships+xml"/>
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
                    <sheet name="${escapeXml(sheetName.take(31).ifBlank { "ITEM_ADJUSTMENT_RECORD" })}" sheetId="1" r:id="rId1"/>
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
                    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
                  </fonts>
                  <fills count="3">
                    <fill><patternFill patternType="none"/></fill>
                    <fill><patternFill patternType="gray125"/></fill>
                    <fill><patternFill patternType="solid"><fgColor rgb="FF0F766E"/></patternFill></fill>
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
                    val asNumber = if (rIdx > 0 && cIdx in numericCols) trimmed.toLongOrNull() else null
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

    private fun toRowValues(item: ItemAdjustmentEntry): List<String> = listOf(
        item.nbc,
        item.description,
        item.posQty.toString(),
        item.actualQty.toString(),
        item.branchName,
        item.remarks,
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
