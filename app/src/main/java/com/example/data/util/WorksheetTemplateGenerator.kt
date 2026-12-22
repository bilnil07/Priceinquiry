package com.example.data.util

import com.example.data.model.ProductItem
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates Google Worksheet / Excel (.xlsx & .csv) item upload files matching the store's
 * exact upload column layout:
 * CATEGORY | CODE | DESCRIPTION | NET COST | PRICE #1 | PRICE #2 | PRICE #3 | MOTHER CODE (1) | MOTHER CODE (2) | MOTHER CODE (3)
 */
object WorksheetTemplateGenerator {

    val ITEM_UPLOAD_HEADERS = listOf(
        "CATEGORY",
        "CODE",
        "DESCRIPTION",
        "NET COST",
        "PRICE #1",
        "PRICE #2",
        "PRICE #3",
        "MOTHER CODE (1)",
        "MOTHER CODE (2)",
        "MOTHER CODE (3)",
    )

    private val SAMPLE_TEMPLATE_ROWS: List<List<String>> = listOf(
        listOf(
            "MEDICAL SUPPLIES",
            "8809381291807",
            "1/2 CC INSULIN SYRINGE (TERUMO) 100'S",
            "7.50",
            "14.00",
            "14.00",
            "12.00",
            "",
            "",
            "",
        ),
        listOf(
            "MEDICAL SUPPLIES",
            "205710003016",
            "2N1 DIGITAL FOREHEAD&EAR THERMOMETER (OMRON)",
            "701.75",
            "1280.00",
            "1280.00",
            "1100.00",
            "",
            "",
            "",
        ),
        listOf(
            "GROCERIES",
            "4809010408082",
            "ALFONSO'S CHOCOLATE CHAMPORADO 55G",
            "33.25",
            "42.00",
            "42.00",
            "42.00",
            "4809010408303",
            "4809010408334",
            "4809010408310",
        ),
    )

    fun buildRowsForUpload(
        products: List<ProductItem>,
        useExistingCatalog: Boolean,
    ): List<List<String>> {
        if (!useExistingCatalog || products.isEmpty()) {
            return SAMPLE_TEMPLATE_ROWS
        }
        return products.map { item ->
            val code = item.barcode.ifBlank { item.sku }
            val cost = item.netCost?.let { formatDecimal(it) }.orEmpty()
            listOf(
                item.category.ifBlank { "GENERAL" },
                code,
                item.name,
                cost,
                formatDecimal(item.price1),
                formatDecimal(item.price2),
                formatDecimal(item.price3),
                item.motherCodes.getOrNull(0).orEmpty(),
                item.motherCodes.getOrNull(1).orEmpty(),
                item.motherCodes.getOrNull(2).orEmpty(),
            )
        }
    }

    fun buildCsv(
        products: List<ProductItem>,
        useExistingCatalog: Boolean,
    ): String {
        val dataRows = buildRowsForUpload(products, useExistingCatalog)
        val sb = StringBuilder()
        sb.appendLine(ITEM_UPLOAD_HEADERS.joinToString(",") { escapeCsv(it) })
        for (row in dataRows) {
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    fun writeCsv(
        outputStream: OutputStream,
        products: List<ProductItem>,
        useExistingCatalog: Boolean,
    ) {
        val csv = buildCsv(products, useExistingCatalog)
        outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(csv)
        }
    }

    fun writeXlsx(
        outputStream: OutputStream,
        products: List<ProductItem>,
        useExistingCatalog: Boolean,
        sheetName: String = "ITEMS",
    ) {
        val dataRows = buildRowsForUpload(products, useExistingCatalog)
        val allRows = listOf(ITEM_UPLOAD_HEADERS) + dataRows
        val numericCols = setOf(3, 4, 5, 6) // NET COST, PRICE #1, PRICE #2, PRICE #3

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
                    <sheet name="${escapeXml(sheetName.take(31).ifBlank { "ITEMS" })}" sheetId="1" r:id="rId1"/>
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
                  <fills count="4">
                    <fill><patternFill patternType="none"/></fill>
                    <fill><patternFill patternType="gray125"/></fill>
                    <fill><patternFill patternType="solid"><fgColor rgb="FFFFFF00"/></patternFill></fill>
                    <fill><patternFill patternType="solid"><fgColor rgb="FF00B0F0"/></patternFill></fill>
                  </fills>
                  <borders count="1">
                    <border><left/><right/><top/><bottom/><diagonal/></border>
                  </borders>
                  <cellStyleXfs count="1">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
                  </cellStyleXfs>
                  <cellXfs count="3">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
                    <xf numFmtId="0" fontId="1" fillId="3" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
                  </cellXfs>
                </styleSheet>
                """.trimIndent()
            )

            val sheetXml = StringBuilder()
            sheetXml.append(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>
  <cols>
    <col min="1" max="1" width="22" customWidth="1"/>
    <col min="2" max="2" width="18" customWidth="1"/>
    <col min="3" max="3" width="42" customWidth="1"/>
    <col min="4" max="7" width="13" customWidth="1"/>
    <col min="8" max="10" width="18" customWidth="1"/>
  </cols>
  <sheetData>
"""
            )

            allRows.forEachIndexed { rIdx, row ->
                val rowNum = rIdx + 1
                sheetXml.append("    <row r=\"").append(rowNum).append("\">\n")
                row.forEachIndexed { cIdx, rawValue ->
                    val colRef = columnLetter(cIdx) + rowNum
                    val styleAttr = when {
                        rIdx == 0 && cIdx in 4..6 -> " s=\"2\""
                        rIdx == 0 -> " s=\"1\""
                        else -> ""
                    }
                    val trimmed = rawValue.trim()
                    val asNumber = if (rIdx > 0 && cIdx in numericCols) trimmed.toDoubleOrNull() else null
                    if (asNumber != null) {
                        sheetXml.append("      <c r=\"").append(colRef).append("\"")
                            .append(styleAttr).append("><v>").append(formatDecimal(asNumber))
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
