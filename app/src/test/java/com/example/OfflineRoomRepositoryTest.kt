package com.example

import com.example.data.drive.DriveApiDisabledException
import com.example.data.drive.GoogleDriveService
import com.example.data.local.AuditLogEntryEntity
import com.example.data.local.BarcodeScanLogEntity
import com.example.data.local.BranchEntity
import com.example.data.local.DriveSheetConfigEntity
import com.example.data.local.ItemAdjustmentEntity
import com.example.data.local.ProductItemEntity
import com.example.data.local.ProductSkuIdTuple
import com.example.data.local.StaffMemberEntity
import com.example.data.local.TierPriceDao
import com.example.data.local.TransferOutEntryEntity
import com.example.data.local.TransferOutTransactionEntity
import com.example.data.local.WorkspaceSettingsEntity
import com.example.data.model.ProductItem
import com.example.data.model.StaffRole
import com.example.data.model.TransferOutTransaction
import com.example.data.repository.TierPriceRepository
import com.example.data.util.ItemAdjustmentReportGenerator
import com.example.data.util.PinSecurity
import com.example.data.util.SpreadsheetParser
import com.example.data.util.TransferOutReportGenerator
import com.example.data.util.UnfoundReportGenerator
import com.example.ui.components.findProductByScannedCode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OfflineRoomRepositoryTest {

    private lateinit var fakeDao: InMemoryTierPriceDao
    private lateinit var repository: TierPriceRepository

    @Before
    fun setup() {
        fakeDao = InMemoryTierPriceDao()
        repository = TierPriceRepository(fakeDao) { block -> block() }
    }

    @Test
    fun offlineWorkspace_seedsDefaultKnopperAdminAndSettingsWithoutNetwork() = runBlocking {
        val res = repository.ensureDefaultWorkspaceSeeded("local_store", "Knopper")
        assertTrue(res.isSuccess)

        val settings = repository.observeSettings("local_store").first()
        assertNotNull(settings)
        assertEquals("Main Store", settings?.storeName)
        assertEquals("₱", settings?.currencySymbol)
        assertEquals("₱1,280.00", com.example.ui.screens.formatCurrency(1280.0, settings!!.currencySymbol))

        val staff = repository.observeStaff("local_store").first()
        assertEquals(1, staff.size)
        val admin = staff.first()
        assertEquals("Knopper", admin.username)
        assertEquals("knopper", admin.effectiveUsername)
        assertEquals(StaffRole.ADMINISTRATOR, admin.staffRole)
        assertTrue(admin.hasPinConfigured)
        assertTrue(PinSecurity.verifyPin("blnlkn", admin.pinHash))
        assertEquals(false, PinSecurity.verifyPin("wrongpass", admin.pinHash))
    }

    @Test
    fun offlineWorkspace_upgradesLegacyPasswordlessAdminToKnopper() = runBlocking {
        fakeDao.upsertStaffList(
            listOf(
                StaffMemberEntity(
                    id = "staff_admin",
                    userId = "local_store",
                    username = "admin",
                    displayName = "Store Administrator",
                    role = StaffRole.ADMINISTRATOR.name,
                    pinHash = "",
                    active = true,
                    createdAtMillis = 1000L,
                    updatedAtMillis = 1000L,
                ),
                StaffMemberEntity(
                    id = "staff_cashier",
                    userId = "local_store",
                    username = "cashier",
                    displayName = "Front Cashier",
                    role = StaffRole.CASHIER.name,
                    pinHash = "",
                    active = true,
                    createdAtMillis = 1000L,
                    updatedAtMillis = 1000L,
                ),
            )
        )

        repository.ensureDefaultWorkspaceSeeded("local_store", "Knopper").getOrThrow()

        val staff = repository.observeStaff("local_store").first()
        assertEquals(1, staff.size)
        val upgraded = staff.first()
        assertEquals("Knopper", upgraded.username)
        assertTrue(PinSecurity.verifyPin("blnlkn", upgraded.pinHash))
    }

    @Test
    fun googleSheetRows_persistOfflineAndSupportResyncWithoutDuplication() = runBlocking {
        repository.ensureDefaultWorkspaceSeeded("local_store", "Store Administrator")

        val initialCsv = """
            CATEGORY,CODE,DESCRIPTION,NET COST,PRICE #1,PRICE #2,PRICE #3,MOTHER CODE (1),MOTHER CODE (2),MOTHER CODE (3)
            GROCERIES,4809010408082,CHAMPORADO 55G,33.25,42.00,40.00,38.00,4809010408303,4809010408334,
            BEVERAGES,480001001001,ESPRESSO BEANS 1KG,14.00,24.99,21.50,18.75,,,
        """.trimIndent()

        val wb1 = SpreadsheetParser.parseCsv("Sheet-abc", initialCsv, sourceType = "PUBLIC_LINK")
        val tab1 = wb1.sheets.first()
        val mapping1 = SpreadsheetParser.autoDetectMapping(tab1.headers)
        val rows1 = SpreadsheetParser.applyMapping(tab1, mapping1)

        val sync1 = repository.syncWorksheetRows(
            userId = "local_store",
            rows = rows1,
            existingProductIdsBySku = emptyMap(),
            fileId = "sheet_abc_123",
            fileName = "MasterPriceSheet",
            mimeType = "application/vnd.google-apps.spreadsheet",
            sheetName = tab1.sheetName,
            sourceType = "PUBLIC_LINK",
            skuColumn = mapping1.skuColumn,
            barcodeColumn = mapping1.barcodeColumn,
            nameColumn = mapping1.nameColumn,
            categoryColumn = mapping1.categoryColumn,
            unitColumn = mapping1.unitColumn,
            price1Column = mapping1.price1Column,
            price2Column = mapping1.price2Column,
            price3Column = mapping1.price3Column,
            stockColumn = mapping1.stockColumn,
            netCostColumn = mapping1.netCostColumn,
            motherCode1Column = mapping1.motherCode1Column,
            motherCode2Column = mapping1.motherCode2Column,
            motherCode3Column = mapping1.motherCode3Column,
        )
        assertEquals(2, sync1.getOrThrow())

        val offlineProducts = repository.observeProducts("local_store").first()
        assertEquals(2, offlineProducts.size)
        val matchedByMotherCode = findProductByScannedCode(offlineProducts, "4809010408303")
        assertEquals("CHAMPORADO 55G", matchedByMotherCode?.name)

        // Simulate later Google Sheet price update sync while keeping same SKU -> should update in-place
        val updatedCsv = """
            CATEGORY,CODE,DESCRIPTION,NET COST,PRICE #1,PRICE #2,PRICE #3,MOTHER CODE (1),MOTHER CODE (2),MOTHER CODE (3)
            GROCERIES,4809010408082,CHAMPORADO 55G,35.00,45.00,42.50,39.50,4809010408303,4809010408334,
        """.trimIndent()
        val wb2 = SpreadsheetParser.parseCsv("Sheet-abc", updatedCsv, sourceType = "PUBLIC_LINK")
        val tab2 = wb2.sheets.first()
        val rows2 = SpreadsheetParser.applyMapping(tab2, SpreadsheetParser.autoDetectMapping(tab2.headers))

        repository.syncWorksheetRows(
            userId = "local_store",
            rows = rows2,
            existingProductIdsBySku = emptyMap(),
            fileId = "sheet_abc_123",
            fileName = "MasterPriceSheet",
            mimeType = "application/vnd.google-apps.spreadsheet",
            sheetName = tab2.sheetName,
            sourceType = "PUBLIC_LINK",
            skuColumn = mapping1.skuColumn,
            barcodeColumn = mapping1.barcodeColumn,
            nameColumn = mapping1.nameColumn,
            categoryColumn = mapping1.categoryColumn,
            unitColumn = mapping1.unitColumn,
            price1Column = mapping1.price1Column,
            price2Column = mapping1.price2Column,
            price3Column = mapping1.price3Column,
            stockColumn = mapping1.stockColumn,
            netCostColumn = mapping1.netCostColumn,
            motherCode1Column = mapping1.motherCode1Column,
            motherCode2Column = mapping1.motherCode2Column,
            motherCode3Column = mapping1.motherCode3Column,
        ).getOrThrow()

        val afterResync = repository.observeProducts("local_store").first()
        assertEquals(2, afterResync.size)
        val updatedChamporado = afterResync.first { it.sku == "4809010408082" }
        assertEquals(45.00, updatedChamporado.price1, 0.001)

        val savedConfigs = repository.observeDriveConfigs("local_store").first()
        assertEquals(1, savedConfigs.size)
        assertEquals("sheet_abc_123", savedConfigs.first().fileId)

        val settings = repository.observeSettings("local_store").first()
        assertEquals("MasterPriceSheet", settings?.activeDriveFileName)
        assertNotNull(settings?.lastSyncedAtMillis)
    }

    @Test
    fun worksheetStaffAccounts_syncAndAuthenticateOffline() = runBlocking {
        repository.ensureDefaultWorkspaceSeeded("local_store", "Store Administrator")

        val staffCsv = """
            Username,Password,Display Name,Role,Status
            cashier.ana,AnaPass!22,Ana Cruz,Cashier,Active
            supv.leo,LeoPass#99,Leo Gomez,Supervisor,Active
        """.trimIndent()
        val wb = SpreadsheetParser.parseCsv("Accounts.csv", staffCsv)
        val tab = wb.sheets.first()
        val acctRows = SpreadsheetParser.applyAccountMapping(tab, SpreadsheetParser.autoDetectAccountMapping(tab.headers))

        val count = repository.syncStaffAccountRows(
            userId = "local_store",
            rows = acctRows,
            existingStaffIdsByUsername = emptyMap(),
            sourceSheet = "Accounts.csv (Sheet1)",
        ).getOrThrow()
        assertEquals(2, count)

        val staff = repository.observeStaff("local_store").first()
        val ana = staff.first { it.effectiveUsername == "cashier.ana" }
        assertEquals(StaffRole.CASHIER, ana.staffRole)
        assertTrue(PinSecurity.verifyPin("AnaPass!22", ana.pinHash))
    }

    @Test
    fun googleDriveService_extractsSheetIdsFromUrlsAndRawIds() {
        val drive = GoogleDriveService()
        assertEquals(
            "1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms",
            drive.extractGoogleSheetId("https://docs.google.com/spreadsheets/d/1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms/edit#gid=0")
        )
        assertEquals(
            "1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms",
            drive.extractGoogleSheetId("1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms")
        )
    }

    @Test
    fun appThemeMode_resolvesAndTogglesLightAndDarkCorrectly() {
        assertEquals(com.example.ui.theme.AppThemeMode.SYSTEM, com.example.ui.theme.AppThemeMode.fromRaw(null))
        assertEquals(com.example.ui.theme.AppThemeMode.DARK, com.example.ui.theme.AppThemeMode.fromRaw("dark"))
        assertEquals(com.example.ui.theme.AppThemeMode.LIGHT, com.example.ui.theme.AppThemeMode.fromRaw("LIGHT"))

        assertTrue(com.example.ui.theme.AppThemeMode.resolveDarkTheme(com.example.ui.theme.AppThemeMode.DARK, false))
        assertEquals(false, com.example.ui.theme.AppThemeMode.resolveDarkTheme(com.example.ui.theme.AppThemeMode.LIGHT, true))
        assertTrue(com.example.ui.theme.AppThemeMode.resolveDarkTheme(com.example.ui.theme.AppThemeMode.SYSTEM, true))
        assertEquals(false, com.example.ui.theme.AppThemeMode.resolveDarkTheme(com.example.ui.theme.AppThemeMode.SYSTEM, false))

        assertEquals(com.example.ui.theme.AppThemeMode.LIGHT, com.example.ui.theme.AppThemeMode.toggledMode(currentlyDark = true))
        assertEquals(com.example.ui.theme.AppThemeMode.DARK, com.example.ui.theme.AppThemeMode.toggledMode(currentlyDark = false))
    }

    @Test
    fun unitCostViewing_isRestrictedToAdministratorRoleOnly() {
        assertTrue(StaffRole.ADMINISTRATOR.canViewUnitCost)
        assertEquals(false, StaffRole.SUPERVISOR.canViewUnitCost)
        assertEquals(false, StaffRole.CASHIER.canViewUnitCost)

        assertTrue(StaffRole.CASHIER.blockScreenshots)
        assertEquals(false, StaffRole.ADMINISTRATOR.blockScreenshots)
        assertEquals(false, StaffRole.SUPERVISOR.blockScreenshots)
    }

    @Test
    fun cashierMasterDataSync_isPermittedForItemUpdatesOnly() {
        assertTrue(StaffRole.CASHIER.canTriggerExistingSync)
        assertEquals(false, StaffRole.CASHIER.canConfigureDrive)
        assertEquals(false, StaffRole.CASHIER.canManageStaffAndSettings)
        assertEquals(false, StaffRole.CASHIER.canManageCatalog)
        assertEquals(false, StaffRole.CASHIER.canEditPrices)
        assertEquals(false, StaffRole.CASHIER.canViewAuditLogs)
    }

    @Test
    fun barcodeScanLog_tracksUnfoundItemsAllowsExpectedDetailsAndGeneratesReports() = runBlocking {
        val foundProduct = ProductItem(id = "sku1", sku = "SKU-1", barcode = "111222333", name = "Alcohol 70%", price1 = 45.0)
        repository.recordBarcodeScan("111222333", foundProduct, "Front Cashier").getOrThrow()

        // Scan same unfound code twice -> should deduplicate and increment scanCount
        val unfound1 = repository.recordBarcodeScan("480999000111", null, "Front Cashier").getOrThrow()
        val unfound2 = repository.recordBarcodeScan("480999000111", null, "Shift Supervisor").getOrThrow()
        assertEquals(unfound1.id, unfound2.id)
        assertEquals(2, unfound2.scanCount)
        assertEquals(false, unfound2.matched)

        // Add expected details for what the unfound item is supposed to be
        repository.updateUnfoundScanDetails(
            logId = unfound2.id,
            expectedName = "10CC Syringe (Terumo) 100's",
            expectedCategory = "MEDICAL SUPPLIES",
            expectedPrice1 = 20.0,
            expectedPrice2 = 18.0,
            expectedPrice3 = 12.0,
            expectedNetCost = 10.0,
            expectedQty = 25L,
            notes = "Aisle 2 shelf B",
            reportedBy = "Shift Supervisor",
            resolved = false,
        ).getOrThrow()

        val logs = repository.observeScanLogs().first()
        val unfoundEntry = logs.first { it.id == unfound2.id }
        assertTrue(unfoundEntry.hasDetailsInput)
        assertEquals("10CC Syringe (Terumo) 100's", unfoundEntry.expectedName)
        assertEquals(20.0, unfoundEntry.expectedPrice1 ?: 0.0, 0.001)

        // Generate text, CSV, and XLSX reports exclusively for unfound items
        val summary = UnfoundReportGenerator.buildSummaryText("Main Store", "₱", logs)
        assertTrue(summary.contains("480999000111"))
        assertTrue(summary.contains("10CC Syringe (Terumo) 100's"))
        assertTrue(summary.contains("₱20.00"))
        assertTrue(!summary.contains("111222333"))

        val csv = UnfoundReportGenerator.buildCsv(logs)
        assertTrue(csv.contains("BARCODE,SCAN COUNT,STATUS,EXPECTED DESCRIPTION"))
        assertTrue(csv.contains("480999000111,2,Details Ready,10CC Syringe (Terumo) 100's"))

        val xlsxOut = ByteArrayOutputStream()
        UnfoundReportGenerator.writeXlsx(xlsxOut, logs)
        val parsed = SpreadsheetParser.parseXlsx(
            fileName = "UnfoundReport.xlsx",
            inputStream = ByteArrayInputStream(xlsxOut.toByteArray()),
            sourceType = "LOCAL_FILE",
        )
        val tab = parsed.sheets.first()
        val barcodeIdx = tab.headers.indexOf("BARCODE")
        val descIdx = tab.headers.indexOf("EXPECTED DESCRIPTION")
        assertEquals(1, tab.rows.size)
        assertEquals("480999000111", tab.rows.first()[barcodeIdx])
        assertEquals("10CC Syringe (Terumo) 100's", tab.rows.first()[descIdx])

        // Adding/syncing matching barcode resolves the unfound entry automatically
        repository.markUnfoundResolvedForCodes(listOf("480999000111"))
        val updatedLogs = repository.observeScanLogs().first()
        assertTrue(updatedLogs.first { it.id == unfound2.id }.resolved)
    }

    @Test
    fun transferOutStocks_savesEntriesComputesTotalCostAndGeneratesExactReportColumns() = runBlocking {
        val entry1 = repository.upsertTransferOutEntry(
            existingId = null,
            ndc = "4809010408082",
            description = "CHAMPORADO 55G",
            quantity = 4L,
            cost = 33.25,
            transferToBranchName = "North Branch",
            transferredBy = "Knopper",
            notes = "Urgent restock",
        ).getOrThrow()

        val entry2 = repository.upsertTransferOutEntry(
            existingId = null,
            ndc = "00069-0154-01",
            description = "PARACETAMOL 500MG",
            quantity = 10L,
            cost = 5.50,
            transferToBranchName = "South Annex",
            transferredBy = "Knopper",
        ).getOrThrow()

        assertEquals(133.0, entry1.totalCost, 0.001)
        assertEquals(55.0, entry2.totalCost, 0.001)

        val stored = repository.observeTransferOutEntries().first()
        assertEquals(2, stored.size)

        val csv = TransferOutReportGenerator.buildCsv(stored)
        val csvLines = csv.trim().lines()
        assertEquals(
            "NDC,Description,Quantity,Cost,Total Cost,Transfer to Branch Name",
            csvLines.first()
        )
        assertTrue(csv.contains("4809010408082,CHAMPORADO 55G,4,33.25,133.00,North Branch"))
        assertTrue(csv.contains("00069-0154-01,PARACETAMOL 500MG,10,5.50,55.00,South Annex"))

        val xlsxOut = ByteArrayOutputStream()
        TransferOutReportGenerator.writeXlsx(xlsxOut, listOf(entry1, entry2))
        val parsed = SpreadsheetParser.parseXlsx(
            fileName = "TransferOut.xlsx",
            inputStream = ByteArrayInputStream(xlsxOut.toByteArray()),
            sourceType = "LOCAL_FILE",
        )
        val tab = parsed.sheets.first()
        assertEquals(
            listOf("NDC", "Description", "Quantity", "Cost", "Total Cost", "Transfer to Branch Name"),
            tab.headers
        )
        assertEquals(2, tab.rows.size)
        assertEquals("4809010408082", tab.rows[0][0])
        assertEquals("CHAMPORADO 55G", tab.rows[0][1])
        assertEquals("4", tab.rows[0][2])
        assertEquals("33.25", tab.rows[0][3])
        assertEquals("133", tab.rows[0][4].removeSuffix(".0").removeSuffix(".00"))
        assertEquals("North Branch", tab.rows[0][5])

        val summary = TransferOutReportGenerator.buildSummaryText("Main Store", "₱", listOf(entry1, entry2))
        assertTrue(summary.contains("TRANSFER OUT STOCKS REPORT"))
        assertTrue(summary.contains("₱188.00"))
        assertTrue(summary.contains("North Branch"))

        // Cashier role hides unit cost & total cost in Transfer Out tab and reports
        assertTrue(StaffRole.ADMINISTRATOR.canViewTransferCost)
        assertTrue(StaffRole.SUPERVISOR.canViewTransferCost)
        assertEquals(false, StaffRole.CASHIER.canViewTransferCost)

        val cashierCsv = TransferOutReportGenerator.buildCsv(listOf(entry1), includeCost = false)
        assertEquals(
            "NDC,Description,Quantity,Transfer to Branch Name",
            cashierCsv.trim().lines().first()
        )
        assertTrue(!cashierCsv.contains("33.25"))
        assertTrue(!cashierCsv.contains("133.00"))

        val cashierSummary = TransferOutReportGenerator.buildSummaryText(
            sourceStoreName = "Main Store",
            currencySymbol = "₱",
            entries = listOf(entry1),
            includeCost = false,
        )
        assertTrue(!cashierSummary.contains("33.25"))
        assertTrue(!cashierSummary.contains("133.00"))
        assertTrue(cashierSummary.contains("North Branch"))
    }

    @Test
    fun adminBranches_persistWithRequiredNameAndOptionalAddressAndDetails() = runBlocking {
        val branch1 = repository.upsertBranch(
            existingId = null,
            branchName = "Makati Branch",
            address = "123 Ayala Ave, Makati City",
            contactDetails = "Mgr: Carlo Reyes (0917-555-0100)",
            notes = "Open Mon-Sun 8AM-8PM",
        ).getOrThrow()

        val branch2 = repository.upsertBranch(
            existingId = null,
            branchName = "Cebu Hub",
            address = "",
            contactDetails = "",
            notes = "",
        ).getOrThrow()

        val branches = repository.observeBranches().first()
        assertEquals(2, branches.size)
        assertEquals("Cebu Hub", branches[0].branchName)
        assertEquals("Makati Branch", branches[1].branchName)
        assertEquals("123 Ayala Ave, Makati City", branches[1].address)
        assertEquals("Mgr: Carlo Reyes (0917-555-0100)", branches[1].contactDetails)

        repository.deleteBranch(branch2.id).getOrThrow()
        assertEquals(1, repository.observeBranches().first().size)
        assertEquals(branch1.id, repository.observeBranches().first().first().id)
    }

    @Test
    fun itemAdjustmentRecord_persistsComputesVarianceAndGeneratesExactReportColumns() = runBlocking {
        val adj1 = repository.upsertItemAdjustment(
            existingId = null,
            nbc = "4809010408082",
            description = "CHAMPORADO 55G",
            posQty = 20L,
            actualQty = 17L,
            branchName = "Makati Branch",
            remarks = "Damaged during unloading",
            adjustedBy = "Knopper",
        ).getOrThrow()

        val adj2 = repository.upsertItemAdjustment(
            existingId = null,
            nbc = "00069-0154-01",
            description = "PARACETAMOL 500MG",
            posQty = 10L,
            actualQty = 13L,
            branchName = "North Branch",
            remarks = "Counting Error",
            adjustedBy = "Ana Cruz",
        ).getOrThrow()

        assertEquals(-3L, adj1.variance)
        assertEquals(3L, adj2.variance)

        val stored = repository.observeItemAdjustments().first()
        assertEquals(2, stored.size)

        val csv = ItemAdjustmentReportGenerator.buildCsv(listOf(adj1, adj2))
        val csvLines = csv.trim().lines()
        assertEquals(
            "NBC,Description,POS Qty,Actual Qty,Branch Name,Remarks",
            csvLines.first()
        )
        assertTrue(csv.contains("4809010408082,CHAMPORADO 55G,20,17,Makati Branch,Damaged during unloading"))
        assertTrue(csv.contains("00069-0154-01,PARACETAMOL 500MG,10,13,North Branch,Counting Error"))

        val xlsxOut = ByteArrayOutputStream()
        ItemAdjustmentReportGenerator.writeXlsx(xlsxOut, listOf(adj1, adj2))
        val parsed = SpreadsheetParser.parseXlsx(
            fileName = "ItemAdjustmentRecord.xlsx",
            inputStream = ByteArrayInputStream(xlsxOut.toByteArray()),
            sourceType = "LOCAL_FILE",
        )
        val tab = parsed.sheets.first()
        assertEquals(
            listOf("NBC", "Description", "POS Qty", "Actual Qty", "Branch Name", "Remarks"),
            tab.headers
        )
        assertEquals(2, tab.rows.size)
        assertEquals("4809010408082", tab.rows[0][0])
        assertEquals("CHAMPORADO 55G", tab.rows[0][1])
        assertEquals("20", tab.rows[0][2])
        assertEquals("17", tab.rows[0][3])
        assertEquals("Makati Branch", tab.rows[0][4])
        assertEquals("Damaged during unloading", tab.rows[0][5])

        val summary = ItemAdjustmentReportGenerator.buildSummaryText("Main Store", listOf(adj1, adj2))
        assertTrue(summary.contains("ITEM ADJUSTMENT RECORD REPORT"))
        assertTrue(summary.contains("Makati Branch"))
        assertTrue(summary.contains("Damaged during unloading"))
    }

    @Test
    fun transferOutTransactions_saveSyncAndClearDraftForNewTransaction() = runBlocking {
        repository.ensureDefaultWorkspaceSeeded("local_store", "Knopper")

        val drive = GoogleDriveService()
        assertEquals(
            "1FolderAbcDefGhiJkLmN",
            drive.extractDriveFolderId("https://drive.google.com/drive/folders/1FolderAbcDefGhiJkLmN?usp=sharing")
        )
        assertEquals(
            "1FolderAbcDefGhiJkLmN",
            drive.extractDriveFolderId("1FolderAbcDefGhiJkLmN")
        )

        repository.updateTransferOutDriveLocation(
            userId = "local_store",
            folderId = "1FolderAbcDefGhiJkLmN",
            folderName = "Knopper Transfer Out",
        ).getOrThrow()
        val settings = repository.observeSettings("local_store").first()
        assertEquals("1FolderAbcDefGhiJkLmN", settings?.transferOutDriveFolderId)
        assertEquals("Knopper Transfer Out", settings?.transferOutDriveFolderName)

        val item1 = repository.upsertTransferOutEntry(
            existingId = null,
            ndc = "4809010408082",
            description = "CHAMPORADO 55G|Special Pack",
            quantity = 4L,
            cost = 33.25,
            transferToBranchName = "Cebu Branch",
            transferredBy = "Knopper",
            notes = "Urgent\\Box #1",
        ).getOrThrow()

        val draftBefore = repository.observeTransferOutEntries().first()
        assertEquals(1, draftBefore.size)

        val savedTxn = repository.saveTransferOutTransactionFromEntries(
            referenceCode = "TXN-20261217-001",
            entries = listOf(item1),
            createdBy = "Knopper",
            notes = "Batch 1",
            driveFolderId = "1FolderAbcDefGhiJkLmN",
            driveFolderName = "Knopper Transfer Out",
            driveFileId = "drive_file_001",
            driveFileName = "Knopper_Transfer_Out_TXN-20261217-001.xlsx",
            syncStatus = TransferOutTransaction.SYNC_STATUS_SYNCED,
            syncedAtMillis = 123456L,
            clearDraftEntries = true,
        ).getOrThrow()

        assertTrue(savedTxn.isSynced)
        assertEquals(1, savedTxn.itemCount)
        assertEquals(4L, savedTxn.totalQuantity)
        assertEquals(133.0, savedTxn.totalCost, 0.001)
        assertEquals("CHAMPORADO 55G|Special Pack", savedTxn.items.first().description)
        assertEquals("Urgent\\Box #1", savedTxn.items.first().notes)

        // Draft list is cleared so user is ready for a new transaction
        val draftAfter = repository.observeTransferOutEntries().first()
        assertTrue(draftAfter.isEmpty())

        val txns = repository.observeTransferOutTransactions().first()
        assertEquals(1, txns.size)
        assertEquals("TXN-20261217-001", txns.first().referenceCode)
    }

    @Test
    fun googleDriveService_parses403ApiDisabledErrorIntoFriendlyActivationException() {
        val raw403Message =
            "Google Drive API has not been used in project 148785591150 before or it is disabled. " +
                "Enable it by visiting https://console.developers.google.com/apis/api/drive.googleapis.com/overview?project=148785591150 then retry. " +
                "If you enabled this API recently, wait a few minutes for the action to propagate to our systems and retry."

        assertEquals(
            "https://console.developers.google.com/apis/api/drive.googleapis.com/overview?project=148785591150",
            GoogleDriveService.parseApiActivationUrl(raw403Message)
        )
        assertTrue(GoogleDriveService.isApiDisabledError(403, raw403Message))

        val ex = GoogleDriveService.buildFriendlyApiError(
            code = 403,
            prefix = "Google Drive error",
            rawMessage = raw403Message,
        )
        assertTrue(ex is DriveApiDisabledException)
        val disabled = ex as DriveApiDisabledException
        assertEquals("Google Drive API", disabled.serviceName)
        assertEquals(
            "https://console.developers.google.com/apis/api/drive.googleapis.com/overview?project=148785591150",
            disabled.activationUrl
        )
        assertTrue(disabled.message.contains("148785591150"))
        assertTrue(disabled.message.contains("System Drive Picker"))

        val regularErr = GoogleDriveService.buildFriendlyApiError(
            code = 404,
            prefix = "Google Drive error",
            rawMessage = "File not found",
        )
        assertTrue(regularErr !is DriveApiDisabledException)
        assertEquals("Google Drive error (404): File not found", regularErr.message)
    }
}

