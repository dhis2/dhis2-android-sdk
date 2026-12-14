/*
 *  Copyright (c) 2004-2023, University of Oslo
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

package org.hisp.dhis.android.core.arch.db.access.internal.migrations

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import org.hisp.dhis.android.core.arch.helpers.internal.D2Logger
import org.hisp.dhis.android.persistence.db.migrations.RoomGeneratedMigrations.ALL_MIGRATIONS

/**
 * Code migrations are executed at the same time than sql migrations. It means that the expected structure of the
 * database at this point is the structure of the database after the sql version migration. The actual models or
 * table info classes could not represent the structure of the database when the code migration is executed.
 * For this reason, code migrations should not include any dependency to the actual code (TableInfo, Model clases,...)
 * but just pure sql statements.
 */
internal object DatabaseCodeMigrations {

    private const val TAG = "DatabaseCodeMigrations"

    @Suppress("MagicNumber")
    private val map: Map<Int, DatabaseCodeMigration> = mapOf(
        133 to DatabaseCodeMigration133,
    )

    /** 98 adds a column that databases created from the version 97 snapshot already have (ANDROSDK-1139). */
    @Suppress("MagicNumber")
    private val sqlMigrationsAcceptingErrors = setOf(98)

    /** Every sql migration, followed by the code migration of the same version when there is one. */
    val allMigrations: List<Migration> = ALL_MIGRATIONS.map { withCodeMigration(acceptingErrors(it)) }

    private fun acceptingErrors(sqlMigration: Migration): Migration {
        return if (sqlMigration.endVersion in sqlMigrationsAcceptingErrors) {
            ErrorAcceptingMigration(sqlMigration)
        } else {
            sqlMigration
        }
    }

    private fun withCodeMigration(sqlMigration: Migration): Migration {
        return map[sqlMigration.endVersion]?.let { SqlAndCodeMigration(sqlMigration, it) } ?: sqlMigration
    }

    private class ErrorAcceptingMigration(
        private val sqlMigration: Migration,
    ) : Migration(sqlMigration.startVersion, sqlMigration.endVersion) {
        override suspend fun migrate(connection: SQLiteConnection) {
            try {
                sqlMigration.migrate(connection)
            } catch (e: SQLiteException) {
                D2Logger.w(TAG, "Ignored error in migration to version $endVersion", e)
            }
        }
    }

    private class SqlAndCodeMigration(
        private val sqlMigration: Migration,
        private val codeMigration: DatabaseCodeMigration,
    ) : Migration(sqlMigration.startVersion, sqlMigration.endVersion) {
        override suspend fun migrate(connection: SQLiteConnection) {
            sqlMigration.migrate(connection)
            codeMigration.migrate(connection)
        }
    }
}
