package com.example.callblocker.data

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.IOException

@Database(
    entities = [BlockedCall::class , ArcepRange::class] ,
    version = 3 ,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun blockedCallDao() : BlockedCallDao
    abstract fun arcepRangeDao() : ArcepRangeDao

    companion object {
        private const val TAG = "CallBlocker"
        internal const val DB_NAME = "callblocker.db"

        @Volatile
        private var INSTANCE : AppDatabase? = null

        // v2: added indices on timestamp and number columns
        private val MIGRATION_1_2 = object : Migration(1 , 2) {
            override fun migrate(db : SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_blocked_calls_timestamp` " +
                            "ON `blocked_calls` (`timestamp`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_blocked_calls_number` " +
                            "ON `blocked_calls` (`number`)"
                )
            }
        }

        // v3: added block reason column and ARCEP telemarketing ranges table
        private val MIGRATION_2_3 = object : Migration(2 , 3) {
            override fun migrate(db : SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `blocked_calls` ADD COLUMN `reason` TEXT NOT NULL DEFAULT 'UNKNOWN_CALLER'"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `arcep_ranges` (" +
                            "`prefix` TEXT NOT NULL, " +
                            "`rangeStart` TEXT NOT NULL, " +
                            "`rangeEnd` TEXT NOT NULL, " +
                            "`operatorCode` TEXT NOT NULL, " +
                            "`territory` TEXT NOT NULL, " +
                            "PRIMARY KEY(`prefix`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_arcep_ranges_rangeStart_rangeEnd` " +
                            "ON `arcep_ranges` (`rangeStart`, `rangeEnd`)"
                )
            }
        }

        fun getInstance(context : Context) : AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context : Context) : AppDatabase {
            loadSqlCipherLibrary()
            deleteUnencryptedDatabase(context)
            val factory = SupportOpenHelperFactory(DatabaseKeyManager.getPassphrase(context))

            return Room.databaseBuilder(
                context ,
                AppDatabase::class.java ,
                DB_NAME
            )
                .openHelperFactory(factory)
                .addMigrations(MIGRATION_1_2 , MIGRATION_2_3)
                // Blocked call history is non-critical data — if a future migration path
                // is missing, rebuilding the DB is acceptable over crashing.
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }

        /**
         * Detects and deletes a pre-existing unencrypted database.
         * SQLCipher cannot open a plain SQLite file — it fails with
         * "file is not a database". This handles the migration from
         * the unencrypted version of the app.
         */
        private fun deleteUnencryptedDatabase(context : Context) {
            val dbFile = context.getDatabasePath(DB_NAME)
            if (! dbFile.exists()) return

            // SQLCipher databases start with a random salt (16 bytes).
            // Plain SQLite databases start with "SQLite format 3\000".
            val header = try {
                readDatabaseHeader(dbFile)
            } catch (e : IOException) {
                Log.e(
                    TAG ,
                    "Failed to read database header for encryption detection — " +
                            "deleting database as precaution" ,
                    e
                )
                context.deleteDatabase(DB_NAME)
                return
            }

            if (header != null && header.startsWith("SQLite format 3")) {
                Log.w(TAG , "Deleting unencrypted database for SQLCipher migration")
                context.deleteDatabase(DB_NAME)
            }
        }

        private fun loadSqlCipherLibrary() {
            try {
                System.loadLibrary("sqlcipher")
            } catch (e : UnsatisfiedLinkError) {
                Log.e(TAG , "Failed to load SQLCipher native library" , e)
                throw e
            }
        }

        private fun readDatabaseHeader(dbFile : java.io.File) : String? =
            dbFile.inputStream().use { stream ->
                val bytes = ByteArray(16)
                val read = stream.read(bytes)
                if (read == bytes.size) String(bytes , Charsets.US_ASCII) else null
            }
    }
}