private class InMemoryTierPriceDao : TierPriceDao {
    private val settingsFlow = MutableStateFlow<WorkspaceSettingsEntity?>(null)
    private val staffFlow = MutableStateFlow<Map<String, StaffMemberEntity>>(emptyMap())
    private val productsFlow = MutableStateFlow<Map<String, ProductItemEntity>>(emptyMap())
    private val configsFlow = MutableStateFlow<Map<String, DriveSheetConfigEntity>>(emptyMap())
    private val auditFlow = MutableStateFlow<List<AuditLogEntryEntity>>(emptyList())
    private val scanLogFlow = MutableStateFlow<Map<String, BarcodeScanLogEntity>>(emptyMap())
    private val transferOutFlow = MutableStateFlow<Map<String, TransferOutEntryEntity>>(emptyMap())
    private val transferOutTxnFlow = MutableStateFlow<Map<String, TransferOutTransactionEntity>>(emptyMap())
    private val branchesFlow = MutableStateFlow<Map<String, BranchEntity>>(emptyMap())
    private val adjustmentsFlow = MutableStateFlow<Map<String, ItemAdjustmentEntity>>(emptyMap())

    override fun observeSettings(): Flow<WorkspaceSettingsEntity?> = settingsFlow

    override suspend fun getSettingsOnce(): WorkspaceSettingsEntity? = settingsFlow.value

