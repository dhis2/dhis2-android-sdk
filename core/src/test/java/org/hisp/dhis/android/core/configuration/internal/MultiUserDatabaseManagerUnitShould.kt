/*
 *  Copyright (c) 2004-2022, University of Oslo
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

import kotlinx.coroutines.test.runTest
import okio.fakefilesystem.FakeFileSystem
import org.hisp.dhis.android.core.arch.db.access.internal.BaseDatabaseExport
import org.hisp.dhis.android.core.arch.file.internal.FakePlatformDirectories
import org.hisp.dhis.android.core.arch.helpers.DateUtils
import org.hisp.dhis.android.core.common.AuthorizationType
import org.hisp.dhis.android.core.common.BaseCallShould
import org.hisp.dhis.android.core.configuration.internal.DatabasesConfigurationUtil.buildUserConfiguration
import org.hisp.dhis.android.persistence.db.access.RoomDatabaseManager
import org.hisp.dhis.android.persistence.db.access.RoomMultiUserDatabaseManager
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import org.mockito.kotlin.*

@RunWith(JUnit4::class)
class MultiUserDatabaseManagerUnitShould : BaseCallShould() {

    private val fileSystem = FakeFileSystem()
    private val databaseConfigurationSecureStore: DatabaseConfigurationInsecureStore = mock()
    private val configurationHelper: DatabaseConfigurationHelper = mock()
    private val databaseExport: BaseDatabaseExport = mock()
    private val databaseManager: RoomDatabaseManager = mock()
    private val passwordManager: DatabaseEncryptionPasswordManager = mock()

    private val username = "username"
    private val serverUrl = "https://dhis2.org"

    private val unencryptedDbName = "un.db"
    private val encryptedDbName = "en.db"

    private val userConfigurationUnencrypted = DatabaseAccount.builder()
        .databaseName(unencryptedDbName)
        .username(username)
        .serverUrl(serverUrl)
        .encrypted(false)
        .databaseCreationDate(DATE)
        .authorizationType(AuthorizationType.BASIC)
        .build()

    private val userConfigurationEncrypted = DatabaseAccount.builder()
        .databaseName(encryptedDbName)
        .username(username)
        .serverUrl(serverUrl)
        .encrypted(true)
        .databaseCreationDate(DATE)
        .authorizationType(AuthorizationType.BASIC)
        .build()

    private val unencryptedConfiguration = DatabasesConfiguration.builder()
        .accounts(listOf(userConfigurationUnencrypted))
        .build()

    private val encryptedConfiguration = DatabasesConfiguration.builder()
        .accounts(listOf(userConfigurationEncrypted))
        .build()

    private lateinit var manager: MultiUserDatabaseManager

    @Before
    @Throws(Exception::class)
    override fun setUp() {
        super.setUp()
        manager = RoomMultiUserDatabaseManager(
            fileSystem,
            FakePlatformDirectories(fileSystem),
            mock(),
            databaseAdapter,
            databaseConfigurationSecureStore,
            configurationHelper,
            databaseManager,
            passwordManager,
            databaseExport,
            mock(),
        )
    }

    @Test
    fun create_new_db_when_no_previous_configuration_on_loadExistingChangingEncryptionIfRequiredOtherwiseCreateNew() =
        runTest {
            val encrypt = false
            whenever(
                configurationHelper.addOrUpdateAccount(
                    null,
                    serverUrl,
                    username,
                    encrypt,
                    null,
                    null,
                    AuthorizationType.BASIC,
                ),
            ).doReturn(unencryptedConfiguration)

            manager.loadExistingChangingEncryptionIfRequiredOtherwiseCreateNew(
                serverUrl,
                username,
                encrypt,
                AuthorizationType.BASIC,
            )

            verify(databaseManager).createOrOpenUnencryptedDatabase(unencryptedDbName)
        }

    @Test
    fun copy_database_when_changing_encryption_on_loadExistingChangingEncryptionIfRequiredOtherwiseCreateNew() =
        runTest {
            val encrypt = true
            val password = "test-password"
            whenever(databaseConfigurationSecureStore.get()).doReturn(unencryptedConfiguration)
            whenever(
                configurationHelper.addOrUpdateAccount(
                    unencryptedConfiguration,
                    serverUrl,
                    username,
                    encrypt,
                    null,
                    null,
                    AuthorizationType.BASIC,
                ),
            ).doReturn(encryptedConfiguration)
            whenever(passwordManager.getPassword(encryptedDbName)).doReturn(password)
            whenever(databaseManager.databaseExists(unencryptedDbName)).doReturn(true)

            manager.loadExistingChangingEncryptionIfRequiredOtherwiseCreateNew(
                serverUrl,
                username,
                encrypt,
                AuthorizationType.BASIC,
            )

            verify(databaseManager).createOrOpenEncryptedDatabase(encryptedDbName, password)
            verify(databaseExport).encrypt(serverUrl, userConfigurationUnencrypted)
            verify(databaseManager).deleteDatabase(unencryptedDbName, false)
        }

    @Test
    fun not_create_database_when_non_existing_when_calling_loadExistingKeepingEncryption() = runTest {
        manager.loadExistingKeepingEncryption(serverUrl, username, AuthorizationType.BASIC)
        verifyNoMoreInteractions(databaseManager)
    }

    @Test
    fun open_database_when_existing_when_calling_loadExistingKeepingEncryption() = runTest {
        whenever(databaseConfigurationSecureStore.get()).doReturn(unencryptedConfiguration)
        whenever(
            configurationHelper.addOrUpdateAccount(
                unencryptedConfiguration,
                serverUrl,
                username,
                false,
                null,
                null,
                AuthorizationType.BASIC,
            ),
        ).doReturn(unencryptedConfiguration)

        manager.loadExistingKeepingEncryption(serverUrl, username, AuthorizationType.BASIC)

        verify(databaseManager).createOrOpenUnencryptedDatabase(unencryptedDbName)
    }

    @Test
    fun replace_the_recorded_authorization_type_with_the_one_the_caller_established() = runTest {
        // The stored account says BASIC, either because it predates the type or because an earlier
        // login defaulted it. Opening it as OPEN_ID_CONNECT must correct the record: otherwise the
        // account stays labelled as a password one and, once its tokens are gone, logging in would
        // be routed to the password flow with no way out.
        whenever(databaseConfigurationSecureStore.get()).doReturn(unencryptedConfiguration)
        whenever(
            configurationHelper.addOrUpdateAccount(
                unencryptedConfiguration,
                serverUrl,
                username,
                false,
                null,
                null,
                AuthorizationType.OPEN_ID_CONNECT,
            ),
        ).doReturn(unencryptedConfiguration)

        manager.loadExistingKeepingEncryption(serverUrl, username, AuthorizationType.OPEN_ID_CONNECT)

        verify(configurationHelper).addOrUpdateAccount(
            unencryptedConfiguration,
            serverUrl,
            username,
            false,
            null,
            null,
            AuthorizationType.OPEN_ID_CONNECT,
        )
    }

    @Test
    fun forward_oauth2_authorization_type_to_configurationHelper_on_createNew() {
        whenever(databaseManager.databaseExists(any())).doReturn(true)
        whenever(
            configurationHelper.addOrUpdateAccount(
                null,
                serverUrl,
                username,
                false,
                null,
                null,
                AuthorizationType.OAUTH2,
            ),
        ).doReturn(unencryptedConfiguration)

        manager.createNew(serverUrl, username, false, AuthorizationType.OAUTH2)

        verify(configurationHelper).addOrUpdateAccount(
            null,
            serverUrl,
            username,
            false,
            null,
            null,
            AuthorizationType.OAUTH2,
        )
    }

    @Test
    fun remove_exceeding_configuration_on_creating_new_one() {
        val configuration = DatabasesConfiguration.builder()
            .maxAccounts(1)
            .accounts(
                listOf(
                    buildUserConfiguration("user1", "2021-06-01T00:01:04.000"),
                    buildUserConfiguration("user2", "2021-09-02T00:01:04.000"),
                    buildUserConfiguration("user3", "2020-08-05T00:01:04.000"),
                    buildUserConfiguration("user4", "2020-08-09T00:01:04.000"),
                ),
            )
            .build()

        whenever(databaseConfigurationSecureStore.get()).doReturn(configuration)
        whenever(databaseManager.databaseExists(any())).doReturn(true)

        val newUsername = "new_username"
        val newServerUrl = "new_server_url"
        val newConfiguration = buildUserConfiguration(newUsername, "2021-06-01T00:01:04.000", newServerUrl)
        whenever(
            configurationHelper.addOrUpdateAccount(
                configuration,
                newServerUrl,
                newUsername,
                false,
                null,
                null,
                AuthorizationType.BASIC,
            ),
        ).doReturn(DatabasesConfiguration.builder().accounts(listOf(newConfiguration)).build())

        manager.createNew(newServerUrl, newUsername, false, AuthorizationType.BASIC)

        verify(databaseConfigurationSecureStore, times(2)).set(any())
        verify(databaseManager, times(4)).deleteDatabase(any(), any())
        verify(databaseManager, times(1)).createOrOpenUnencryptedDatabase(any())
    }

    companion object {
        private val DATE = DateUtils.DATE_FORMAT.parseInstant("2014-06-06T20:44:21.375")
    }
}
