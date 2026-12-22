package com.example

import com.example.data.model.ProductItem
import com.example.data.model.StaffRole
import com.example.data.util.PinSecurity
import com.example.data.util.SpreadsheetParser
import com.example.data.util.WorksheetImportMode
import com.example.data.util.WorksheetTemplateGenerator
import com.example.ui.components.findProductByScannedCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class TierPriceParserAndPinTest {

    @Test
    fun pinSecurity_hashesAndVerifiesCorrectly() {
        val hash1 = PinSecurity.hashPin("4821")
        val hash2 = PinSecurity.hashPin("4821")
        assertNotEquals(hash1, hash2)
        assertTrue(PinSecurity.verifyPin("4821", hash1))
        assertTrue(PinSecurity.verifyPin("4821", hash2))
        assertFalse(PinSecurity.verifyPin("0000", hash1))
        assertTrue(PinSecurity.verifyPin("", ""))
    }

    @Test
    fun spreadsheetParser_parsesCsvAndMapsPriceTiers() {
        val csv = """
            SKU,Barcode,Product Name,Category,Unit,Price 1,Price 2,Price 3,Stock
            SKU-101,4800101,"Espresso Beans, 1kg",Coffee,bag,"$24.50","$21.00","$18.25",35
            SKU-102,4800102,Oat Milk 1L,Dairy,carton,4.50,3.90,3.40,120
        """.trimIndent()

        val wb = SpreadsheetParser.parseCsv("Catalog.csv", csv)
        assertEquals(1, wb.sheets.size)
        val tab = wb.sheets.first()
        val mapping = SpreadsheetParser.autoDetectMapping(tab.headers)
        assertEquals("SKU", mapping.skuColumn)
        assertEquals("Product Name", mapping.nameColumn)
        assertEquals("Price 1", mapping.price1Column)
        assertEquals("Price 2", mapping.price2Column)
        assertEquals("Price 3", mapping.price3Column)

        val rows = SpreadsheetParser.applyMapping(tab, mapping)
        assertEquals(2, rows.size)
        assertEquals("Espresso Beans, 1kg", rows[0].name)
        assertEquals(24.50, rows[0].price1, 0.001)
        assertEquals(21.00, rows[0].price2, 0.001)
        assertEquals(18.25, rows[0].price3, 0.001)
        assertEquals(35L, rows[0].stockQty)
    }

    @Test
    fun spreadsheetParser_parsesRealXlsxZipWorkbook() {
        val xlsxBytes = buildMinimalXlsxBytes()
        val wb = SpreadsheetParser.parseXlsx("StorePrices.xlsx", ByteArrayInputStream(xlsxBytes))
        assertEquals(1, wb.sheets.size)
        val tab = wb.sheets.first()
        assertEquals("TierPricing", tab.sheetName)
        val mapping = SpreadsheetParser.autoDetectMapping(tab.headers)
        val rows = SpreadsheetParser.applyMapping(tab, mapping)

        assertEquals(1, rows.size)
        assertEquals("SKU-900", rows[0].sku)
        assertEquals("Cold Brew Concentrate", rows[0].name)
        assertEquals(18.50, rows[0].price1, 0.001)
        assertEquals(15.75, rows[0].price2, 0.001)
        assertEquals(13.20, rows[0].price3, 0.001)
        assertEquals(28L, rows[0].stockQty)
    }

    @Test
    fun barcodeLookup_matchesBarcodeSkuAndLeadingZeroVariants() {
        val catalog = listOf(
            ProductItem(id = "1", sku = "SKU-101", barcode = "012345678905", name = "Coffee Beans", price1 = 15.0, price2 = 13.0, price3 = 11.0),
            ProductItem(id = "2", sku = "SKU-202", barcode = "480010200304", name = "Oat Milk", price1 = 4.5, price2 = 4.0, price3 = 3.5),
        )

        assertEquals("1", findProductByScannedCode(catalog, "012345678905")?.id)
        assertEquals("1", findProductByScannedCode(catalog, "0012345678905")?.id)
        assertEquals("2", findProductByScannedCode(catalog, "sku-202")?.id)
        assertNull(findProductByScannedCode(catalog, "999999999999"))
        assertNull(findProductByScannedCode(catalog, "   "))
    }

    @Test
    fun pinSecurity_supportsAlphanumericPasswordsAndLegacyHashes() {
        val v2Hash = PinSecurity.hashPin("TierStore#2026")
        assertTrue(v2Hash.startsWith("v2$"))
        assertTrue(v2Hash.length <= 128)
        assertTrue(PinSecurity.verifyPin("TierStore#2026", v2Hash))
        assertFalse(PinSecurity.verifyPin("wrong-pass", v2Hash))

        // Legacy salt:sha256("0011223344556677:4821")
        val legacySalt = "0011223344556677"
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest("$legacySalt:4821".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertTrue(PinSecurity.verifyPin("4821", "$legacySalt:$digest"))
        assertFalse(PinSecurity.verifyPin("9999", "$legacySalt:$digest"))
    }

    @Test
    fun spreadsheetParser_parsesGoogleWorksheetAccounts() {
        val csv = """
            Username,Password,Display Name,Role,Status
            alice.admin,AdminPass!99,Alice Reyes,Administrator,Active
            marco.supv,SupvPass#12,Marco Tan,Supervisor,Yes
            cashier01,Cash1234,Front Desk 1,Cashier,TRUE
            locked02,Temp0000,Old Staff,Cashier,Disabled
            ,MissingUser,No Name,Cashier,Active
        """.trimIndent()

        val wb = SpreadsheetParser.parseCsv("StaffAccounts.csv", csv)
        val tab = wb.sheets.first()
        assertEquals(WorksheetImportMode.ACCOUNTS, SpreadsheetParser.detectImportMode(tab.headers))

        val mapping = SpreadsheetParser.autoDetectAccountMapping(tab.headers)
        assertEquals("Username", mapping.usernameColumn)
        assertEquals("Password", mapping.passwordColumn)
        assertEquals("Display Name", mapping.displayNameColumn)
        assertEquals("Role", mapping.roleColumn)
        assertEquals("Status", mapping.activeColumn)

        val accounts = SpreadsheetParser.applyAccountMapping(tab, mapping)
        assertEquals(4, accounts.size)
        assertEquals("alice.admin", accounts[0].username)
        assertEquals(StaffRole.ADMINISTRATOR, accounts[0].role)
        assertTrue(accounts[0].active)
        assertEquals(StaffRole.SUPERVISOR, accounts[1].role)
        assertEquals(StaffRole.CASHIER, accounts[2].role)
        assertTrue(accounts[2].active)
        assertFalse(accounts[3].active)
    }

    @Test
    fun spreadsheetParser_parsesStoreItemFormatWithPriceHashNetCostAndMotherCodes() {
        val csv = """
            CATEGORY,CODE,DESCRIPTION, NET COST , PRICE #1 , PRICE #2 , PRICE #3 , PRICE #4 ,MOTHER CODE (1),MOTHER CODE (2),MOTHER CODE (3),,,
            MEDICAL SUPPLIES,205710003016,2N1 DIGITAL FOREHEAD&EAR THERMOMETER (OMRON)," 702.00 "," 1,280.00 "," 1,280.00 "," 1,100.00 "," 1,280.00 ",,,,,,
            GROCERIES,4809010408082,ALFONSO'S CHOCOLATE CHAMPORADO 55G," ?-   "," 42.00 "," 42.00 "," 40.00 "," 42.00 ",4809010408303,4809010408334,4809010408310,,,
            GROCERIES,4809010408082,ALFONSO'S CHOCOLATE CHAMPORADO 55G UPDATED," 33.25 "," 45.00 "," 43.00 "," 41.00 "," 45.00 ",4809010408303,,4809010408310,,,
        """.trimIndent()

        val wb = SpreadsheetParser.parseCsv("ITEMS (LAW).csv", csv)
        val tab = wb.sheets.first()
        assertEquals(11, tab.headers.size) // trailing empty columns trimmed

        val mapping = SpreadsheetParser.autoDetectMapping(tab.headers)
        assertEquals("CATEGORY", mapping.categoryColumn)
        assertEquals("CODE", mapping.skuColumn)
        assertEquals("CODE", mapping.barcodeColumn)
        assertEquals("DESCRIPTION", mapping.nameColumn)
        assertEquals("NET COST", mapping.netCostColumn)
        assertEquals("PRICE #1", mapping.price1Column)
        assertEquals("PRICE #2", mapping.price2Column)
        assertEquals("PRICE #3", mapping.price3Column)
        assertEquals("MOTHER CODE (1)", mapping.motherCode1Column)
        assertEquals("MOTHER CODE (2)", mapping.motherCode2Column)
        assertEquals("MOTHER CODE (3)", mapping.motherCode3Column)

        val rows = SpreadsheetParser.applyMapping(tab, mapping)
        assertEquals(2, rows.size) // duplicate CODE deduplicated
        assertEquals(702.00, rows[0].netCost ?: 0.0, 0.001)
        assertEquals(1280.00, rows[0].price1, 0.001)
        assertEquals(1100.00, rows[0].price3, 0.001)

        assertEquals(33.25, rows[1].netCost ?: 0.0, 0.001)
        assertEquals(45.00, rows[1].price1, 0.001)
        assertEquals(listOf("4809010408303", "4809010408310"), rows[1].motherCodes)
    }

    @Test
    fun worksheetTemplateGenerator_generatesRoundTripXlsxAndCsvUploadFormat() {
        val sampleCatalog = listOf(
            ProductItem(
                id = "4809010408082",
                sku = "4809010408082",
                barcode = "4809010408082",
                name = "CHAMPORADO 55G",
                category = "GROCERIES",
                price1 = 42.0,
                price2 = 40.0,
                price3 = 38.0,
                netCost = 33.25,
                motherCodes = listOf("4809010408303", "4809010408334"),
            )
        )

        val csv = WorksheetTemplateGenerator.buildCsv(sampleCatalog, useExistingCatalog = true)
        assertTrue(csv.lines().first().contains("CATEGORY,CODE,DESCRIPTION,NET COST,PRICE #1,PRICE #2,PRICE #3,MOTHER CODE (1),MOTHER CODE (2),MOTHER CODE (3)"))

        val xlsxOut = ByteArrayOutputStream()
        WorksheetTemplateGenerator.writeXlsx(xlsxOut, sampleCatalog, useExistingCatalog = true)
        val parsedWb = SpreadsheetParser.parseXlsx(
            "Knopper_Inquiry_Items_Upload.xlsx",
            ByteArrayInputStream(xlsxOut.toByteArray()),
        )
        val tab = parsedWb.sheets.first()
        assertEquals("ITEMS", tab.sheetName)
        assertEquals(WorksheetTemplateGenerator.ITEM_UPLOAD_HEADERS, tab.headers)

        val mapping = SpreadsheetParser.autoDetectMapping(tab.headers)
        val rows = SpreadsheetParser.applyMapping(tab, mapping)
        assertEquals(1, rows.size)
        assertEquals("4809010408082", rows[0].sku)
        assertEquals(33.25, rows[0].netCost ?: 0.0, 0.001)
        assertEquals(42.0, rows[0].price1, 0.001)
        assertEquals(40.0, rows[0].price2, 0.001)
        assertEquals(38.0, rows[0].price3, 0.001)
        assertEquals(listOf("4809010408303", "4809010408334"), rows[0].motherCodes)
    }

    @Test
    fun barcodeLookup_matchesMotherCodes() {
        val catalog = listOf(
            ProductItem(
                id = "1",
                sku = "4809010408082",
                barcode = "4809010408082",
                name = "CHAMPORADO 55G",
                motherCodes = listOf("4809010408303", "04809010408334"),
                price1 = 42.0,
                price2 = 42.0,
                price3 = 42.0,
            ),
        )
        assertEquals("1", findProductByScannedCode(catalog, "4809010408303")?.id)
        assertEquals("1", findProductByScannedCode(catalog, "4809010408334")?.id)
    }

    private fun buildMinimalXlsxBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            fun addEntry(name: String, xml: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            addEntry(
                "xl/workbook.xml",
                """
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="TierPricing" sheetId="1" r:id="rId1"/>
                  </sheets>
                </workbook>
                """.trimIndent()
            )
            addEntry(
                "xl/_rels/workbook.xml.rels",
                """
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
                </Relationships>
                """.trimIndent()
            )
            addEntry(
                "xl/sharedStrings.xml",
                """
                <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <si><t>SKU</t></si>
                  <si><t>Name</t></si>
                  <si><t>Price 1</t></si>
                  <si><t>Price 2</t></si>
                  <si><t>Price 3</t></si>
                  <si><t>Stock</t></si>
                  <si><t>SKU-900</t></si>
                  <si><t>Cold Brew Concentrate</t></si>
                </sst>
                """.trimIndent()
            )
            addEntry(
                "xl/worksheets/sheet1.xml",
                """
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData>
                    <row r="1">
                      <c r="A1" t="s"><v>0</v></c>
                      <c r="B1" t="s"><v>1</v></c>
                      <c r="C1" t="s"><v>2</v></c>
                      <c r="D1" t="s"><v>3</v></c>
                      <c r="E1" t="s"><v>4</v></c>
                      <c r="F1" t="s"><v>5</v></c>
                    </row>
                    <row r="2">
                      <c r="A2" t="s"><v>6</v></c>
                      <c r="B2" t="s"><v>7</v></c>
                      <c r="C2"><v>18.50</v></c>
                      <c r="D2"><v>15.75</v></c>
                      <c r="E2"><v>13.20</v></c>
                      <c r="F2"><v>28</v></c>
                    </row>
                  </sheetData>
                </worksheet>
                """.trimIndent()
            )
        }
        return out.toByteArray()
    }
}
