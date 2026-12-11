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

package org.hisp.dhis.android.persistence.configuration

import kotlinx.serialization.Serializable
import org.hisp.dhis.android.core.arch.helpers.DateUtils
import org.hisp.dhis.android.core.common.AuthorizationType
import org.hisp.dhis.android.core.common.State
import org.hisp.dhis.android.core.configuration.internal.DatabaseAccount
import org.hisp.dhis.android.core.util.dateFormat
import org.hisp.dhis.android.core.util.dateFormatNonNull
import org.hisp.dhis.android.persistence.common.EntityDB
import org.hisp.dhis.android.persistence.server.LoginConfigDB
import org.hisp.dhis.android.persistence.server.toDB

@Serializable
internal data class DatabaseAccountDB(
    val username: String,
    val serverUrl: String,
    val databaseName: String,
    val databaseCreationDate: String,
    val lastAccessDate: String?,
    val encrypted: Boolean,
    val syncState: String?,
    val importDB: DatabaseAccountImportDB?,
    val loginConfig: LoginConfigDB?,
    val authorizationType: AuthorizationType?,
) : EntityDB<DatabaseAccount> {

    override fun toDomain(): DatabaseAccount {
        return DatabaseAccount.builder().apply {
            username(username)
            serverUrl(serverUrl)
            databaseName(databaseName)
            databaseCreationDate(DateUtils.DATE_FORMAT.parse(databaseCreationDate))
            lastAccessDate?.let { lastAccessDate(DateUtils.DATE_FORMAT.parse(it)) }
            encrypted(encrypted)
            syncState(syncState?.let { State.valueOf(it) })
            importDB(importDB?.toDomain())
            loginConfig(loginConfig?.toDomain())
            authorizationType(authorizationType ?: AuthorizationType.BASIC)
        }.build()
    }
}

@Suppress("DEPRECATION")
internal fun DatabaseAccount.toDB(): DatabaseAccountDB {
    return DatabaseAccountDB(
        username = username(),
        serverUrl = serverUrl(),
        databaseName = databaseName(),
        databaseCreationDate = databaseCreationDate().dateFormatNonNull(),
        lastAccessDate = lastAccessDate().dateFormat(),
        encrypted = encrypted(),
        syncState = syncState()?.name,
        importDB = importDB()?.toDB(),
        loginConfig = loginConfig()?.toDB(),
        authorizationType = authorizationType() ?: AuthorizationType.BASIC,
    )
}
