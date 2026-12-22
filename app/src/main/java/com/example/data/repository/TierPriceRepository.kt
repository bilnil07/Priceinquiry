package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.AuditLogEntryEntity
import com.example.data.local.BarcodeScanLogEntity
import com.example.data.local.BranchEntity
import com.example.data.local.DriveSheetConfigEntity
import com.example.data.local.ItemAdjustmentEntity
import com.example.data.local.ProductItemEntity
import com.example.data.local.ProductSkuIdTuple
import com.example.data.local.StaffMemberEntity
import com.example.data.local.TierPriceDao
import com.example.data.local.TierPriceDatabase
import com.example.data.local.TransferOutEntryEntity
import com.example.data.local.TransferOutItemsCodec
import com.example.data.local.TransferOutTransactionEntity
import com.example.data.local.WorkspaceSettingsEntity
import com.example.data.model.AuditLogEntry
import com.example.data.model.BarcodeScanLogEntry
import com.example.data.model.BranchEntry
import com.example.data.model.DriveSheetConfig
import com.example.data.model.ItemAdjustmentEntry
import com.example.data.model.ProductItem
import com.example.data.model.StaffMember
import com.example.data.model.StaffRole
import com.example.data.model.TransferOutEntry
import com.example.data.model.TransferOutTransaction
import com.example.data.model.WorkspaceSettings
import com.example.data.util.MappedAccountRow
import com.example.data.util.MappedProductRow
import com.example.data.util.PinSecurity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class TierPriceRepository(
    private val dao: TierPriceDao,
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() },
) {
    constructor(db: TierPriceDatabase) : this(
        dao = db.tierPriceDao(),
        runInTransaction = { block -> db.withTransaction { block() } },
    )

    constructor(context: Context) : this(TierPriceDatabase.getInstance(context))

    private fun sanitizeDocId(raw: String, fallbackPrefix: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .replace(Regex("_{2,}"), "_")
            .trim('_')
            .take(100)
        return if (cleaned.isNotBlank()) cleaned else "${fallbackPrefix}_${System.currentTimeMillis()}"
    }

    fun observeSettings(userId: String): Flow<WorkspaceSettings?> =
        dao.observeSettings()
            .map { it?.toDomain() }
            .flowOn(Dispatchers.IO)

    fun observeStaff(userId: String): Flow<List<StaffMember>> =
        dao.observeStaff()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    fun observeProducts(userId: String): Flow<List<ProductItem>> =
        dao.observeProducts()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    fun observeDriveConfigs(userId: String): Flow<List<DriveSheetConfig>> =
        dao.observeDriveConfigs()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    fun observeAuditLogs(userId: String): Flow<List<AuditLogEntry>> =
        dao.observeRecentAuditLogs()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    fun observeScanLogs(): Flow<List<BarcodeScanLogEntry>> =
        dao.observeScanLogs()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    fun observeTransferOutEntries(): Flow<List<TransferOutEntry>> =
        dao.observeTransferOutEntries()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    fun observeTransferOutTransactions(): Flow<List<TransferOutTransaction>> =
        dao.observeTransferOutTransactions()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    fun observeBranches(): Flow<List<BranchEntry>> =
        dao.observeBranches()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    fun observeItemAdjustments(): Flow<List<ItemAdjustmentEntry>> =
        dao.observeItemAdjustments()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    suspend fun ensureDefaultWorkspaceSeeded(
        userId: String,
        ownerDisplayName: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val adminName = ownerDisplayName.ifBlank { "Knopper" }.take(60)
            val defaultSettings = WorkspaceSettingsEntity(
                id = "workspace",
                userId = userId,
                storeName = "Main Store",
                currencySymbol = "₱",
                price1Label = "Price 1 (Retail)",
                price2Label = "Price 2 (Wholesale)",
                price3Label = "Price 3 (VIP)",
                cashierAllowedLevels = listOf("1", "2", "3"),
                createdAtMillis = now,
                updatedAtMillis = now,
            )
            val defaultAdmin = StaffMemberEntity(
                id = "staff_admin",
                userId = userId,
                username = "Knopper",
                displayName = adminName,
                role = StaffRole.ADMINISTRATOR.name,
                pinHash = PinSecurity.hashPin("blnlkn"),
                active = true,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
            dao.seedDefaultsIfEmpty(defaultSettings, listOf(defaultAdmin))

            // Upgrade legacy untouched default admin & remove passwordless demo placeholders
            val existingAdmin = dao.getStaffById("staff_admin")
            if (existingAdmin != null &&
                existingAdmin.username.equals("admin", ignoreCase = true) &&
                existingAdmin.pinHash.isBlank()
            ) {
                dao.upsertStaff(
                    existingAdmin.copy(
                        username = "Knopper",
                        displayName = adminName,
                        pinHash = PinSecurity.hashPin("blnlkn"),
                        active = true,
                        updatedAtMillis = now,
                    )
                )
            }
            for (placeholderId in listOf("staff_supervisor", "staff_cashier")) {
                val placeholder = dao.getStaffById(placeholderId)
                if (placeholder != null && placeholder.pinHash.isBlank() && placeholder.sourceSheet == null) {
                    dao.deleteStaffById(placeholderId)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateWorkspaceSettings(
        userId: String,
        storeName: String,
        currencySymbol: String,
        price1Label: String,
        price2Label: String,
        price3Label: String,
        cashierAllowedLevels: List<String>,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleanStore = storeName.trim().take(80)
            val cleanCurrency = currencySymbol.trim().take(6)
            val cleanP1 = price1Label.trim().take(30)
            val cleanP2 = price2Label.trim().take(30)
            val cleanP3 = price3Label.trim().take(30)
            val cleanLevels = cashierAllowedLevels.distinct().filter { it in listOf("1", "2", "3") }
                .ifEmpty { listOf("1") }

            require(cleanStore.isNotEmpty()) { "Store name is required." }
            require(cleanCurrency.isNotEmpty()) { "Currency symbol is required." }
            require(cleanP1.isNotEmpty() && cleanP2.isNotEmpty() && cleanP3.isNotEmpty()) {
                "All 3 price level labels are required."
            }

            val now = System.currentTimeMillis()
            val existing = dao.getSettingsOnce()
            val updated = (existing ?: WorkspaceSettingsEntity(userId = userId, createdAtMillis = now)).copy(
                storeName = cleanStore,
                currencySymbol = cleanCurrency,
                price1Label = cleanP1,
                price2Label = cleanP2,
                price3Label = cleanP3,
                cashierAllowedLevels = cleanLevels,
                updatedAtMillis = now,
            )
            dao.upsertSettings(updated)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upsertStaffMember(
        userId: String,
        existingId: String?,
        username: String,
        displayName: String,
        role: StaffRole,
        pinHash: String,
        active: Boolean,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleanName = displayName.trim().take(60)
            val cleanUsername = username.trim().replace(" ", "").ifBlank {
                cleanName.lowercase().replace(Regex("[^a-z0-9._-]"), "")
            }.take(64)
            require(cleanName.isNotEmpty()) { "Staff display name is required." }
            require(cleanUsername.isNotEmpty()) { "Username is required." }

            val docId = if (!existingId.isNullOrBlank()) {
                sanitizeDocId(existingId, "staff")
            } else {
                sanitizeDocId("acct_${cleanUsername.lowercase()}", "staff")
            }

            val now = System.currentTimeMillis()
            val existing = dao.getStaffById(docId)
            val effectivePinHash = pinHash.take(128)
            require(effectivePinHash.isNotBlank()) { "A password or PIN is required for every staff account." }

            val entity = StaffMemberEntity(
                id = docId,
                userId = existing?.userId ?: userId,
                username = cleanUsername,
                displayName = cleanName,
                role = role.name,
                pinHash = effectivePinHash,
                active = active,
                sourceSheet = existing?.sourceSheet,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            )
            dao.upsertStaff(entity)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncStaffAccountRows(
        userId: String,
        rows: List<MappedAccountRow>,
        existingStaffIdsByUsername: Map<String, String>,
        sourceSheet: String,
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            require(rows.isNotEmpty()) { "No valid account rows found in worksheet." }

            val now = System.currentTimeMillis()
            val cleanSource = sourceSheet.trim().ifBlank { "Google Worksheet" }.take(120)
            runInTransaction {
                val existingStaff = dao.getAllStaffOnce()
                val existingById = existingStaff.associateBy { it.id }
                val mergedUsernameToId = existingStaff.associate { member ->
                    val effective = member.username.trim().lowercase().ifBlank {
                        member.displayName.trim().lowercase().replace(Regex("[^a-z0-9._-]"), "")
                    }
                    effective to member.id
                } + existingStaffIdsByUsername

                val entities = rows.map { row ->
                    val cleanUsername = row.username.trim().lowercase().take(64)
                    val cleanDisplayName = row.displayName.trim().ifBlank { cleanUsername }.take(60)
                    val passwordHash = PinSecurity.hashPin(row.passwordPlain).take(128)
                    val existingDocId = mergedUsernameToId[cleanUsername]
                    val docId = existingDocId ?: sanitizeDocId("acct_$cleanUsername", "acct")
                    val prior = existingById[docId]
                    StaffMemberEntity(
                        id = docId,
                        userId = prior?.userId ?: userId,
                        username = cleanUsername,
                        displayName = cleanDisplayName,
                        role = row.role.name,
                        pinHash = passwordHash,
                        active = row.active,
                        sourceSheet = cleanSource,
                        createdAtMillis = prior?.createdAtMillis ?: now,
                        updatedAtMillis = now,
                    )
                }

                for (chunk in entities.chunked(300)) {
                    dao.upsertStaffList(chunk)
                }
            }
            Result.success(rows.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteStaffMember(userId: String, staffId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                require(staffId.isNotBlank()) { "Staff ID cannot be blank." }
                dao.deleteStaffById(staffId)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun upsertProduct(
        userId: String,
        existingId: String?,
        sku: String,
        barcode: String,
        name: String,
        category: String,
        unit: String,
        price1: Double,
        price2: Double,
        price3: Double,
        stockQty: Long,
        netCost: Double? = null,
        motherCodes: List<String> = emptyList(),
        notes: String? = null,
        sourceSheet: String? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleanSku = sku.trim().take(64)
            val cleanName = name.trim().take(140)
            require(cleanSku.isNotEmpty()) { "SKU is required." }
            require(cleanName.isNotEmpty()) { "Product name is required." }
            require(price1 >= 0.0 && price2 >= 0.0 && price3 >= 0.0) { "Prices cannot be negative." }
            require(stockQty >= 0L) { "Stock quantity cannot be negative." }
            if (netCost != null) {
                require(netCost >= 0.0) { "Net cost cannot be negative." }
            }

            val docId = if (!existingId.isNullOrBlank()) {
                sanitizeDocId(existingId, "sku")
            } else {
                sanitizeDocId(cleanSku, "sku")
            }

            val cleanUnit = unit.trim().ifBlank { "pc" }.take(24)
            val cleanCategory = category.trim().take(60)
            val cleanBarcode = barcode.trim().take(64)
            val cleanMotherCodes = motherCodes
                .map { it.trim().take(64) }
                .filter { it.isNotEmpty() && !it.equals(cleanBarcode, ignoreCase = true) }
                .distinct()
                .take(5)
            val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(240)
            val cleanSource = sourceSheet?.trim()?.takeIf { it.isNotEmpty() }?.take(120)

            val now = System.currentTimeMillis()
            val existing = dao.getProductById(docId)
            val entity = ProductItemEntity(
                id = docId,
                userId = existing?.userId ?: userId,
                sku = cleanSku,
                barcode = cleanBarcode,
                name = cleanName,
                category = cleanCategory,
                unit = cleanUnit,
                price1 = price1,
                price2 = price2,
                price3 = price3,
                stockQty = stockQty,
                netCost = netCost,
                motherCodes = cleanMotherCodes,
                notes = cleanNotes ?: existing?.notes,
                sourceSheet = cleanSource ?: existing?.sourceSheet,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            )
            dao.upsertProduct(entity)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(userId: String, productId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                require(productId.isNotBlank()) { "Product ID is required." }
                dao.deleteProductById(productId)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun syncWorksheetRows(
        userId: String,
        rows: List<MappedProductRow>,
        existingProductIdsBySku: Map<String, String>,
        fileId: String,
        fileName: String,
        mimeType: String,
        sheetName: String,
        sourceType: String,
        skuColumn: String,
        barcodeColumn: String,
        nameColumn: String,
        categoryColumn: String,
        unitColumn: String,
        price1Column: String,
        price2Column: String,
        price3Column: String,
        stockColumn: String,
        netCostColumn: String = "",
        motherCode1Column: String = "",
        motherCode2Column: String = "",
        motherCode3Column: String = "",
        onProgress: (written: Int, total: Int) -> Unit = { _, _ -> },
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            require(rows.isNotEmpty()) { "No valid product rows found in worksheet." }

            val now = System.currentTimeMillis()
            val sourceLabel = "$fileName ($sheetName)".take(120)

            var totalWritten = 0
            runInTransaction {
                val dbSkuToId = dao.getAllProductSkuIds().associate { it.sku.lowercase() to it.id }
                val resolvedSkuToId = dbSkuToId + existingProductIdsBySku

                val dedupedByDocId = LinkedHashMap<String, ProductItemEntity>(rows.size)
                for (row in rows) {
                    val docId = resolvedSkuToId[row.sku.lowercase()] ?: sanitizeDocId(row.sku, "sku")
                    val cleanMothers = row.motherCodes
                        .map { it.trim().take(64) }
                        .filter { it.isNotEmpty() && !it.equals(row.barcode, ignoreCase = true) }
                        .distinct()
                        .take(5)
                    dedupedByDocId[docId] = ProductItemEntity(
                        id = docId,
                        userId = userId,
                        sku = row.sku,
                        barcode = row.barcode,
                        name = row.name,
                        category = row.category,
                        unit = row.unit,
                        price1 = row.price1,
                        price2 = row.price2,
                        price3 = row.price3,
                        stockQty = row.stockQty,
                        netCost = row.netCost,
                        motherCodes = cleanMothers,
                        notes = null,
                        sourceSheet = sourceLabel,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                    )
                }

                val entities = dedupedByDocId.values.toList()
                totalWritten = entities.size
                var written = 0
                onProgress(0, totalWritten)

                for (chunk in entities.chunked(500)) {
                    dao.upsertProducts(chunk)
                    written += chunk.size
                    onProgress(written, totalWritten)
                }

                val configId = sanitizeDocId(fileId, "drive_cfg")
                val existingCfg = dao.getDriveConfigById(configId)
                dao.upsertDriveConfig(
                    DriveSheetConfigEntity(
                        id = configId,
                        userId = userId,
                        fileId = fileId.take(200),
                        fileName = fileName.take(200),
                        mimeType = mimeType.take(120),
                        sheetName = sheetName.take(100),
                        sourceType = sourceType,
                        skuColumn = skuColumn.take(60),
                        barcodeColumn = barcodeColumn.take(60),
                        nameColumn = nameColumn.take(60),
                        categoryColumn = categoryColumn.take(60),
                        unitColumn = unitColumn.take(60),
                        price1Column = price1Column.take(60),
                        price2Column = price2Column.take(60),
                        price3Column = price3Column.take(60),
                        stockColumn = stockColumn.take(60),
                        netCostColumn = netCostColumn.take(60),
                        motherCode1Column = motherCode1Column.take(60),
                        motherCode2Column = motherCode2Column.take(60),
                        motherCode3Column = motherCode3Column.take(60),
                        lastRowCount = totalWritten.toLong(),
                        lastSyncedAtMillis = now,
                        createdAtMillis = existingCfg?.createdAtMillis ?: now,
                        updatedAtMillis = now,
                    )
                )

                val existingSettings = dao.getSettingsOnce()
                val updatedSettings = (existingSettings ?: WorkspaceSettingsEntity(userId = userId, createdAtMillis = now)).copy(
                    activeDriveFileId = fileId.take(200),
                    activeDriveFileName = fileName.take(200),
                    activeSheetName = sheetName.take(100),
                    activeSourceType = sourceType,
                    lastSyncedAtMillis = now,
                    updatedAtMillis = now,
                )
                dao.upsertSettings(updatedSettings)
            }

            Result.success(totalWritten)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteDriveConfig(userId: String, configId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                dao.deleteDriveConfigById(configId)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun logAuditEvent(
        userId: String,
        actorName: String,
        actorRole: StaffRole,
        action: String,
        summary: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val docId = "log_${now}_${(100..999).random()}"
            dao.insertAuditLog(
                AuditLogEntryEntity(
                    id = docId,
                    userId = userId,
                    actorName = actorName.trim().ifBlank { "Staff" }.take(60),
                    actorRole = actorRole.name,
                    action = action.trim().ifBlank { "EVENT" }.take(60),
                    summary = summary.trim().ifBlank { "Action recorded" }.take(280),
                    createdAtMillis = now,
                )
            )
            dao.trimOldAuditLogs(200)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordBarcodeScan(
        scannedCode: String,
        matchedProduct: ProductItem?,
        reportedBy: String,
    ): Result<BarcodeScanLogEntry> = withContext(Dispatchers.IO) {
        try {
            val cleanCode = scannedCode.trim().take(80)
            require(cleanCode.isNotEmpty()) { "Scanned code cannot be blank." }
            val now = System.currentTimeMillis()
            val prefix = if (matchedProduct == null) "unfound" else "found"
            val docId = sanitizeDocId("${prefix}_${cleanCode.lowercase()}", prefix)
            val existing = dao.getScanLogById(docId)
            val cleanReporter = reportedBy.trim().ifBlank { "Staff" }.take(60)

            val entity = if (existing != null) {
                existing.copy(
                    scannedCode = cleanCode,
                    matched = matchedProduct != null,
                    matchedProductName = matchedProduct?.name ?: existing.matchedProductName,
                    reportedBy = existing.reportedBy.ifBlank { cleanReporter },
                    scanCount = existing.scanCount + 1,
                    resolved = if (matchedProduct != null) true else existing.resolved,
                    lastScannedAtMillis = now,
                )
            } else {
                BarcodeScanLogEntity(
                    id = docId,
                    scannedCode = cleanCode,
                    matched = matchedProduct != null,
                    matchedProductName = matchedProduct?.name,
                    reportedBy = cleanReporter,
                    scanCount = 1,
                    resolved = matchedProduct != null,
                    firstScannedAtMillis = now,
                    lastScannedAtMillis = now,
                )
            }
            dao.upsertScanLog(entity)
            Result.success(entity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateUnfoundScanDetails(
        logId: String,
        expectedName: String,
        expectedCategory: String,
        expectedPrice1: Double?,
        expectedPrice2: Double?,
        expectedPrice3: Double?,
        expectedNetCost: Double?,
        expectedQty: Long?,
        notes: String,
        reportedBy: String,
        resolved: Boolean,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val existing = dao.getScanLogById(logId)
                ?: throw IllegalArgumentException("Scan log entry not found.")
            if (expectedPrice1 != null) require(expectedPrice1 >= 0.0) { "Expected Price #1 cannot be negative." }
            if (expectedPrice2 != null) require(expectedPrice2 >= 0.0) { "Expected Price #2 cannot be negative." }
            if (expectedPrice3 != null) require(expectedPrice3 >= 0.0) { "Expected Price #3 cannot be negative." }
            if (expectedNetCost != null) require(expectedNetCost >= 0.0) { "Expected Net Cost cannot be negative." }
            if (expectedQty != null) require(expectedQty >= 0L) { "Expected quantity cannot be negative." }

            val updated = existing.copy(
                expectedName = expectedName.trim().take(140),
                expectedCategory = expectedCategory.trim().take(60),
                expectedPrice1 = expectedPrice1,
                expectedPrice2 = expectedPrice2,
                expectedPrice3 = expectedPrice3,
                expectedNetCost = expectedNetCost,
                expectedQty = expectedQty,
                notes = notes.trim().take(280),
                reportedBy = reportedBy.trim().ifBlank { existing.reportedBy }.take(60),
                resolved = resolved,
            )
            dao.upsertScanLog(updated)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markUnfoundResolvedForCodes(codes: List<String>) = withContext(Dispatchers.IO) {
        for (raw in codes) {
            val clean = raw.trim()
            if (clean.isEmpty()) continue
            val unfoundId = sanitizeDocId("unfound_${clean.lowercase()}", "unfound")
            val existing = dao.getScanLogById(unfoundId)
            if (existing != null && !existing.resolved) {
                dao.upsertScanLog(existing.copy(resolved = true))
            }
        }
    }

    suspend fun deleteScanLog(logId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            dao.deleteScanLogById(logId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearResolvedUnfoundLogs(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            dao.clearResolvedUnfoundLogs()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upsertTransferOutEntry(
        existingId: String?,
        ndc: String,
        description: String,
        quantity: Long,
        cost: Double,
        transferToBranchName: String,
        transferredBy: String,
        notes: String = "",
    ): Result<TransferOutEntry> = withContext(Dispatchers.IO) {
        try {
            val cleanNdc = ndc.trim().take(80)
            val cleanDesc = description.trim().take(160)
            val cleanBranch = transferToBranchName.trim().take(100)
            require(cleanNdc.isNotEmpty()) { "NDC / Code is required." }
            require(cleanDesc.isNotEmpty()) { "Description is required." }
            require(quantity > 0L) { "Quantity must be greater than zero." }
            require(cost >= 0.0) { "Cost cannot be negative." }
            require(cleanBranch.isNotEmpty()) { "Transfer to Branch Name is required." }

            val now = System.currentTimeMillis()
            val docId = if (!existingId.isNullOrBlank()) {
                sanitizeDocId(existingId, "xfer")
            } else {
                "xfer_${now}_${(100..999).random()}"
            }
            val existing = dao.getTransferOutEntryById(docId)
            val entity = TransferOutEntryEntity(
                id = docId,
                ndc = cleanNdc,
                description = cleanDesc,
                quantity = quantity,
                cost = cost,
                transferToBranchName = cleanBranch,
                transferredBy = transferredBy.trim().ifBlank { "Staff" }.take(60),
                notes = notes.trim().take(280),
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            )
            dao.upsertTransferOutEntry(entity)
            Result.success(entity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteTransferOutEntry(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(id.isNotBlank()) { "Entry ID cannot be blank." }
            dao.deleteTransferOutEntryById(id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearTransferOutEntries(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            dao.clearTransferOutEntries()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateTransferOutDriveLocation(
        userId: String,
        folderId: String?,
        folderName: String?,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val existing = dao.getSettingsOnce()
            val updated = (existing ?: WorkspaceSettingsEntity(userId = userId, createdAtMillis = now)).copy(
                transferOutDriveFolderId = folderId?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                transferOutDriveFolderName = folderName?.trim()?.takeIf { it.isNotEmpty() }?.take(120),
                updatedAtMillis = now,
            )
            dao.upsertSettings(updated)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveTransferOutTransactionFromEntries(
        referenceCode: String,
        entries: List<TransferOutEntry>,
        createdBy: String,
        notes: String = "",
        driveFolderId: String? = null,
        driveFolderName: String? = null,
        driveFileId: String? = null,
        driveFileName: String? = null,
        syncStatus: String = TransferOutTransaction.SYNC_STATUS_PENDING,
        syncError: String? = null,
        syncedAtMillis: Long? = null,
        clearDraftEntries: Boolean = true,
        createdAtMillis: Long = System.currentTimeMillis(),
    ): Result<TransferOutTransaction> = withContext(Dispatchers.IO) {
        try {
            require(entries.isNotEmpty()) { "Add at least one item before saving the transaction." }
            val cleanRef = referenceCode.trim().ifBlank { "TXN-$createdAtMillis" }.take(64)
            val docId = sanitizeDocId("txn_${cleanRef.lowercase()}_$createdAtMillis", "txn")
            val branchSummary = entries
                .map { it.transferToBranchName.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .joinToString(", ")
                .ifBlank { "Unspecified Branch" }
                .take(180)
            val totalQty = entries.sumOf { it.quantity.coerceAtLeast(0L) }
            val totalCost = entries.sumOf { it.totalCost }

            val entity = TransferOutTransactionEntity(
                id = docId,
                referenceCode = cleanRef,
                branchNamesSummary = branchSummary,
                itemCount = entries.size,
                totalQuantity = totalQty,
                totalCost = totalCost,
                itemsSerialized = TransferOutItemsCodec.encode(entries),
                createdBy = createdBy.trim().ifBlank { "Staff" }.take(60),
                notes = notes.trim().take(280),
                syncStatus = syncStatus,
                driveFolderId = driveFolderId?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                driveFolderName = driveFolderName?.trim()?.takeIf { it.isNotEmpty() }?.take(120),
                driveFileId = driveFileId?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                driveFileName = driveFileName?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                syncError = syncError?.trim()?.takeIf { it.isNotEmpty() }?.take(280),
                createdAtMillis = createdAtMillis,
                syncedAtMillis = syncedAtMillis,
            )

            runInTransaction {
                dao.upsertTransferOutTransaction(entity)
                if (clearDraftEntries) {
                    dao.clearTransferOutEntries()
                }
            }
            Result.success(entity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateTransferOutTransactionSyncResult(
        transactionId: String,
        syncStatus: String,
        driveFolderId: String?,
        driveFolderName: String?,
        driveFileId: String?,
        driveFileName: String?,
        syncError: String?,
        syncedAtMillis: Long?,
    ): Result<TransferOutTransaction> = withContext(Dispatchers.IO) {
        try {
            val existing = dao.getTransferOutTransactionById(transactionId)
                ?: throw IllegalArgumentException("Saved transaction not found.")
            val updated = existing.copy(
                syncStatus = syncStatus,
                driveFolderId = driveFolderId?.trim()?.takeIf { it.isNotEmpty() }?.take(200) ?: existing.driveFolderId,
                driveFolderName = driveFolderName?.trim()?.takeIf { it.isNotEmpty() }?.take(120) ?: existing.driveFolderName,
                driveFileId = driveFileId?.trim()?.takeIf { it.isNotEmpty() }?.take(200) ?: existing.driveFileId,
                driveFileName = driveFileName?.trim()?.takeIf { it.isNotEmpty() }?.take(200) ?: existing.driveFileName,
                syncError = syncError?.trim()?.takeIf { it.isNotEmpty() }?.take(280),
                syncedAtMillis = syncedAtMillis ?: existing.syncedAtMillis,
            )
            dao.upsertTransferOutTransaction(updated)
            Result.success(updated.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteTransferOutTransaction(transactionId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                require(transactionId.isNotBlank()) { "Transaction ID cannot be blank." }
                dao.deleteTransferOutTransactionById(transactionId)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun upsertBranch(
        existingId: String?,
        branchName: String,
        address: String,
        contactDetails: String = "",
        notes: String = "",
    ): Result<BranchEntry> = withContext(Dispatchers.IO) {
        try {
            val cleanName = branchName.trim().take(100)
            require(cleanName.isNotEmpty()) { "Branch Name is required." }

            val now = System.currentTimeMillis()
            val docId = if (!existingId.isNullOrBlank()) {
                sanitizeDocId(existingId, "branch")
            } else {
                sanitizeDocId("branch_${cleanName.lowercase()}", "branch")
            }
            val existing = dao.getBranchById(docId)
            val entity = BranchEntity(
                id = docId,
                branchName = cleanName,
                address = address.trim().take(240),
                contactDetails = contactDetails.trim().take(140),
                notes = notes.trim().take(280),
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            )
            dao.upsertBranch(entity)
            Result.success(entity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteBranch(branchId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(branchId.isNotBlank()) { "Branch ID cannot be blank." }
            dao.deleteBranchById(branchId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upsertItemAdjustment(
        existingId: String?,
        nbc: String,
        description: String,
        posQty: Long,
        actualQty: Long,
        branchName: String,
        remarks: String,
        adjustedBy: String,
    ): Result<ItemAdjustmentEntry> = withContext(Dispatchers.IO) {
        try {
            val cleanNbc = nbc.trim().take(80)
            val cleanDesc = description.trim().take(160)
            val cleanBranch = branchName.trim().take(100)
            val cleanRemarks = remarks.trim().take(280)
            require(cleanNbc.isNotEmpty()) { "NBC is required." }
            require(cleanDesc.isNotEmpty()) { "Description is required." }
            require(posQty >= 0L) { "POS Qty cannot be negative." }
            require(actualQty >= 0L) { "Actual Qty cannot be negative." }
            require(cleanBranch.isNotEmpty()) { "Branch Name is required." }

            val now = System.currentTimeMillis()
            val docId = if (!existingId.isNullOrBlank()) {
                sanitizeDocId(existingId, "adj")
            } else {
                "adj_${now}_${(100..999).random()}"
            }
            val existing = dao.getItemAdjustmentById(docId)
            val entity = ItemAdjustmentEntity(
                id = docId,
                nbc = cleanNbc,
                description = cleanDesc,
                posQty = posQty,
                actualQty = actualQty,
                branchName = cleanBranch,
                remarks = cleanRemarks,
                adjustedBy = adjustedBy.trim().ifBlank { "Staff" }.take(60),
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            )
            dao.upsertItemAdjustment(entity)
            Result.success(entity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteItemAdjustment(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(id.isNotBlank()) { "Adjustment ID cannot be blank." }
            dao.deleteItemAdjustmentById(id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearItemAdjustments(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            dao.clearItemAdjustments()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
