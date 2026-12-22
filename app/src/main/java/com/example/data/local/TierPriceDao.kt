package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class ProductSkuIdTuple(
    val id: String,
    val sku: String,
)

@Dao
interface TierPriceDao {
    // Workspace Settings
    @Query("SELECT * FROM workspace_settings WHERE id = 'workspace' LIMIT 1")
    fun observeSettings(): Flow<WorkspaceSettingsEntity?>

    @Query("SELECT * FROM workspace_settings WHERE id = 'workspace' LIMIT 1")
    suspend fun getSettingsOnce(): WorkspaceSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(entity: WorkspaceSettingsEntity)

    // Staff Members
    @Query("SELECT * FROM staff_members")
    fun observeStaff(): Flow<List<StaffMemberEntity>>

    @Query("SELECT COUNT(*) FROM staff_members")
    suspend fun getStaffCount(): Int

    @Query("SELECT * FROM staff_members WHERE id = :id LIMIT 1")
    suspend fun getStaffById(id: String): StaffMemberEntity?

    @Query("SELECT * FROM staff_members")
    suspend fun getAllStaffOnce(): List<StaffMemberEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStaff(entity: StaffMemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStaffList(entities: List<StaffMemberEntity>)

    @Query("DELETE FROM staff_members WHERE id = :id")
    suspend fun deleteStaffById(id: String)

    // Products
    @Query("SELECT * FROM products ORDER BY name COLLATE NOCASE ASC")
    fun observeProducts(): Flow<List<ProductItemEntity>>

    @Query("SELECT id, sku FROM products")
    suspend fun getAllProductSkuIds(): List<ProductSkuIdTuple>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: String): ProductItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(entity: ProductItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(entities: List<ProductItemEntity>)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteProductById(id: String)

    // Drive / Google Sheet Connections
    @Query("SELECT * FROM drive_configs ORDER BY updatedAtMillis DESC")
    fun observeDriveConfigs(): Flow<List<DriveSheetConfigEntity>>

    @Query("SELECT * FROM drive_configs WHERE id = :id LIMIT 1")
    suspend fun getDriveConfigById(id: String): DriveSheetConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDriveConfig(entity: DriveSheetConfigEntity)

    @Query("DELETE FROM drive_configs WHERE id = :id")
    suspend fun deleteDriveConfigById(id: String)

    // Audit Logs
    @Query("SELECT * FROM audit_logs ORDER BY createdAtMillis DESC LIMIT 50")
    fun observeRecentAuditLogs(): Flow<List<AuditLogEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(entity: AuditLogEntryEntity)

    @Query(
        "DELETE FROM audit_logs WHERE id NOT IN " +
            "(SELECT id FROM audit_logs ORDER BY createdAtMillis DESC LIMIT :keepCount)"
    )
    suspend fun trimOldAuditLogs(keepCount: Int = 200)

    // Barcode Scan Logs
    @Query("SELECT * FROM barcode_scan_logs ORDER BY lastScannedAtMillis DESC")
    fun observeScanLogs(): Flow<List<BarcodeScanLogEntity>>

    @Query("SELECT * FROM barcode_scan_logs WHERE id = :id LIMIT 1")
    suspend fun getScanLogById(id: String): BarcodeScanLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScanLog(entity: BarcodeScanLogEntity)

    @Query("DELETE FROM barcode_scan_logs WHERE id = :id")
    suspend fun deleteScanLogById(id: String)

    @Query("DELETE FROM barcode_scan_logs WHERE matched = 0 AND resolved = 1")
    suspend fun clearResolvedUnfoundLogs()

    // Transfer Out Stocks
    @Query("SELECT * FROM transfer_out_entries ORDER BY updatedAtMillis DESC")
    fun observeTransferOutEntries(): Flow<List<TransferOutEntryEntity>>

    @Query("SELECT * FROM transfer_out_entries WHERE id = :id LIMIT 1")
    suspend fun getTransferOutEntryById(id: String): TransferOutEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransferOutEntry(entity: TransferOutEntryEntity)

    @Query("DELETE FROM transfer_out_entries WHERE id = :id")
    suspend fun deleteTransferOutEntryById(id: String)

    @Query("DELETE FROM transfer_out_entries")
    suspend fun clearTransferOutEntries()

    // Saved Transfer Out Transactions (synced to Google Drive location)
    @Query("SELECT * FROM transfer_out_transactions ORDER BY createdAtMillis DESC")
    fun observeTransferOutTransactions(): Flow<List<TransferOutTransactionEntity>>

    @Query("SELECT * FROM transfer_out_transactions WHERE id = :id LIMIT 1")
    suspend fun getTransferOutTransactionById(id: String): TransferOutTransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransferOutTransaction(entity: TransferOutTransactionEntity)

    @Query("DELETE FROM transfer_out_transactions WHERE id = :id")
    suspend fun deleteTransferOutTransactionById(id: String)

    // Branches
    @Query("SELECT * FROM branches ORDER BY branchName COLLATE NOCASE ASC")
    fun observeBranches(): Flow<List<BranchEntity>>

    @Query("SELECT * FROM branches WHERE id = :id LIMIT 1")
    suspend fun getBranchById(id: String): BranchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBranch(entity: BranchEntity)

    @Query("DELETE FROM branches WHERE id = :id")
    suspend fun deleteBranchById(id: String)

    // Item Adjustment Records
    @Query("SELECT * FROM item_adjustments ORDER BY updatedAtMillis DESC")
    fun observeItemAdjustments(): Flow<List<ItemAdjustmentEntity>>

    @Query("SELECT * FROM item_adjustments WHERE id = :id LIMIT 1")
    suspend fun getItemAdjustmentById(id: String): ItemAdjustmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItemAdjustment(entity: ItemAdjustmentEntity)

    @Query("DELETE FROM item_adjustments WHERE id = :id")
    suspend fun deleteItemAdjustmentById(id: String)

    @Query("DELETE FROM item_adjustments")
    suspend fun clearItemAdjustments()

    @Transaction
    suspend fun seedDefaultsIfEmpty(
        defaultSettings: WorkspaceSettingsEntity,
        defaultStaff: List<StaffMemberEntity>,
    ) {
        if (getSettingsOnce() == null) {
            upsertSettings(defaultSettings)
        }
        if (getStaffCount() == 0) {
            upsertStaffList(defaultStaff)
        }
    }
}
