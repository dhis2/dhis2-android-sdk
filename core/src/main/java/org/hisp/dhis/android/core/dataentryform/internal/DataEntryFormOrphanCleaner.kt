/*
 *  Copyright (c) 2004-2026, University of Oslo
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

package org.hisp.dhis.android.core.dataentryform.internal

import org.hisp.dhis.android.core.arch.db.access.DatabaseAdapter
import org.hisp.dhis.android.core.common.IdentifiableColumns
import org.hisp.dhis.android.persistence.dataentryform.DataEntryFormTableInfo
import org.hisp.dhis.android.persistence.dataset.DataSetTableInfo
import org.koin.core.annotation.Singleton

/**
 * Data entry forms are shared metadata: they are deleted only when no owner references them anymore.
 * New owners (e.g. program stages) must be added to [referencingColumns].
 */
@Singleton
internal class DataEntryFormOrphanCleaner(
    private val databaseAdapter: DatabaseAdapter,
) {
    private val referencingColumns = listOf(
        DataSetTableInfo.TABLE_INFO.name() to DataSetTableInfo.Columns.DATA_ENTRY_FORM,
    )

    suspend fun deleteOrphans(): Boolean {
        val referencedUids = referencingColumns.joinToString(" UNION ") { (table, column) ->
            "SELECT $column FROM $table WHERE $column IS NOT NULL"
        }
        val clause = "${IdentifiableColumns.UID} NOT IN ($referencedUids);"
        return databaseAdapter.delete(DataEntryFormTableInfo.TABLE_INFO.name(), clause, null) > 0
    }
}
