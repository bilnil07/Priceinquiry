package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        WorkspaceSettingsEntity::class,
        StaffMemberEntity::class,
        ProductItemEntity::class,
        DriveSheetConfigEntity::class,
        AuditLogEntryEntity::class,
        BarcodeScanLogEntity::class,
        TransferOutEntryEntity::class,
        BranchEntity::class,
        ItemAdjustmentEntity::class,
        TransferOutTransactionEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
@TypeConverters(TierPriceTypeConverters::class)
abstract class TierPriceDatabase : RoomDatabase() {
    abstract fun tierPriceDao(): TierPriceDao

    companion object {
        private const val DATABASE_NAME = "tierprice_offline.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE workspace_settings SET currencySymbol = '₱' WHERE currencySymbol = '$'"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `barcode_scan_logs` (
                        `id` TEXT NOT NULL,
                        `scannedCode` TEXT NOT NULL,
                        `matched` INTEGER NOT NULL,
                        `matchedProductName` TEXT,
                        `expectedName` TEXT NOT NULL,
                        `expectedCategory` TEXT NOT NULL,
                        `expectedPrice1` REAL,
                        `expectedPrice2` REAL,
                        `expectedPrice3` REAL,
                        `expectedNetCost` REAL,
                        `expectedQty` INTEGER,
                        `notes` TEXT NOT NULL,
                        `reportedBy` TEXT NOT NULL,
                        `scanCount` INTEGER NOT NULL,
                        `resolved` INTEGER NOT NULL,
                        `firstScannedAtMillis` INTEGER NOT NULL,
                        `lastScannedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_barcode_scan_logs_matched` ON `barcode_scan_logs` (`matched`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_barcode_scan_logs_lastScannedAtMillis` ON `barcode_scan_logs` (`lastScannedAtMillis`)"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transfer_out_entries` (
                        `id` TEXT NOT NULL,
                        `ndc` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `quantity` INTEGER NOT NULL,
                        `cost` REAL NOT NULL,
                        `transferToBranchName` TEXT NOT NULL,
                        `transferredBy` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_out_entries_transferToBranchName` ON `transfer_out_entries` (`transferToBranchName`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_out_entries_updatedAtMillis` ON `transfer_out_entries` (`updatedAtMillis`)"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `branches` (
                        `id` TEXT NOT NULL,
                        `branchName` TEXT NOT NULL,
                        `address` TEXT NOT NULL,
                        `contactDetails` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_branches_branchName` ON `branches` (`branchName`)"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `item_adjustments` (
                        `id` TEXT NOT NULL,
                        `nbc` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `posQty` INTEGER NOT NULL,
                        `actualQty` INTEGER NOT NULL,
                        `branchName` TEXT NOT NULL,
                        `remarks` TEXT NOT NULL,
                        `adjustedBy` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_item_adjustments_branchName` ON `item_adjustments` (`branchName`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_item_adjustments_updatedAtMillis` ON `item_adjustments` (`updatedAtMillis`)"
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `workspace_settings` ADD COLUMN `transferOutDriveFolderId` TEXT"
                )
                db.execSQL(
                    "ALTER TABLE `workspace_settings` ADD COLUMN `transferOutDriveFolderName` TEXT"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transfer_out_transactions` (
                        `id` TEXT NOT NULL,
                        `referenceCode` TEXT NOT NULL,
                        `branchNamesSummary` TEXT NOT NULL,
                        `itemCount` INTEGER NOT NULL,
                        `totalQuantity` INTEGER NOT NULL,
                        `totalCost` REAL NOT NULL,
                        `itemsSerialized` TEXT NOT NULL,
                        `createdBy` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `driveFolderId` TEXT,
                        `driveFolderName` TEXT,
                        `driveFileId` TEXT,
                        `driveFileName` TEXT,
                        `syncError` TEXT,
                        `createdAtMillis` INTEGER NOT NULL,
                        `syncedAtMillis` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_out_transactions_createdAtMillis` ON `transfer_out_transactions` (`createdAtMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transfer_out_transactions_syncStatus` ON `transfer_out_transactions` (`syncStatus`)"
                )
            }
        }

        @Volatile
        private var INSTANCE: TierPriceDatabase? = null

        fun getInstance(context: Context): TierPriceDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TierPriceDatabase::class.java,
                    DATABASE_NAME,
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