    override suspend fun upsertSettings(entity: WorkspaceSettingsEntity) {
        settingsFlow.value = entity
    }

    override fun observeStaff(): Flow<List<StaffMemberEntity>> = staffFlow.map { it.values.toList() }

    override suspend fun getStaffCount(): Int = staffFlow.value.size

    override suspend fun getStaffById(id: String): StaffMemberEntity? = staffFlow.value[id]

    override suspend fun getAllStaffOnce(): List<StaffMemberEntity> = staffFlow.value.values.toList()

    override suspend fun upsertStaff(entity: StaffMemberEntity) {
        staffFlow.value = staffFlow.value + (entity.id to entity)
    }

    override suspend fun upsertStaffList(entities: List<StaffMemberEntity>) {
        val mutable = staffFlow.value.toMutableMap()
        entities.forEach { mutable[it.id] = it }
        staffFlow.value = mutable
    }

    override suspend fun deleteStaffById(id: String) {
        staffFlow.value = staffFlow.value - id
    }

    override fun observeProducts(): Flow<List<ProductItemEntity>> =
        productsFlow.map { it.values.sortedBy { p -> p.name.lowercase() } }

    override suspend fun getAllProductSkuIds(): List<ProductSkuIdTuple> =
        productsFlow.value.values.map { ProductSkuIdTuple(it.id, it.sku) }

