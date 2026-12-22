package com.example.data.model

enum class StaffRole(
    val displayTitle: String,
    val shortBadge: String,
    val summary: String,
) {
    ADMINISTRATOR(
        displayTitle = "Administrator",
        shortBadge = "ADMIN",
        summary = "Full control: Price 1/2/3 edits, Google Drive sync, tier rules & staff PINs",
    ),
    SUPERVISOR(
        displayTitle = "Supervisor",
        shortBadge = "SUPV",
        summary = "Price inquiry, price overrides, stock edits, worksheet sync & audit logs",
    ),
    CASHIER(
        displayTitle = "Cashier",
        shortBadge = "CASHIER",
        summary = "Price inquiry, scan & adjustment logs, and master data sync (item updates only)",
    );

    val canEditPrices: Boolean
        get() = this == ADMINISTRATOR || this == SUPERVISOR

    val canManageCatalog: Boolean
        get() = this == ADMINISTRATOR || this == SUPERVISOR

    val canTriggerExistingSync: Boolean
        get() = true

    val canConfigureDrive: Boolean
        get() = this == ADMINISTRATOR

    val canManageStaffAndSettings: Boolean
        get() = this == ADMINISTRATOR

    val canViewAuditLogs: Boolean
        get() = this == ADMINISTRATOR || this == SUPERVISOR

    val canViewUnitCost: Boolean
        get() = this == ADMINISTRATOR

    val canViewTransferCost: Boolean
        get() = this != CASHIER

    val blockScreenshots: Boolean
        get() = this == CASHIER

    companion object {
        fun fromRaw(raw: String?): StaffRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CASHIER
    }
}
