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

package org.hisp.dhis.android.persistence.datastore

import org.hisp.dhis.android.core.common.State
import org.hisp.dhis.android.core.datastore.DataStoreEntry
import org.hisp.dhis.android.core.datastore.internal.BaseDataStoreEntryStore
import org.hisp.dhis.android.persistence.common.EntityDB
import org.hisp.dhis.android.persistence.common.MapperToDB
import org.hisp.dhis.android.persistence.common.daos.ObjectDao
import org.hisp.dhis.android.persistence.common.querybuilders.SQLStatementBuilder
import org.hisp.dhis.android.persistence.common.stores.ObjectWithoutUidStoreImpl

internal interface DataStoreEntryDaoOperations {
    suspend fun setSyncState(state: String, namespace: String, key: String)

    suspend fun setStateIfUploading(state: String, namespace: String, key: String)

    suspend fun deleteByNamespaceAndSyncStates(
        namespace: String,
        syncStates: List<String>,
    ): Int

    suspend fun deleteByNamespaceSyncStatesAndNotInKeys(
        namespace: String,
        syncStates: List<String>,
        keysToKeep: List<String>,
    ): Int
}

internal abstract class BaseDataStoreStoreImpl<D : EntityDB<DataStoreEntry>, DAO>(
    private val entryDaoProvider: () -> DAO,
    mapper: MapperToDB<DataStoreEntry, D>,
    builder: SQLStatementBuilder,
) : BaseDataStoreEntryStore, ObjectWithoutUidStoreImpl<DataStoreEntry, D>(entryDaoProvider, mapper, builder)
    where DAO : ObjectDao<D>, DAO : DataStoreEntryDaoOperations {

    override suspend fun setState(entry: DataStoreEntry, state: State) {
        entryDaoProvider().setSyncState(state.name, entry.namespace(), entry.key())
    }

    override suspend fun setStateIfUploading(entry: DataStoreEntry, state: State) {
        entryDaoProvider().setStateIfUploading(state.name, entry.namespace(), entry.key())
    }

    override suspend fun cleanOrphan(namespace: String, slaves: Collection<DataStoreEntry>?) {
        val dao = entryDaoProvider()
        val syncStatesToDelete = listOf(State.SYNCED.name, State.SYNCED_VIA_SMS.name)

        if (slaves.isNullOrEmpty()) {
            dao.deleteByNamespaceAndSyncStates(namespace, syncStatesToDelete)
        } else {
            val keysToKeep = slaves.map { it.key() }
            dao.deleteByNamespaceSyncStatesAndNotInKeys(namespace, syncStatesToDelete, keysToKeep)
        }
    }
}
