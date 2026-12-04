/*
 *  Copyright (c) 2004-2025, University of Oslo
 *  All rights reserved.
 *
 *  Redistribution and use in source and binary forms, with or without
 *  modification, are permitted provided that the following conditions are met:
 *  Redistributions of source code must retain the above copyright notice, this
 *  list of conditions and the following disclaimer.
 *
 *  Redistributions in binary form must reproduce the above copyright notice,
 *  this list of conditions and the following disclaimer in the documentation
 *  and/or other materials provided with the distribution.
 *  Neither the name of the HISP project nor the names of its contributors may
 *  be used to endorse or promote products derived from this software without
 *  specific prior written permission.
 *
 *  THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 *  ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 *  WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 *  DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 *  ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 *  (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 *  LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON
 *  ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 *  (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 *  SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package org.hisp.dhis.android.core.arch.db.access.internal

import android.content.Context
import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.driver.SupportSQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okio.FileSystem
import org.hisp.dhis.android.core.arch.db.stores.KoinStoreRegistry
import org.hisp.dhis.android.core.arch.file.internal.AndroidPlatformDirectories
import org.hisp.dhis.android.core.arch.storage.internal.InMemorySecureStore
import org.hisp.dhis.android.core.configuration.internal.DatabaseEncryptionPasswordManager
import org.hisp.dhis.android.persistence.common.SchemaRow
import org.hisp.dhis.android.persistence.db.access.RoomDatabaseAdapter
import org.hisp.dhis.android.persistence.db.access.RoomDatabaseManager
import org.hisp.dhis.android.persistence.db.access.SqliteDriverFactoryImpl
import org.hisp.dhis.android.persistence.db.migrations.RoomGeneratedMigrations.ALL_MIGRATIONS
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test

class DatabaseMigrationSchemaIntegrationShould {

    private lateinit var context: Context
    private val MIGRATED_DB_NAME = "manual_room_migrated.db"
    private val NEW_DB_NAME = "manual_room_new_schema.db"
    private val PLAIN_V1_DB_NAME = "room_migrated_plain_from_v1.db"
    private val ENCRYPTED_V1_DB_NAME = "room_migrated_encrypted_from_v1.db"
    private val ENCRYPTED_V1_DB_PASSWORD = "password"
    private val V1_USER_UID = "v1UserUid01"
    private val V1_USER_NAME = "User created at version 1"
    private val FINAL_DB_VERSION = AppDatabase.VERSION

    private val databaseNames = listOf(MIGRATED_DB_NAME, NEW_DB_NAME, PLAIN_V1_DB_NAME, ENCRYPTED_V1_DB_NAME)

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        databaseNames.forEach { context.deleteDatabase(it) }
    }

    @After
    fun tearDown() {
        databaseNames.forEach { context.deleteDatabase(it) }
    }

    private fun normalizeAndSortSchema(schemaRows: List<SchemaRow>): List<SchemaRow> {
        return schemaRows.map { row ->
            val normalizedSql = row.sql
                ?.replace("\"", "")
                ?.replace("`", "")
                ?.replace(" ON UPDATE NO ACTION", "")
                ?.replace(" (", "(")
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
            row.copy(sql = normalizedSql)
        }.sortedBy { it.name }
    }
    /** Room 3 has no openHelper, so the schema version is read straight off a connection. */
    private suspend fun userVersion(db: AppDatabase): Int {
        var version = 0
        db.useReaderConnection { transactor ->
            transactor.usePrepared("PRAGMA user_version;") { statement ->
                if (statement.step()) version = statement.getLong(0).toInt()
            }
        }
        return version
    }

    private suspend fun userName(db: AppDatabase, uid: String): String? {
        return db.useReaderConnection { transactor ->
            transactor.usePrepared("SELECT name FROM User WHERE uid = ?") { statement ->
                statement.bindText(1, uid)
                if (statement.step()) statement.getText(0) else null
            }
        }
    }

    /** Writes the file with the production driver, as an installation still at version 1 would have it. */
    private suspend fun createDatabaseAtVersion1(databaseName: String, password: String?) {
        val databaseFile = context.getDatabasePath(databaseName)
        databaseFile.parentFile?.mkdirs()

        SqliteDriverFactoryImpl().create(password).open(databaseFile.absolutePath).use { connection ->
            ALL_MIGRATIONS.first { it.endVersion == 1 }.migrate(connection)
            connection.execSQL("PRAGMA user_version = 1;")
            connection.execSQL("INSERT INTO User (uid, name) VALUES ('$V1_USER_UID', '$V1_USER_NAME');")
        }
    }

    private fun openWithDatabaseManager(databaseName: String, password: String?): AppDatabase {
        val databaseManager = RoomDatabaseManager(
            RoomDatabaseAdapter(KoinStoreRegistry()),
            context,
            DatabaseEncryptionPasswordManager.create(InMemorySecureStore()),
            SqliteDriverFactoryImpl(),
            AndroidPlatformDirectories(context),
            FileSystem.SYSTEM,
        )
        val databaseAdapter = if (password == null) {
            databaseManager.createOrOpenUnencryptedDatabase(databaseName)
        } else {
            databaseManager.createOrOpenEncryptedDatabase(databaseName, password)
        }
        return databaseAdapter.getCurrentDatabase()
    }

    private suspend fun assertRoomMigratesFromVersion1(databaseName: String, password: String?) {
        createDatabaseAtVersion1(databaseName, password)

        val database = openWithDatabaseManager(databaseName, password)
        try {
            // The first connection runs every migration and Room's schema validation.
            Assert.assertEquals("Version after Room migrates from 1", FINAL_DB_VERSION, userVersion(database))
            Assert.assertEquals("Data written at version 1", V1_USER_NAME, userName(database, V1_USER_UID))
        } finally {
            database.close()
        }
    }

    private suspend fun getRoomSchema(db: AppDatabase): List<SchemaRow> {
        val schemaFromDao = withContext(Dispatchers.IO) {
            db.d2Dao().getSchemaRows()
        }
        val excludedTableNames = setOf("android_metadata", "room_master_table", "sqlite_sequence")
        val filteredSchema = schemaFromDao.filter { row ->
            row.sql != null &&
                !excludedTableNames.contains(row.name) &&
                !row.name.startsWith("sqlite_stat")
        }

        return normalizeAndSortSchema(filteredSchema)
    }

    private fun applyMigrationsManually(db: SupportSQLiteDatabase) {
        if (ALL_MIGRATIONS.isEmpty()) return

        var currentDbVersion = ALL_MIGRATIONS.first().startVersion
        db.execSQL("PRAGMA user_version = $currentDbVersion;")

        for (migration in ALL_MIGRATIONS) {
            if (migration.startVersion != currentDbVersion) {
                throw IllegalStateException(
                    "Migration order mismatch. Expected to migrate from version $currentDbVersion, " +
                        "but migration ${migration.javaClass.simpleName} (or object) " +
                        "starts at ${migration.startVersion}.",
                )
            }
            db.beginTransaction()
            try {
                runBlocking { migration.migrate(SupportSQLiteConnection(db)) }
                db.execSQL("PRAGMA user_version = ${migration.endVersion};")
                db.setTransactionSuccessful()
                currentDbVersion = migration.endVersion
            } finally {
                db.endTransaction()
            }
        }
        Assert.assertEquals("Database version after all manual migrations", FINAL_DB_VERSION, db.version)
    }

    @Test
    fun migratedDbSchema_matches_newDbSchema() = runTest {
        val openHelperFactory = FrameworkSQLiteOpenHelperFactory()
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(MIGRATED_DB_NAME)
            .callback(object : SupportSQLiteOpenHelper.Callback(FINAL_DB_VERSION) {
                override fun onCreate(db: SupportSQLiteDatabase) {}

                override fun onUpgrade(db: SupportSQLiteDatabase, oldV: Int, newV: Int) {}

                override fun onDowngrade(db: SupportSQLiteDatabase, oldV: Int, newV: Int) {}
            })
            .build()

        val supportDbHelper = openHelperFactory.create(configuration)
        val writableSupportDb = supportDbHelper.writableDatabase

        applyMigrationsManually(writableSupportDb)
        writableSupportDb.close()
        supportDbHelper.close()

        lateinit var migratedRoomDb: AppDatabase
        try {
            migratedRoomDb = Room.databaseBuilder(context, AppDatabase::class.java, MIGRATED_DB_NAME)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .allowMainThreadQueries()
                .build()

            Assert.assertEquals(
                "Migrated Room DB version after Room opens it",
                FINAL_DB_VERSION,
                userVersion(migratedRoomDb),
            )
            println("Room database opened and validated successfully with MIGRATED_DB_NAME.")
        } catch (e: IllegalStateException) {
            println("Error validating the schema of the database migrated by Room: ${e.message}")
            throw e
        }

        val migratedSchema = getRoomSchema(migratedRoomDb)
        migratedRoomDb.close()

        val newRoomDb = Room.databaseBuilder(context, AppDatabase::class.java, NEW_DB_NAME)
            .addMigrations(*ALL_MIGRATIONS.toTypedArray())
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .allowMainThreadQueries()
            .build()

        // Force Room to open the database and run its migrations/validation.
        newRoomDb.useReaderConnection { it.usePrepared("SELECT 1") { stmt -> stmt.step() } }
        Assert.assertEquals("New Room DB version", FINAL_DB_VERSION, userVersion(newRoomDb))

        val newSchema = getRoomSchema(newRoomDb)
        newRoomDb.close()

        Assert.assertEquals(
            "Schema lists should have the same size. Migrated: ${migratedSchema.size}, New: ${newSchema.size}",
            migratedSchema.size,
            newSchema.size,
        )

        for (i in migratedSchema.indices) {
            val migratedRow = migratedSchema[i]
            val newRow = newSchema[i]
            Assert.assertEquals(
                "SchemaRow name mismatch at index $i: Migrated='${migratedRow.name}', New='${newRow.name}'",
                migratedRow.name,
                newRow.name,
            )
            Assert.assertEquals(
                "SchemaRow SQL mismatch for '${migratedRow.name}': Migrated='${migratedRow.sql}', New='${newRow.sql}'",
                migratedRow.sql,
                newRow.sql,
            )
        }
    }

    @Test
    fun room_migrates_plain_database_from_version_1_to_last() = runTest {
        assertRoomMigratesFromVersion1(PLAIN_V1_DB_NAME, password = null)
    }

    @Test
    fun room_migrates_encrypted_database_from_version_1_to_last() = runTest {
        assertRoomMigratesFromVersion1(ENCRYPTED_V1_DB_NAME, ENCRYPTED_V1_DB_PASSWORD)
    }
}
