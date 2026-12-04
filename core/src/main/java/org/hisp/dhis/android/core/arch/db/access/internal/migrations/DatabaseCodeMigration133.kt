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

import androidx.sqlite.SQLiteConnection
import org.hisp.dhis.android.core.common.valuetype.validation.validators.NumberValidatorBase
import org.hisp.dhis.android.persistence.common.querybuilders.WhereClauseBuilder

internal object DatabaseCodeMigration133 : DatabaseCodeMigration {
    override suspend fun migrate(connection: SQLiteConnection) {
        selectNotSyncedNumericDataValues(connection).forEach { dataValue ->
            if (dataValue.value?.matches(NumberValidatorBase.HAS_LEADING_ZERO_REGEX) == true) {
                val trimmedValue = DatabaseCodeMigration133Helper.removeLeadingZeros(dataValue.value)
                if (trimmedValue != null) {
                    updateValue(connection, dataValue.id, trimmedValue)
                }
            }
        }
    }

    private fun selectNotSyncedNumericDataValues(
        connection: SQLiteConnection,
    ): List<DatabaseCodeMigration133DataValue> {
        val valueTypes = "'NUMBER','INTEGER','INTEGER_POSITIVE','INTEGER_NEGATIVE','INTEGER_ZERO_OR_POSITIVE'"
        val whereClause = WhereClauseBuilder()
            .appendNotKeyStringValue("syncState", "SYNCED")
            .appendInSubQuery(
                "dataElement",
                "SELECT uid FROM DataElement WHERE valueType IN ($valueTypes)",
            )
            .build()

        return connection.prepare("SELECT _id, value FROM DataValue WHERE $whereClause").use { statement ->
            buildList {
                while (statement.step()) {
                    val value = if (statement.isNull(1)) null else statement.getText(1)
                    add(DatabaseCodeMigration133DataValue(statement.getLong(0), value))
                }
            }
        }
    }

    private fun updateValue(connection: SQLiteConnection, id: Long, value: String) {
        connection.prepare("UPDATE DataValue SET value = ?, syncState = 'TO_UPDATE' WHERE _id = ?").use { statement ->
            statement.bindText(1, value)
            statement.bindLong(2, id)
            statement.step()
        }
    }
}