    override suspend fun getProductById(id: String): ProductItemEntity? = productsFlow.value[id]

    override suspend fun upsertProduct(entity: ProductItemEntity) {
        productsFlow.value = productsFlow.value + (entity.id to entity)
    }

    override suspend fun upsertProducts(entities: List<ProductItemEntity>) {
        val mutable = productsFlow.value.toMutableMap()
        entities.forEach { mutable[it.id] = it }
        productsFlow.value = mutable
    }

    override suspend fun deleteProductById(id: String) {
        productsFlow.value = productsFlow.value - id
    }

    override fun observeDriveConfigs(): Flow<List<DriveSheetConfigEntity>> =
        configsFlow.map { it.values.sortedByDescending { c -> c.updatedAtMillis } }

    override suspend fun getDriveConfigById(id: String): DriveSheetConfigEntity? = configsFlow.value[id]

    override suspend fun upsertDriveConfig(entity: DriveSheetConfigEntity) {
        configsFlow.value = configsFlow.value + (entity.id to entity)
    }

    override suspend fun deleteDriveConfigById(id: String) {
        configsFlow.value = configsFlow.value - id
    }

    override fun observeRecentAuditLogs(): Flow<List<AuditLogEntryEntity>> =
        auditFlow.map { it.sortedByDescending { e -> e.createdAtMillis }.take(50) }

