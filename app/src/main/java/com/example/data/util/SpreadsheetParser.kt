package com.example.data.util

import com.example.data.model.StaffRole
import org.json.JSONObject
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

data class SheetTabData(
    val sheetName: String,
    val headers: List<String>,
    val rows: List<List<String>>,
)

data class ParsedWorkbook(
    val fileName: String,
    val sourceType: String,
    val sheets: List<SheetTabData>,
)

data class ColumnMapping(
    val skuColumn: String = "",
    val barcodeColumn: String = "",
    val nameColumn: String = "",
    val categoryColumn: String = "",
    val unitColumn: String = "",
    val price1Column: String = "",
    val price2Column: String = "",
    val price3Column: String = "",
    val stockColumn: String = "",
    val netCostColumn: String = "",
    val motherCode1Column: String = "",
    val motherCode2Column: String = "",
    val motherCode3Column: String = "",
)

data class MappedProductRow(
    val sku: String,
    val barcode: String,
    val name: String,
    val category: String,
    val unit: String,
    val price1: Double,
    val price2: Double,
    val price3: Double,
    val stockQty: Long,
    val netCost: Double? = null,
    val motherCodes: List<String> = emptyList(),
)

enum class WorksheetImportMode {
    PRODUCTS,
    ACCOUNTS,
}

data class AccountColumnMapping(
    val usernameColumn: String = "",
    val passwordColumn: String = "",
    val displayNameColumn: String = "",
    val roleColumn: String = "",
    val activeColumn: String = "",
)

data class MappedAccountRow(
    val username: String,
    val passwordPlain: String,
    val displayName: String,
    val role: StaffRole,
    val active: Boolean,
)

object SpreadsheetParser {

    fun parseCsv(
        fileName: String,
        csvText: String,
        sheetName: String = "Sheet1",
        sourceType: String = "LOCAL_FILE",
    ): ParsedWorkbook {
        val delimiter = detectDelimiter(csvText)
        val rawRows = parseDelimitedText(csvText, delimiter)
            .filter { row -> row.any { it.isNotBlank() } }
        val tab = rowsToSheetTab(sheetName, rawRows)
        return ParsedWorkbook(
            fileName = fileName,
            sourceType = sourceType,
            sheets = listOf(tab),
        )
    }

    fun parseGoogleSheetsValuesJson(
        fileName: String,
        sheetName: String,
        jsonBody: String,
    ): SheetTabData {
        val json = JSONObject(jsonBody)
        val valuesArray = json.optJSONArray("values")
        val rawRows = mutableListOf<List<String>>()
        if (valuesArray != null) {
            for (r in 0 until valuesArray.length()) {
                val rowArr = valuesArray.optJSONArray(r) ?: continue
                val row = mutableListOf<String>()
                for (c in 0 until rowArr.length()) {
                    row.add(rowArr.optString(c, "").trim())
                }
                if (row.any { it.isNotBlank() }) {
                    rawRows.add(row)
                }
            }
        }
        return rowsToSheetTab(sheetName, rawRows)
    }

