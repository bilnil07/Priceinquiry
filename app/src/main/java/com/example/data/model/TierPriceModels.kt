package com.example.data.model

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class WorkspaceSettings(
    val id: String = "workspace",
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
    fun labelForLevel(level: Int): String = when (level) {
        1 -> price1Label.ifBlank { "Price 1" }
        2 -> price2Label.ifBlank { "Price 2" }
        3 -> price3Label.ifBlank { "Price 3" }
        else -> "Price $level"
    }

    fun isLevelAllowedForRole(level: Int, role: StaffRole): Boolean {
        if (role != StaffRole.CASHIER) return true
        val allowed = cashierAllowedLevels.ifEmpty { listOf("1") }
        return allowed.contains(level.toString())
    }
}

data class StaffMember(
    val id: String = "",
    val userId: String = "local_store",
    val username: String = "",
    val displayName: String = "",
    val role: String = StaffRole.CASHIER.name,
    val pinHash: String = "",
    val active: Boolean = true,
    val sourceSheet: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    val staffRole: StaffRole
        get() = StaffRole.fromRaw(role)

    val hasPinConfigured: Boolean
        get() = pinHash.isNotBlank()

    val effectiveUsername: String
        get() = username.trim().lowercase().ifBlank {
            displayName.trim().lowercase().replace(Regex("[^a-z0-9._-]"), "")
        }
}

data class ProductItem(
    val id: String = "",
    val userId: String = "local_store",
    val sku: String = "",
    val barcode: String = "",
    val name: String = "",
    val category: String = "",
    val unit: String = "pc",
    val price1: Double = 0.0,
    val price2: Double = 0.0,
    val price3: Double = 0.0,
    val stockQty: Long = 0L,
    val netCost: Double? = null,
    val motherCodes: List<String> = emptyList(),
    val notes: String? = null,
    val sourceSheet: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun priceForLevel(level: Int): Double = when (level) {
        1 -> price1
        2 -> price2
        3 -> price3
        else -> price1
    }
}

data class DriveSheetConfig(
    val id: String = "",
    val userId: String = "local_store",
    val fileId: String = "",
    val fileName: String = "",
    val mimeType: String = "",
    val sheetName: String = "Sheet1",
    val sourceType: String = "GOOGLE_SHEETS",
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
    val lastRowCount: Long = 0L,
    val lastSyncedAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class AuditLogEntry(
    val id: String = "",
    val userId: String = "local_store",
    val actorName: String = "",
    val actorRole: String = StaffRole.CASHIER.name,
    val action: String = "",
    val summary: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
) {
    val staffRole: StaffRole
        get() = StaffRole.fromRaw(actorRole)
}

data class BarcodeScanLogEntry(
    val id: String = "",
    val scannedCode: String = "",
    val matched: Boolean = false,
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
    val firstScannedAtMillis: Long = System.currentTimeMillis(),
    val lastScannedAtMillis: Long = System.currentTimeMillis(),
) {
    val hasDetailsInput: Boolean
        get() = expectedName.isNotBlank() ||
            expectedCategory.isNotBlank() ||
            expectedPrice1 != null ||
            notes.isNotBlank()
}

data class TransferOutEntry(
    val id: String = "",
    val ndc: String = "",
    val description: String = "",
    val quantity: Long = 1L,
    val cost: Double = 0.0,
    val transferToBranchName: String = "",
    val transferredBy: String = "",
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    val totalCost: Double
        get() = quantity.coerceAtLeast(0L) * cost.coerceAtLeast(0.0)
}

data class BranchEntry(
    val id: String = "",
    val branchName: String = "",
    val address: String = "",
    val contactDetails: String = "",
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class ItemAdjustmentEntry(
    val id: String = "",
    val nbc: String = "",
    val description: String = "",
    val posQty: Long = 0L,
    val actualQty: Long = 0L,
    val branchName: String = "",
    val remarks: String = "",
    val adjustedBy: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    val variance: Long
        get() = actualQty - posQty
}

data class TransferOutTransaction(
    val id: String = "",
    val referenceCode: String = "",
    val branchNamesSummary: String = "",
    val itemCount: Int = 0,
    val totalQuantity: Long = 0L,
    val totalCost: Double = 0.0,
    val items: List<TransferOutEntry> = emptyList(),
    val createdBy: String = "",
    val notes: String = "",
    val syncStatus: String = SYNC_STATUS_PENDING,
    val driveFolderId: String? = null,
    val driveFolderName: String? = null,
    val driveFileId: String? = null,
    val driveFileName: String? = null,
    val syncError: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val syncedAtMillis: Long? = null,
) {
    val isSynced: Boolean
        get() = syncStatus == SYNC_STATUS_SYNCED && !driveFileId.isNullOrBlank()

    companion object {
        const val SYNC_STATUS_SYNCED = "SYNCED"
        const val SYNC_STATUS_PENDING = "PENDING"
        const val SYNC_STATUS_FAILED = "FAILED"
    }
}
