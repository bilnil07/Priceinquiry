package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.AuditLogEntry
import com.example.data.model.DriveSheetConfig
import com.example.data.model.ProductItem
import com.example.data.model.StaffMember
import com.example.data.model.WorkspaceSettings

@Entity(tableName = "workspace_settings")
data class WorkspaceSettingsEntity(
    @PrimaryKey val id: String = "workspace",
    val userId: String = "local_store",
    val storeName: String = "Main Store",
    val currencySymbol: String = "₱",
    val price1Label: String = "Price 1 (Retail)",
    val price2Label: String = "Price 2 (Wholesale)",
    val price3Label: String = "Price 3 (VIP)",
    val cashierAllowedLevels: List<String> = listOf("1", "2", "3"),
    val activeDriveFileId: String? = null,
    val activeDriveFileName: String? = null,
    val activeSheetName: String? = null,
    val activeSourceType: String? = null,
    val lastSyncedAtMillis: Long? = null,
    val transferOutDriveFolderId: String? = null,
    val transferOutDriveFolderName: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toDomain() = WorkspaceSettings(
        id = id,
        userId = userId,
        storeName = storeName,
        currencySymbol = currencySymbol,
        price1Label = price1Label,
        price2Label = price2Label,
        price3Label = price3Label,
        cashierAllowedLevels = cashierAllowedLevels,
        activeDriveFileId = activeDriveFileId,
        activeDriveFileName = activeDriveFileName,
        activeSheetName = activeSheetName,
        activeSourceType = activeSourceType,
        lastSyncedAtMillis = lastSyncedAtMillis,
        transferOutDriveFolderId = transferOutDriveFolderId,
        transferOutDriveFolderName = transferOutDriveFolderName,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(
    tableName = "staff_members",
    indices = [Index(value = ["username"])],
)
data class StaffMemberEntity(
    @PrimaryKey val id: String,
    val userId: String = "local_store",
    val username: String,
    val displayName: String,
    val role: String,
    val pinHash: String,
    val active: Boolean,
    val sourceSheet: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toDomain() = StaffMember(
        id = id,
        userId = userId,
        username = username,
        displayName = displayName,
        role = role,
        pinHash = pinHash,
        active = active,
        sourceSheet = sourceSheet,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["sku"]),
        Index(value = ["barcode"]),
        Index(value = ["category"]),
        Index(value = ["name"]),
    ],
)
data class ProductItemEntity(
    @PrimaryKey val id: String,
    val userId: String = "local_store",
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
    val notes: String? = null,
    val sourceSheet: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toDomain() = ProductItem(
        id = id,
        userId = userId,
        sku = sku,
        barcode = barcode,
        name = name,
        category = category,
        unit = unit,
        price1 = price1,
        price2 = price2,
        price3 = price3,
        stockQty = stockQty,
        netCost = netCost,
        motherCodes = motherCodes,
        notes = notes,
        sourceSheet = sourceSheet,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(tableName = "drive_configs")
data class DriveSheetConfigEntity(
    @PrimaryKey val id: String,
    val userId: String = "local_store",
    val fileId: String,
    val fileName: String,
    val mimeType: String,
    val sheetName: String,
    val sourceType: String,
    val skuColumn: String,
    val barcodeColumn: String,
    val nameColumn: String,
    val categoryColumn: String,
    val unitColumn: String,
    val price1Column: String,
    val price2Column: String,
    val price3Column: String,
    val stockColumn: String,
    val netCostColumn: String,
    val motherCode1Column: String,
    val motherCode2Column: String,
    val motherCode3Column: String,
    val lastRowCount: Long,
    val lastSyncedAtMillis: Long? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toDomain() = DriveSheetConfig(
        id = id,
        userId = userId,
        fileId = fileId,
        fileName = fileName,
        mimeType = mimeType,
        sheetName = sheetName,
        sourceType = sourceType,
        skuColumn = skuColumn,
        barcodeColumn = barcodeColumn,
        nameColumn = nameColumn,
        categoryColumn = categoryColumn,
        unitColumn = unitColumn,
        price1Column = price1Column,
        price2Column = price2Column,
        price3Column = price3Column,
        stockColumn = stockColumn,
        netCostColumn = netCostColumn,
        motherCode1Column = motherCode1Column,
        motherCode2Column = motherCode2Column,
        motherCode3Column = motherCode3Column,
        lastRowCount = lastRowCount,
        lastSyncedAtMillis = lastSyncedAtMillis,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["createdAtMillis"])],
)
data class AuditLogEntryEntity(
    @PrimaryKey val id: String,
    val userId: String = "local_store",
    val actorName: String,
    val actorRole: String,
    val action: String,
    val summary: String,
    val createdAtMillis: Long,
) {
    fun toDomain() = AuditLogEntry(
        id = id,
        userId = userId,
        actorName = actorName,
        actorRole = actorRole,
        action = action,
        summary = summary,
        createdAtMillis = createdAtMillis,
    )
}

@Entity(
    tableName = "barcode_scan_logs",
    indices = [
        Index(value = ["matched"]),
        Index(value = ["lastScannedAtMillis"]),
    ],
)
data class BarcodeScanLogEntity(
    @PrimaryKey val id: String,
    val scannedCode: String,
    val matched: Boolean,
    val matchedProductName: String? = null,
    val expectedName: String = "",
    val expectedCategory: String = "",
    val expectedPrice1: Double? = null,
    val expectedPrice2: Double? = null,
    val expectedPrice3: Double? = null,
    val expectedNetCost: Double? = null,
    val expectedQty: Long? = null,
    val notes: String = "",
    val reportedBy: String = "",
    val scanCount: Int = 1,
    val resolved: Boolean = false,
    val firstScannedAtMillis: Long,
    val lastScannedAtMillis: Long,
) {
    fun toDomain() = com.example.data.model.BarcodeScanLogEntry(
        id = id,
        scannedCode = scannedCode,
        matched = matched,
        matchedProductName = matchedProductName,
        expectedName = expectedName,
        expectedCategory = expectedCategory,
        expectedPrice1 = expectedPrice1,
        expectedPrice2 = expectedPrice2,
        expectedPrice3 = expectedPrice3,
        expectedNetCost = expectedNetCost,
        expectedQty = expectedQty,
        notes = notes,
        reportedBy = reportedBy,
        scanCount = scanCount,
        resolved = resolved,
        firstScannedAtMillis = firstScannedAtMillis,
        lastScannedAtMillis = lastScannedAtMillis,
    )
}

@Entity(
    tableName = "transfer_out_entries",
    indices = [
        Index(value = ["transferToBranchName"]),
        Index(value = ["updatedAtMillis"]),
    ],
)
data class TransferOutEntryEntity(
    @PrimaryKey val id: String,
    val ndc: String,
    val description: String,
    val quantity: Long,
    val cost: Double,
    val transferToBranchName: String,
    val transferredBy: String = "",
    val notes: String = "",
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toDomain() = com.example.data.model.TransferOutEntry(
        id = id,
        ndc = ndc,
        description = description,
        quantity = quantity,
        cost = cost,
        transferToBranchName = transferToBranchName,
        transferredBy = transferredBy,
        notes = notes,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(
    tableName = "branches",
    indices = [
        Index(value = ["branchName"]),
    ],
)
data class BranchEntity(
    @PrimaryKey val id: String,
    val branchName: String,
    val address: String = "",
    val contactDetails: String = "",
    val notes: String = "",
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toDomain() = com.example.data.model.BranchEntry(
        id = id,
        branchName = branchName,
        address = address,
        contactDetails = contactDetails,
        notes = notes,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(
    tableName = "item_adjustments",
    indices = [
        Index(value = ["branchName"]),
        Index(value = ["updatedAtMillis"]),
    ],
)
data class ItemAdjustmentEntity(
    @PrimaryKey val id: String,
    val nbc: String,
    val description: String,
    val posQty: Long,
    val actualQty: Long,
    val branchName: String,
    val remarks: String = "",
    val adjustedBy: String = "",
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toDomain() = com.example.data.model.ItemAdjustmentEntry(
        id = id,
        nbc = nbc,
        description = description,
        posQty = posQty,
        actualQty = actualQty,
        branchName = branchName,
        remarks = remarks,
        adjustedBy = adjustedBy,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

@Entity(
    tableName = "transfer_out_transactions",
    indices = [
        Index(value = ["createdAtMillis"]),
        Index(value = ["syncStatus"]),
    ],
)
data class TransferOutTransactionEntity(
    @PrimaryKey val id: String,
    val referenceCode: String,
    val branchNamesSummary: String,
    val itemCount: Int,
    val totalQuantity: Long,
    val totalCost: Double,
    val itemsSerialized: String,
    val createdBy: String = "",
    val notes: String = "",
    val syncStatus: String = "PENDING",
    val driveFolderId: String? = null,
    val driveFolderName: String? = null,
    val driveFileId: String? = null,
    val driveFileName: String? = null,
    val syncError: String? = null,
    val createdAtMillis: Long,
    val syncedAtMillis: Long? = null,
) {
    fun toDomain() = com.example.data.model.TransferOutTransaction(
        id = id,
        referenceCode = referenceCode,
        branchNamesSummary = branchNamesSummary,
        itemCount = itemCount,
        totalQuantity = totalQuantity,
        totalCost = totalCost,
        items = TransferOutItemsCodec.decode(itemsSerialized),
        createdBy = createdBy,
        notes = notes,
        syncStatus = syncStatus,
        driveFolderId = driveFolderId,
        driveFolderName = driveFolderName,
        driveFileId = driveFileId,
        driveFileName = driveFileName,
        syncError = syncError,
        createdAtMillis = createdAtMillis,
        syncedAtMillis = syncedAtMillis,
    )
}

object TransferOutItemsCodec {
    private fun esc(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '|' -> append("\\p")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    private fun unesc(raw: String): String = buildString(raw.length) {
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (raw[i + 1]) {
                    '\\' -> { append('\\'); i += 2; continue }
                    'p' -> { append('|'); i += 2; continue }
                    'n' -> { append('\n'); i += 2; continue }
                    'r' -> { append('\r'); i += 2; continue }
                }
            }
            append(ch)
            i++
        }
    }

    fun encode(items: List<com.example.data.model.TransferOutEntry>): String =
        items.joinToString("\n") { entry ->
            listOf(
                esc(entry.id),
                esc(entry.ndc),
                esc(entry.description),
                entry.quantity.toString(),
                entry.cost.toString(),
                esc(entry.transferToBranchName),
                esc(entry.transferredBy),
                esc(entry.notes),
                entry.createdAtMillis.toString(),
                entry.updatedAtMillis.toString(),
            ).joinToString("|")
        }

    fun decode(serialized: String): List<com.example.data.model.TransferOutEntry> {
        if (serialized.isBlank()) return emptyList()
        return serialized.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split('|')
                if (parts.size < 6) return@mapNotNull null
                com.example.data.model.TransferOutEntry(
                    id = unesc(parts[0]),
                    ndc = unesc(parts[1]),
                    description = unesc(parts[2]),
                    quantity = parts[3].toLongOrNull() ?: 1L,
                    cost = parts[4].toDoubleOrNull() ?: 0.0,
                    transferToBranchName = unesc(parts[5]),
                    transferredBy = parts.getOrNull(6)?.let(::unesc).orEmpty(),
                    notes = parts.getOrNull(7)?.let(::unesc).orEmpty(),
                    createdAtMillis = parts.getOrNull(8)?.toLongOrNull() ?: 0L,
                    updatedAtMillis = parts.getOrNull(9)?.toLongOrNull() ?: 0L,
                )
            }
            .toList()
    }
}