    override suspend fun insertAuditLog(entity: AuditLogEntryEntity) {
        auditFlow.value = auditFlow.value + entity
    }

    override suspend fun trimOldAuditLogs(keepCount: Int) {
        auditFlow.value = auditFlow.value.sortedByDescending { it.createdAtMillis }.take(keepCount)
    }

    override fun observeScanLogs(): Flow<List<BarcodeScanLogEntity>> =
        scanLogFlow.map { it.values.sortedByDescending { entry -> entry.lastScannedAtMillis } }

    override suspend fun getScanLogById(id: String): BarcodeScanLogEntity? = scanLogFlow.value[id]

    override suspend fun upsertScanLog(entity: BarcodeScanLogEntity) {
        scanLogFlow.value = scanLogFlow.value + (entity.id to entity)
    }

    override suspend fun deleteScanLogById(id: String) {
        scanLogFlow.value = scanLogFlow.value - id
    }

    override suspend fun clearResolvedUnfoundLogs() {
        scanLogFlow.value = scanLogFlow.value.filterValues { entry -> !( !entry.matched && entry.resolved ) }
    }

    override fun observeTransferOutEntries(): Flow<List<TransferOutEntryEntity>> =
        transferOutFlow.map { it.values.sortedByDescending { entry -> entry.updatedAtMillis } }