    fun parseXlsx(
        fileName: String,
        inputStream: InputStream,
        sourceType: String = "EXCEL_DRIVE",
    ): ParsedWorkbook {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name.trimStart('/')] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]
            ?.let { parseSharedStrings(it) }
            ?: emptyList()

        val rels = entries["xl/_rels/workbook.xml.rels"]
            ?.let { parseWorkbookRels(it) }
            ?: emptyMap()

        val sheetEntries = entries["xl/workbook.xml"]
            ?.let { parseWorkbookSheets(it, rels) }
            ?: emptyList()

        val parsedSheets = if (sheetEntries.isNotEmpty()) {
            sheetEntries.mapNotNull { (name, path) ->
                val xmlBytes = entries[path] ?: entries["xl/$path"] ?: return@mapNotNull null
                val rawRows = parseWorksheetXml(xmlBytes, sharedStrings)
                rowsToSheetTab(name, rawRows)
            }
        } else {
            entries.keys
                .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
                .sorted()
                .mapIndexed { idx, path ->
                    val rawRows = parseWorksheetXml(entries[path]!!, sharedStrings)
                    rowsToSheetTab("Sheet${idx + 1}", rawRows)
                }
        }

        return ParsedWorkbook(
            fileName = fileName,
            sourceType = sourceType,
            sheets = parsedSheets.ifEmpty {
                listOf(SheetTabData("Sheet1", emptyList(), emptyList()))
            },
        )
    }

    fun autoDetectMapping(headers: List<String>): ColumnMapping {
        fun normalize(text: String): String = text
            .trim()
            .replace("#", "")
            .replace("_", "")
            .replace(" ", "")
            .replace("(", "")
            .replace(")", "")
            .lowercase()

        fun findMatch(vararg candidates: String): String {
            for (candidate in candidates) {
                headers.firstOrNull { h ->
                    h.trim().equals(candidate, ignoreCase = true)
                }?.let { return it }
            }
            for (candidate in candidates) {
                val cleanCandidate = normalize(candidate)
                if (cleanCandidate.isEmpty()) continue
                headers.firstOrNull { h ->
                    normalize(h) == cleanCandidate
                }?.let { return it }
            }
            for (candidate in candidates) {
                val cleanCandidate = normalize(candidate)
                if (cleanCandidate.length < 3) continue
                headers.firstOrNull { h ->
                    normalize(h).contains(cleanCandidate)
                }?.let { return it }
            }
            return ""
        }

        val detectedSku = findMatch("SKU", "CODE", "Item Code", "ItemCode", "Part No", "ID")
        val detectedBarcode = findMatch("Barcode", "UPC", "EAN", "GTIN").ifBlank { detectedSku }

        return ColumnMapping(
            skuColumn = detectedSku,
            barcodeColumn = detectedBarcode,
            nameColumn = findMatch("Product Name", "DESCRIPTION", "Item Description", "Name", "Item Name", "Title", "Item"),
            categoryColumn = findMatch("Category", "Dept", "Department", "Group"),
            unitColumn = findMatch("Unit", "UOM", "Pack", "Measure"),
            price1Column = findMatch("PRICE #1", "Price 1", "Price1", "P1", "Retail", "Retail Price", "Price"),
            price2Column = findMatch("PRICE #2", "Price 2", "Price2", "P2", "Wholesale", "Tier 2", "Dealer"),
            price3Column = findMatch("PRICE #3", "Price 3", "Price3", "P3", "VIP", "Bulk", "Tier 3", "Distributor"),
            stockColumn = findMatch("Stock", "Stock Qty", "Qty", "Quantity", "On Hand", "Inventory"),
            netCostColumn = findMatch("NET COST", "NetCost", "Unit Cost", "Cost Price", "Cost"),
            motherCode1Column = findMatch("MOTHER CODE (1)", "Mother Code 1", "MotherCode1", "Mother Code"),
            motherCode2Column = findMatch("MOTHER CODE (2)", "Mother Code 2", "MotherCode2"),
            motherCode3Column = findMatch("MOTHER CODE (3)", "Mother Code 3", "MotherCode3"),
        )
    }

    fun applyMapping(tab: SheetTabData, mapping: ColumnMapping): List<MappedProductRow> {
        if (tab.headers.isEmpty()) return emptyList()
        val headerIndex = tab.headers.mapIndexed { idx, name -> name to idx }.toMap()

        fun cell(row: List<String>, columnName: String): String {
            if (columnName.isBlank()) return ""
            val idx = headerIndex[columnName] ?: return ""
            return row.getOrNull(idx)?.trim().orEmpty()
        }

        val dedupedBySku = LinkedHashMap<String, MappedProductRow>()
        for ((rowIdx, row) in tab.rows.withIndex()) {
            val rawName = cell(row, mapping.nameColumn)
            val rawSku = cell(row, mapping.skuColumn).ifBlank {
                if (rawName.isNotBlank()) "ROW-${rowIdx + 1}" else ""
            }
            if (rawName.isBlank() && rawSku.isBlank()) continue

            val cleanSku = rawSku.take(64)
            val rawBarcode = cell(row, mapping.barcodeColumn).take(64)
            val cleanBarcode = rawBarcode.ifBlank { cleanSku }
            val price1 = parsePrice(cell(row, mapping.price1Column))
            val price2 = parsePrice(cell(row, mapping.price2Column)).let {
                if (mapping.price2Column.isBlank()) price1 else it
            }
            val price3 = parsePrice(cell(row, mapping.price3Column)).let {
                if (mapping.price3Column.isBlank()) price2 else it
            }
            val stock = parseStock(cell(row, mapping.stockColumn))

            val rawCost = cell(row, mapping.netCostColumn)
            val parsedCost = if (mapping.netCostColumn.isNotBlank() && rawCost.any { it.isDigit() }) {
                parsePrice(rawCost)
            } else {
                null
            }

            val motherCodes = listOf(
                cell(row, mapping.motherCode1Column),
                cell(row, mapping.motherCode2Column),
                cell(row, mapping.motherCode3Column),
            )
                .map { it.trim().take(64) }
                .filter { it.isNotEmpty() && !it.equals(cleanBarcode, ignoreCase = true) }
                .distinct()
                .take(5)

            dedupedBySku[cleanSku.lowercase()] = MappedProductRow(
                sku = cleanSku,
                barcode = cleanBarcode,
                name = rawName.ifBlank { cleanSku }.take(140),
                category = cell(row, mapping.categoryColumn).ifBlank { "General" }.take(60),
                unit = cell(row, mapping.unitColumn).ifBlank { "pc" }.take(24),
                price1 = price1,
                price2 = price2,
                price3 = price3,
                stockQty = stock,
                netCost = parsedCost,
                motherCodes = motherCodes,
            )
        }
        return dedupedBySku.values.toList()
    }

    fun detectImportMode(headers: List<String>): WorksheetImportMode {
        val accountMap = autoDetectAccountMapping(headers)
        val productMap = autoDetectMapping(headers)
        val looksLikeAccounts = accountMap.usernameColumn.isNotBlank() &&
            accountMap.passwordColumn.isNotBlank() &&
            productMap.price1Column.isBlank()
        return if (looksLikeAccounts) WorksheetImportMode.ACCOUNTS else WorksheetImportMode.PRODUCTS
    }

    fun autoDetectAccountMapping(headers: List<String>): AccountColumnMapping {
        fun findMatch(vararg candidates: String): String {
            for (candidate in candidates) {
                headers.firstOrNull { h ->
                    h.equals(candidate, ignoreCase = true)
                }?.let { return it }
            }
            for (candidate in candidates) {
                headers.firstOrNull { h ->
                    h.replace("_", "").replace(" ", "")
                        .contains(candidate.replace(" ", ""), ignoreCase = true)
                }?.let { return it }
            }
            return ""
        }

        return AccountColumnMapping(
            usernameColumn = findMatch("Username", "User Name", "User", "Login", "Account", "User ID", "Email"),
            passwordColumn = findMatch("Password", "Pass", "Passcode", "PIN", "Secret"),
            displayNameColumn = findMatch("Display Name", "Full Name", "Staff Name", "Name", "Employee"),
            roleColumn = findMatch("Role", "Position", "Access", "Level", "Type"),
            activeColumn = findMatch("Active", "Enabled", "Status"),
        )
    }

    fun applyAccountMapping(
        tab: SheetTabData,
        mapping: AccountColumnMapping,
    ): List<MappedAccountRow> {
        if (tab.headers.isEmpty()) return emptyList()
        val headerIndex = tab.headers.mapIndexed { idx, name -> name to idx }.toMap()

        fun cell(row: List<String>, columnName: String): String {
            if (columnName.isBlank()) return ""
            val idx = headerIndex[columnName] ?: return ""
            return row.getOrNull(idx)?.trim().orEmpty()
        }

        val results = mutableListOf<MappedAccountRow>()
        val seenUsernames = HashSet<String>()
        for (row in tab.rows) {
            val rawUsername = cell(row, mapping.usernameColumn).trim().lowercase().take(64)
            val rawPassword = cell(row, mapping.passwordColumn).trim().take(64)
            if (rawUsername.isBlank() || rawPassword.isBlank()) continue
            if (!seenUsernames.add(rawUsername)) continue

            val rawDisplayName = cell(row, mapping.displayNameColumn).ifBlank { rawUsername }.take(60)
            val role = parseStaffRole(cell(row, mapping.roleColumn))
            val active = parseActiveFlag(cell(row, mapping.activeColumn))

            results.add(
                MappedAccountRow(
                    username = rawUsername,
                    passwordPlain = rawPassword,
                    displayName = rawDisplayName,
                    role = role,
                    active = active,
                )
            )
        }
        return results
    }

    fun parseStaffRole(raw: String): StaffRole {
        val norm = raw.trim().lowercase()
        return when {
            norm.contains("admin") || norm == "owner" -> StaffRole.ADMINISTRATOR
            norm.contains("super") || norm.contains("supv") || norm.contains("manager") -> StaffRole.SUPERVISOR
            else -> StaffRole.CASHIER
        }
    }

    fun parseActiveFlag(raw: String): Boolean {
        val norm = raw.trim().lowercase()
        if (norm.isBlank()) return true
        return norm !in setOf("false", "no", "0", "disabled", "inactive", "off", "locked")
    }

    fun parsePrice(raw: String): Double {
        if (raw.isBlank()) return 0.0
        val cleaned = raw.replace(Regex("[^0-9.\\-]"), "")
        val parsed = cleaned.toDoubleOrNull() ?: 0.0
        return if (parsed < 0.0) 0.0 else parsed
    }

    fun parseStock(raw: String): Long {
        if (raw.isBlank()) return 0L
        val cleaned = raw.replace(Regex("[^0-9.\\-]"), "")
        val parsed = cleaned.toDoubleOrNull()?.toLong() ?: 0L
        return if (parsed < 0L) 0L else parsed
    }

    private fun rowsToSheetTab(sheetName: String, rawRows: List<List<String>>): SheetTabData {
        if (rawRows.isEmpty()) return SheetTabData(sheetName, emptyList(), emptyList())
        val rawHeaders = rawRows.first()
        val sampleRows = rawRows.drop(1).take(50)
        val maxCols = maxOf(rawHeaders.size, sampleRows.maxOfOrNull { it.size } ?: 0)
        var effectiveCols = 0
        for (col in 0 until maxCols) {
            val headerPresent = rawHeaders.getOrNull(col)?.trim().orEmpty().isNotEmpty()
            val sampleHasData = sampleRows.any { it.getOrNull(col)?.trim().orEmpty().isNotEmpty() }
            if (headerPresent || sampleHasData) {
                effectiveCols = col + 1
            }
        }
        if (effectiveCols == 0) return SheetTabData(sheetName, emptyList(), emptyList())

        val headers = (0 until effectiveCols).map { col ->
            val h = rawHeaders.getOrNull(col)?.trim().orEmpty().take(60)
            h.ifBlank { "Column ${col + 1}" }
        }
        val dataRows = rawRows.drop(1).map { row ->
            (0 until effectiveCols).map { col -> row.getOrNull(col)?.trim().orEmpty() }
        }.filter { row -> row.any { it.isNotBlank() } }
        return SheetTabData(sheetName = sheetName, headers = headers, rows = dataRows)
    }

    private fun detectDelimiter(text: String): Char {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return ','
        val tabs = firstLine.count { it == '\t' }
        val semicolons = firstLine.count { it == ';' }
        val commas = firstLine.count { it == ',' }
        return when {
            tabs > commas && tabs > semicolons -> '\t'
            semicolons > commas -> ';'
            else -> ','
        }
    }

    private fun parseDelimitedText(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = text.length

        while (i < len) {
            val ch = text[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < len && text[i + 1] == '"') {
                            cell.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        cell.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == delimiter -> {
                    currentRow.add(cell.toString().trim())
                    cell.clear()
                }
                ch == '\r' -> {
                    if (i + 1 < len && text[i + 1] == '\n') i++
                    currentRow.add(cell.toString().trim())
                    cell.clear()
                    rows.add(currentRow)
                    currentRow = mutableListOf()
                }
                ch == '\n' -> {
                    currentRow.add(cell.toString().trim())
                    cell.clear()
                    rows.add(currentRow)
                    currentRow = mutableListOf()
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString().trim())
            rows.add(currentRow)
        }
        return rows
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
        }.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        val siNodes = doc.getElementsByTagName("si")
        val list = mutableListOf<String>()
        for (i in 0 until siNodes.length) {
            val si = siNodes.item(i) as? Element ?: continue
            val tNodes = si.getElementsByTagName("t")
            val sb = StringBuilder()
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent.orEmpty())
            }
            list.add(sb.toString())
        }
        return list
    }

    private fun parseWorkbookRels(xmlBytes: ByteArray): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
        }.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        val relNodes = doc.getElementsByTagName("Relationship")
        val rels = mutableMapOf<String, String>()
        for (i in 0 until relNodes.length) {
            val el = relNodes.item(i) as? Element ?: continue
            val id = el.getAttribute("Id").orEmpty()
            val target = el.getAttribute("Target").orEmpty().trimStart('/')
            if (id.isNotBlank() && target.isNotBlank()) {
                rels[id] = if (target.startsWith("xl/")) target else "xl/$target"
            }
        }
        return rels
    }

    private fun parseWorkbookSheets(
        xmlBytes: ByteArray,
        rels: Map<String, String>,
    ): List<Pair<String, String>> {
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
        }.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        val sheetNodes = doc.getElementsByTagName("sheet")
        val sheets = mutableListOf<Pair<String, String>>()
        for (i in 0 until sheetNodes.length) {
            val el = sheetNodes.item(i) as? Element ?: continue
            val name = el.getAttribute("name").orEmpty()
            val rId = el.getAttribute("r:id").orEmpty()
            val sheetId = el.getAttribute("sheetId").orEmpty()
            val path = rels[rId] ?: "xl/worksheets/sheet$sheetId.xml"
            if (name.isNotBlank()) {
                sheets.add(name to path)
            }
        }
        return sheets
    }

    private fun parseWorksheetXml(
        xmlBytes: ByteArray,
        sharedStrings: List<String>,
    ): List<List<String>> {
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
        }.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        val rowNodes = doc.getElementsByTagName("row")
        val rows = mutableListOf<List<String>>()

        for (r in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(r) as? Element ?: continue
            val cellNodes = rowEl.getElementsByTagName("c")
            val currentRowMap = sortedMapOf<Int, String>()
            var fallbackCol = 0

            for (c in 0 until cellNodes.length) {
                val cellEl = cellNodes.item(c) as? Element ?: continue
                val ref = cellEl.getAttribute("r").orEmpty()
                val colIdx = if (ref.isNotBlank()) columnIndexFromRef(ref) else fallbackCol
                val cellType = cellEl.getAttribute("t").orEmpty()

                val rawVal = when (cellType) {
                    "inlineStr" -> {
                        val tList = cellEl.getElementsByTagName("t")
                        (0 until tList.length).joinToString("") { tList.item(it).textContent.orEmpty() }
                    }
                    else -> {
                        val vList = cellEl.getElementsByTagName("v")
                        if (vList.length > 0) vList.item(0).textContent.orEmpty() else ""
                    }
                }

                val resolved = when (cellType) {
                    "s" -> rawVal.trim().toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                    "b" -> if (rawVal.trim() == "1") "TRUE" else "FALSE"
                    else -> rawVal
                }

                if (resolved.isNotBlank()) {
                    currentRowMap[colIdx] = resolved.trim()
                }
                fallbackCol = colIdx + 1
            }

            if (currentRowMap.isNotEmpty()) {
                val maxCol = currentRowMap.lastKey()
                val rowList = (0..maxCol).map { idx -> currentRowMap[idx].orEmpty() }
                if (rowList.any { it.isNotBlank() }) {
                    rows.add(rowList)
                }
            }
        }
        return rows
    }

    private fun columnIndexFromRef(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }
}
