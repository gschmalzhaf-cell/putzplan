package com.putzplan.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Task::class, HistoryEntry::class, FotoErkenntnis::class],
    version = 3,
    exportSchema = true
)
abstract class PutzplanDatabase : RoomDatabase() {
    abstract fun dao(): PutzplanDao

    companion object {
        // v2: Lern-Felder fuer adaptive Intervall-Vorschlaege
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN intervallVorschlag TEXT")
                db.execSQL("ALTER TABLE tasks ADD COLUMN vorschlagBegruendung TEXT")
            }
        }

        // v3: Performance-Indizes fuer Aufgaben, Verlauf und Foto-Erkenntnisse
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_tasks_raum` ON `tasks` (`raum`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_tasks_faellig` ON `tasks` (`naechstesFaellig`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_history_taskId` ON `history` (`taskId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_history_aktion_zeitpunkt` ON `history` (`aktion`, `zeitpunkt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_foto_raum_zeitpunkt` ON `foto_erkenntnisse` (`raum`, `zeitpunkt`)")
            }
        }

        @Volatile
        private var INSTANCE: PutzplanDatabase? = null

        fun get(context: Context): PutzplanDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PutzplanDatabase::class.java,
                    "putzplan.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build().also { INSTANCE = it }
            }
    }
}