    override suspend fun getTransferOutEntryById(id: String): TransferOutEntryEntity? =
        transferOutFlow.value[id]

    override suspend fun upsertTransferOutEntry(entity: TransferOutEntryEntity) {
        transferOutFlow.value = transferOutFlow.value + (entity.id to entity)
    }

    override suspend fun deleteTransferOutEntryById(id: String) {
        transferOutFlow.value = transferOutFlow.value - id
    }

    override suspend fun clearTransferOutEntries() {
        transferOutFlow.value = emptyMap()
    }

    override fun observeTransferOutTransactions(): Flow<List<TransferOutTransactionEntity>> =
        transferOutTxnFlow.map { it.values.sortedByDescending { txn -> txn.createdAtMillis } }

    override suspend fun getTransferOutTransactionById(id: String): TransferOutTransactionEntity? =
        transferOutTxnFlow.value[id]

    override suspend fun upsertTransferOutTransaction(entity: TransferOutTransactionEntity) {
        transferOutTxnFlow.value = transferOutTxnFlow.value + (entity.id to entity)
    }

    override suspend fun deleteTransferOutTransactionById(id: String) {
        transferOutTxnFlow.value = transferOutTxnFlow.value - id
    }

    override fun observeBranches(): Flow<List<BranchEntity>> =
        branchesFlow.map { it.values.sortedBy { b -> b.branchName.lowercase() } }

    override suspend fun getBranchById(id: String): BranchEntity? = branchesFlow.value[id]

    override suspend fun upsertBranch(entity: BranchEntity) {
        branchesFlow.value = branchesFlow.value + (entity.id to entity)
    }

    override suspend fun deleteBranchById(id: String) {
        branchesFlow.value = branchesFlow.value - id
    }

    override fun observeItemAdjustments(): Flow<List<ItemAdjustmentEntity>> =
        adjustmentsFlow.map { it.values.sortedByDescending { a -> a.updatedAtMillis } }

    override suspend fun getItemAdjustmentById(id: String): ItemAdjustmentEntity? = adjustmentsFlow.value[id]

    override suspend fun upsertItemAdjustment(entity: ItemAdjustmentEntity) {
        adjustmentsFlow.value = adjustmentsFlow.value + (entity.id to entity)
    }

    override suspend fun deleteItemAdjustmentById(id: String) {
        adjustmentsFlow.value = adjustmentsFlow.value - id
    }

    override suspend fun clearItemAdjustments() {
        adjustmentsFlow.value = emptyMap()
    }
}
