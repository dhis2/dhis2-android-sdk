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
package org.hisp.dhis.android.testapp.user

import com.google.common.truth.Truth.assertThat
import org.hisp.dhis.android.core.arch.d2.internal.DhisAndroidSdkKoinContext.koin
import org.hisp.dhis.android.core.common.State
import org.hisp.dhis.android.core.configuration.internal.DatabaseConfigurationInsecureStore
import org.hisp.dhis.android.core.configuration.internal.MultiUserDatabaseManager
import org.hisp.dhis.android.core.maintenance.D2Error
import org.hisp.dhis.android.core.maintenance.D2ErrorCode
import org.hisp.dhis.android.core.mockwebserver.Dhis2MockServer
import org.hisp.dhis.android.core.utils.integration.mock.BaseMockIntegrationTestEmptyEnqueable
import org.hisp.dhis.android.core.utils.runner.D2JunitRunner
import org.junit.Assert
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Date
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

@RunWith(D2JunitRunner::class)
class AccountManagerMockIntegrationShould : BaseMockIntegrationTestEmptyEnqueable() {

    private val user1 = "username1"
    private val pass1 = "password1"
    private val user2 = "username2"
    private val pass2 = "password2"

    @Test
    fun find_accounts_after_login() {
        val initialAccountSize = d2.userModule().accountManager().blockingGetAccounts().size

        if (d2.userModule().blockingIsLogged()) {
            d2.userModule().blockingLogOut()
        }
        dhis2MockServer.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user1, pass1, dhis2MockServer.baseEndpoint)

        val accountList = d2.userModule().accountManager().blockingGetAccounts()

        assertThat(accountList.size).isEqualTo(initialAccountSize + 1)
        val account = accountList.find { it.username() == user1 }
        assertThat(account).isNotNull()

