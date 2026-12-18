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
package org.hisp.dhis.android.core.configuration.internal

import org.hisp.dhis.android.annotations.ModelBuilder
import org.hisp.dhis.android.core.arch.javadate.internal.JAVA_DATE_DEPRECATION
import org.hisp.dhis.android.core.arch.javadate.internal.toJavaDate
import org.hisp.dhis.android.core.common.AuthorizationType
import org.hisp.dhis.android.core.common.State
import org.hisp.dhis.android.core.server.LoginConfig
import java.util.Date
import kotlin.time.Instant

@Suppress("TooManyFunctions")
@ModelBuilder
data class DatabaseAccount(
    val username: String,
    val serverUrl: String,
    val databaseName: String,
    val databaseCreationDate: Instant,
    val lastAccessDate: Instant?,
    val encrypted: Boolean,
    val syncState: State?,
    val importDB: DatabaseAccountImport?,
    val loginConfig: LoginConfig?,
    val authorizationType: AuthorizationType?,
) {
    fun username(): String = username
    fun serverUrl(): String = serverUrl
    fun databaseName(): String = databaseName
    @Deprecated(
        "Use the databaseCreationDate property (Instant). " + JAVA_DATE_DEPRECATION,
        ReplaceWith("databaseCreationDate"),
    )
    fun databaseCreationDate(): Date = databaseCreationDate.toJavaDate()
    @Deprecated("Use the lastAccessDate property (Instant). " + JAVA_DATE_DEPRECATION, ReplaceWith("lastAccessDate"))
    fun lastAccessDate(): Date? = lastAccessDate?.toJavaDate()
    fun encrypted(): Boolean = encrypted
    fun syncState(): State? = syncState
    fun importDB(): DatabaseAccountImport? = importDB
    fun loginConfig(): LoginConfig? = loginConfig
    fun authorizationType(): AuthorizationType? = authorizationType

    fun toBuilder(): Builder = DatabaseAccountBuilder.from(this)

    class Builder : DatabaseAccountBuilder()

    companion object {
        @JvmStatic
        fun builder(): Builder = Builder()
    }
}
