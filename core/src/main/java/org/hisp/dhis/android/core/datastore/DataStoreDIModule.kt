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
package org.hisp.dhis.android.core.datastore

import org.hisp.dhis.android.core.arch.db.access.DatabaseAdapter
import org.hisp.dhis.android.core.arch.repositories.scope.RepositoryScope
import org.hisp.dhis.android.core.datastore.internal.DataStoreDownloadCall
import org.hisp.dhis.android.core.datastore.internal.DataStoreDownloadParams
import org.hisp.dhis.android.core.datastore.internal.DataStoreEntryStore
import org.hisp.dhis.android.core.datastore.internal.DataStorePostCall
import org.hisp.dhis.android.core.datastore.internal.UserDataStoreDownloadCall
import org.hisp.dhis.android.core.datastore.internal.UserDataStoreEntryStore
import org.hisp.dhis.android.core.datastore.internal.UserDataStorePostCall
import org.koin.core.annotation.ComponentScan
import org.koin.core.annotation.Module
import org.koin.core.annotation.Named
import org.koin.core.annotation.Singleton

@Module
@ComponentScan
internal class DataStoreDIModule {

    @Singleton
    fun downloaderParams(): DataStoreDownloadParams {
        return DataStoreDownloadParams()
    }

    @Singleton
    @Named(DATA_STORE)
    fun dataStoreCollectionRepository(
        store: DataStoreEntryStore,
        call: DataStorePostCall,
        databaseAdapter: DatabaseAdapter,
    ): DataStoreCollectionRepository {
        return DataStoreCollectionRepository(store, call, RepositoryScope.empty(), databaseAdapter)
    }

    @Singleton
    @Named(DATA_STORE)
    fun dataStoreDownloader(
        call: DataStoreDownloadCall,
        params: DataStoreDownloadParams,
    ): DataStoreDownloader {
        return DataStoreDownloader(call, params)
    }

    @Singleton
    @Named(USER_DATA_STORE)
    fun userDataStoreCollectionRepository(
        store: UserDataStoreEntryStore,
        call: UserDataStorePostCall,
        databaseAdapter: DatabaseAdapter,
    ): DataStoreCollectionRepository {
        return DataStoreCollectionRepository(store, call, RepositoryScope.empty(), databaseAdapter)
    }

    @Singleton
    @Named(USER_DATA_STORE)
    fun userDataStoreDownloader(
        call: UserDataStoreDownloadCall,
        params: DataStoreDownloadParams,
    ): DataStoreDownloader {
        return DataStoreDownloader(call, params)
    }

    internal companion object {
        const val DATA_STORE = "dataStore"
        const val USER_DATA_STORE = "userDataStore"
    }
}