        loginAndDeleteAccount(user1, pass1, dhis2MockServer)
    }

    @Test
    fun find_current_account_after_login() {
        if (d2.userModule().blockingIsLogged()) {
            d2.userModule().blockingLogOut()
        }
        dhis2MockServer.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user1, pass1, dhis2MockServer.baseEndpoint)

        val currentAccount = d2.userModule().accountManager().blockingGetCurrentAccount()
        assertThat(currentAccount?.username()).isEqualTo(user1)
        // assertThat(currentAccount?.syncState()).isNotNull() commented out due to temporary disabling of
        // syncState update on 1.13.0 release

        loginAndDeleteAccount(user1, pass1, dhis2MockServer)
    }

    @Test
    fun cannot_find_current_account_after_logout() {
        if (d2.userModule().blockingIsLogged()) {
            d2.userModule().blockingLogOut()
        }

        val currentAccount = d2.userModule().accountManager().blockingGetCurrentAccount()
        assertThat(currentAccount).isNull()
    }

    @Test
    fun can_change_max_accounts() {
        d2.userModule().accountManager().setMaxAccounts(5)
        assertThat(d2.userModule().accountManager().getMaxAccounts()).isEqualTo(5)

        val defaultMaxAccounts = MultiUserDatabaseManager.DefaultTestMaxAccounts
        d2.userModule().accountManager().setMaxAccounts(defaultMaxAccounts)
        assertThat(d2.userModule().accountManager().getMaxAccounts()).isEqualTo(defaultMaxAccounts)
    }

    @Test
    fun can_set_null_max_accounts() {
        d2.userModule().accountManager().setMaxAccounts(null)
        assertThat(d2.userModule().accountManager().getMaxAccounts()).isNull()

        d2.userModule().accountManager().setMaxAccounts(MultiUserDatabaseManager.DefaultTestMaxAccounts)
    }

    @Test
    fun can_delete_current_logged_account() {
        if (d2.userModule().blockingIsLogged()) {
            d2.userModule().blockingLogOut()
        }
        dhis2MockServer.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user1, pass1, dhis2MockServer.baseEndpoint)
        try {
            d2.userModule().accountManager().blockingDeleteCurrentAccount()
            val accountList = d2.userModule().accountManager().blockingGetAccounts()
            val account = accountList.find { it.username() == user1 }
            assertThat(account).isNull()
        } catch (_: D2Error) {
            Assert.fail("Should not throw a D2Error")
        }

        loginAndDeleteAccount(user1, pass1, dhis2MockServer)
    }

    @Test
    fun cannot_delete_not_logged_account() {
        if (d2.userModule().blockingIsLogged()) {
            d2.userModule().blockingLogOut()
        }
        dhis2MockServer.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user1, pass1, dhis2MockServer.baseEndpoint)
        d2.userModule().blockingLogOut()
        try {
            d2.userModule().accountManager().blockingDeleteCurrentAccount()
            Assert.fail("Should throw a D2Error")
        } catch (e: D2Error) {
            assertThat(e.errorCode()).isEqualTo(D2ErrorCode.NO_AUTHENTICATED_USER)
            val accountList = d2.userModule().accountManager().blockingGetAccounts()
            val account = accountList.find { it.username() == user1 }
            assertThat(account).isNotNull()
        } catch (_: Exception) {
            Assert.fail("Should throw a D2Error")
        }

        loginAndDeleteAccount(user1, pass1, dhis2MockServer)
    }

    // @Test commented out due to temporary disabling of syncState update on 1.13.0 release
    fun evaluate_sync_status() {
        val initialAccountSize = d2.userModule().accountManager().blockingGetAccounts().size

        if (d2.userModule().blockingIsLogged()) {
            d2.userModule().blockingLogOut()
        }

        dhis2MockServer.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user1, pass1, dhis2MockServer.baseEndpoint)

        val accounts = d2.userModule().accountManager().blockingGetAccounts()
        assertThat(accounts.size).isEqualTo(initialAccountSize + 1)
        val u1Account = accounts.find { it.username() == user1 }!!
        assertThat(u1Account.syncState()).isEqualTo(State.SYNCED)

        d2.userModule().blockingLogOut()

        val server2 = Dhis2MockServer(0)
        server2.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user2, pass2, server2.baseEndpoint)
        server2.enqueueMetadataResponses()
        d2.metadataModule().blockingDownload()
        addDataValue()

        val accounts2 = d2.userModule().accountManager().blockingGetAccounts()
        assertThat(accounts2.size).isEqualTo(initialAccountSize + 2)

        val account1 = accounts2.find { it.username() == user1 }!!
        val account2 = accounts2.find { it.username() == user2 }!!
        assertThat(account1.syncState()).isEqualTo(State.SYNCED)
        assertThat(account2.syncState()).isEqualTo(State.TO_UPDATE)

        loginAndDeleteAccount(user1, pass1, dhis2MockServer)
        loginAndDeleteAccount(user2, pass2, server2)
    }

    @Test
    fun return_login_config() {
        if (d2.userModule().blockingIsLogged()) {
            d2.userModule().blockingLogOut()
        }
        dhis2MockServer.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user1, pass1, dhis2MockServer.baseEndpoint)

        dhis2MockServer.enqueueMetadataResponses()
        d2.metadataModule().blockingDownload()

        val loginConfig = d2.userModule().accountManager().blockingGetCurrentAccount()?.loginConfig()
        assertThat(loginConfig).isNotNull()
        assertThat(loginConfig?.apiVersion).isEqualTo("2.41.3")
    }

    @Test
    fun preserve_current_account_after_get_accounts() {
        if (d2.userModule().blockingIsLogged()) {
            d2.userModule().blockingLogOut()
        }

        dhis2MockServer.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user1, pass1, dhis2MockServer.baseEndpoint)
        d2.userModule().blockingLogOut()

        val server2 = Dhis2MockServer(0)
        server2.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user2, pass2, server2.baseEndpoint)
        d2.userModule().blockingLogOut()

        dhis2MockServer.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user1, pass1, dhis2MockServer.baseEndpoint)
        val user1Name = d2.userModule().user().blockingGet()?.name()

        d2.userModule().accountManager().blockingGetAccounts()

        val activeUser = d2.userModule().user().blockingGet()?.name()
        assertThat(activeUser).isEqualTo(user1Name)

        d2.userModule().blockingLogOut()
        loginAndDeleteAccount(user1, pass1, dhis2MockServer)
        loginAndDeleteAccount(user2, pass2, server2)
    }

    @Test
    fun update_last_access_date_when_getting_accounts() {
        if (d2.userModule().blockingIsLogged()) {
            d2.userModule().blockingLogOut()
        }

        dhis2MockServer.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user1, pass1, dhis2MockServer.baseEndpoint)

        setLastAccessDate(user1, PAST)

        val accounts = d2.userModule().accountManager().blockingGetAccounts()
        val updatedAccount = accounts.find { it.username() == user1 }
        val updatedLastAccessDate = updatedAccount?.lastAccessDate

        assertThat(updatedLastAccessDate).isNotNull()
        assertThat(updatedLastAccessDate).isGreaterThan(PAST)

        loginAndDeleteAccount(user1, pass1, dhis2MockServer)
    }

    @Test
    fun update_last_access_date_when_getting_current_account() {
        if (d2.userModule().blockingIsLogged()) {
            d2.userModule().blockingLogOut()
        }

        dhis2MockServer.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user1, pass1, dhis2MockServer.baseEndpoint)

        setLastAccessDate(user1, PAST)

        val updatedAccount = d2.userModule().accountManager().blockingGetCurrentAccount()
        val updatedLastAccessDate = updatedAccount?.lastAccessDate

        assertThat(updatedLastAccessDate).isNotNull()
        assertThat(updatedLastAccessDate).isGreaterThan(PAST)

        loginAndDeleteAccount(user1, pass1, dhis2MockServer)
    }

    @Test
    fun logged_account_has_more_recent_last_access_date_than_other_accounts() {
        if (d2.userModule().blockingIsLogged()) {
            d2.userModule().blockingLogOut()
        }

        // Login with user1 (older account by creation date)
        dhis2MockServer.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user1, pass1, dhis2MockServer.baseEndpoint)
        d2.userModule().blockingLogOut()

        // Login with user2 (newer account by creation date)
        val server2 = Dhis2MockServer(0)
        server2.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user2, pass2, server2.baseEndpoint)
        d2.userModule().blockingLogOut()

        setLastAccessDate(user1, PAST)
        setLastAccessDate(user2, PAST + 1.hours)

        // Login again with user1 (should have most recent lastAccessDate now)
        dhis2MockServer.enqueueLoginResponses()
        d2.userModule().blockingLogIn(user1, pass1, dhis2MockServer.baseEndpoint)

        // Get accounts and verify user1 (logged) has more recent lastAccessDate than user2
        // despite user1 being older by creation date
        val accounts = d2.userModule().accountManager().blockingGetAccounts()
        val account1 = accounts.find { it.username() == user1 }
        val account2 = accounts.find { it.username() == user2 }

        assertThat(account1).isNotNull()
        assertThat(account2).isNotNull()
        assertThat(account1?.lastAccessDate).isNotNull()
        assertThat(account2?.lastAccessDate).isNotNull()
        assertThat(account1?.lastAccessDate).isGreaterThan(account2?.lastAccessDate)

        d2.userModule().blockingLogOut()
        loginAndDeleteAccount(user1, pass1, dhis2MockServer)
        loginAndDeleteAccount(user2, pass2, server2)
    }

    private fun setLastAccessDate(username: String, lastAccessDate: Instant) {
        val store = koin.get<DatabaseConfigurationInsecureStore>()
        val configuration = store.get()!!
        val accounts = configuration.accounts().map { account ->
            if (account.username() == username) account.toBuilder().lastAccessDate(lastAccessDate).build() else account
        }
        store.set(configuration.toBuilder().accounts(accounts).build())
    }

    private fun addDataValue() {
        val dataSet = d2.dataSetModule().dataSets().withDataSetElements().one().blockingGet()!!
        val dataSetElement = dataSet.dataSetElements()!!.first()
        val period = d2.periodModule().periodHelper().blockingGetPeriodForPeriodTypeAndDate(
            dataSet.periodType()!!,
            Date(),
        )
        val orgunit = d2.organisationUnitModule().organisationUnits().one().blockingGet()!!
        val coc = d2.categoryModule().categoryOptionCombos()
            .byCategoryComboUid().eq(dataSetElement.categoryCombo()!!.uid())
            .one().blockingGet()!!

        d2.dataValueModule().dataValues()
            .value(
                period.periodId()!!,
                orgunit.uid(),
                dataSetElement.dataElement().uid(),
                coc.uid(),
                coc.uid(),
                dataSet.uid(),
            )
            .blockingSet("45")
    }

    private fun loginAndDeleteAccount(username: String, password: String, server: Dhis2MockServer) {
        if (d2.userModule().blockingIsLogged()) {
            d2.userModule().blockingLogOut()
        }
        server.enqueueLoginResponses()
        d2.userModule().blockingLogIn(username, password, server.baseEndpoint)
        d2.userModule().accountManager().blockingDeleteCurrentAccount()
    }

    companion object {
        private val PAST = Instant.parse("2019-01-01T00:00:00Z")

        @JvmStatic
        @BeforeClass
        fun setUpTestClass() {
            setUpClass()
        }
    }
}
