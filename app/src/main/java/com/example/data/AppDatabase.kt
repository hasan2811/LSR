package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ActiveAnswer::class,
        InspectionRecord::class,
        FindingItem::class,
        ActionHistoryLog::class,
        AppNotification::class,
        EObsObservationEntity::class,
        AuditLedgerEvent::class
    ],
    version = 8,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun lsrDao(): LsrDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN projectId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN projectId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN evidencePhotoUri TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN evidencePhotoUrl TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN company TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN lsrCategories TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN company TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE app_notifications ADD COLUMN remoteId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE app_notifications ADD COLUMN senderName TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE finding_items ADD COLUMN remoteDocId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN cachedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE finding_items SET updatedAt = timestamp, cachedAt = timestamp WHERE updatedAt = 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_inspection_cursor ON inspection_records(timestamp, id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_inspection_proj_cursor ON inspection_records(projectId, timestamp, id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_inspection_sync ON inspection_records(isSynced, timestamp)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_finding_cursor_proj ON finding_items(projectId, timestamp, id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_finding_status_cursor ON finding_items(status, timestamp, id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_finding_sync_ttl ON finding_items(isSynced, cachedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_finding_updated_at ON finding_items(updatedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_finding_remote_doc_id ON finding_items(remoteDocId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_notif_cursor ON app_notifications(timestamp, id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_notif_read_ttl ON app_notifications(isRead, timestamp)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `eobs_observations` (
                        `tenantKey` TEXT NOT NULL,
                        `observationId` TEXT NOT NULL,
                        `timestampText` TEXT NOT NULL,
                        `dateText` TEXT NOT NULL,
                        `weekText` TEXT NOT NULL,
                        `location` TEXT NOT NULL,
                        `generalContractor` TEXT NOT NULL,
                        `typeOfFinding` TEXT NOT NULL,
                        `typeOfHazard` TEXT NOT NULL,
                        `findingDescription` TEXT NOT NULL,
                        `photoOfFindingUrl` TEXT NOT NULL,
                        `findingSeverity` TEXT NOT NULL,
                        `correctiveAction` TEXT NOT NULL,
                        `dueDate` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `closeOutEvidenceUrl` TEXT NOT NULL,
                        `reportedBy` TEXT NOT NULL,
                        `assignedTo` TEXT NOT NULL,
                        `rating` INTEGER NOT NULL,
                        `isOverdue` INTEGER NOT NULL,
                        `isSynced` INTEGER NOT NULL,
                        `pendingAction` TEXT NOT NULL,
                        `localPhotoUri` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`tenantKey`, `observationId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_eobs_tenant_ts ON eobs_observations(tenantKey, updatedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_eobs_sync ON eobs_observations(tenantKey, isSynced)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audit_ledger_events` (
                        `sequenceIndex` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `recordId` TEXT NOT NULL,
                        `module` TEXT NOT NULL,
                        `eventType` TEXT NOT NULL,
                        `lsrRuleId` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `actorId` TEXT NOT NULL,
                        `capturedAt` INTEGER NOT NULL,
                        `gpsTime` INTEGER NOT NULL,
                        `serverReceivedAt` INTEGER NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `accuracyMeters` REAL NOT NULL,
                        `photoPath` TEXT NOT NULL,
                        `photoSha256` TEXT NOT NULL,
                        `prevHash` TEXT NOT NULL,
                        `recordHash` TEXT NOT NULL,
                        `entryFlag` TEXT NOT NULL,
                        `incidentDate` TEXT NOT NULL,
                        `lateEntryReason` TEXT NOT NULL,
                        `encryptedPayload` TEXT NOT NULL,
                        `hmacSignature` TEXT NOT NULL,
                        `isSynced` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_record_seq ON audit_ledger_events(recordId, sequenceIndex)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_sync_seq ON audit_ledger_events(isSynced, sequenceIndex)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_module_seq ON audit_ledger_events(module, sequenceIndex)")

                db.execSQL("ALTER TABLE inspection_records ADD COLUMN capturedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE inspection_records SET capturedAt = timestamp WHERE capturedAt = 0")
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN gpsTime INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN serverReceivedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN latitude REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN longitude REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN accuracyMeters REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN entryFlag TEXT NOT NULL DEFAULT 'ON_TIME'")
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN incidentDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN lateEntryReason TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN prevHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE inspection_records ADD COLUMN recordHash TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE finding_items ADD COLUMN capturedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE finding_items SET capturedAt = timestamp WHERE capturedAt = 0")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN gpsTime INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN serverReceivedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN latitude REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN longitude REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN accuracyMeters REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN photoSha256 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN prevHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN recordHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN entryFlag TEXT NOT NULL DEFAULT 'ON_TIME'")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN incidentDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE finding_items ADD COLUMN lateEntryReason TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE eobs_observations ADD COLUMN capturedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE eobs_observations SET capturedAt = updatedAt WHERE capturedAt = 0")
                db.execSQL("ALTER TABLE eobs_observations ADD COLUMN gpsTime INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE eobs_observations ADD COLUMN serverReceivedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE eobs_observations ADD COLUMN latitude REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE eobs_observations ADD COLUMN longitude REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE eobs_observations ADD COLUMN accuracyMeters REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE eobs_observations ADD COLUMN photoSha256 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE eobs_observations ADD COLUMN prevHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE eobs_observations ADD COLUMN recordHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE eobs_observations ADD COLUMN entryFlag TEXT NOT NULL DEFAULT 'ON_TIME'")
                db.execSQL("ALTER TABLE eobs_observations ADD COLUMN incidentDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE eobs_observations ADD COLUMN lateEntryReason TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "lsr_database"
                )
                .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .fallbackToDestructiveMigration(dropAllTables = false)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
