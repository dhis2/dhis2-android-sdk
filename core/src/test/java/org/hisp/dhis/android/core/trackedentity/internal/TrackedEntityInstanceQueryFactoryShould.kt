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
package org.hisp.dhis.android.core.trackedentity.internal

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.hisp.dhis.android.core.arch.repositories.filters.internal.StringFilterConnector
import org.hisp.dhis.android.core.common.ObjectWithUid
import org.hisp.dhis.android.core.organisationunit.OrganisationUnitMode
import org.hisp.dhis.android.core.organisationunit.OrganisationUnitProgramLink
import org.hisp.dhis.android.core.organisationunit.internal.OrganisationUnitProgramLinkStore
import org.hisp.dhis.android.core.organisationunit.internal.OrganisationUnitStore
import org.hisp.dhis.android.core.program.internal.ProgramDataDownloadParams
import org.hisp.dhis.android.core.program.internal.ProgramStore
import org.hisp.dhis.android.core.programstageworkinglist.ProgramStageWorkingList
import org.hisp.dhis.android.core.programstageworkinglist.ProgramStageWorkingListCollectionRepository
import org.hisp.dhis.android.core.settings.DownloadPeriod
import org.hisp.dhis.android.core.settings.ProgramSetting
import org.hisp.dhis.android.core.settings.ProgramSettings
import org.hisp.dhis.android.core.settings.ProgramSettingsObjectRepository
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstanceFilter
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstanceFilterCollectionRepository
import org.hisp.dhis.android.core.tracker.exporter.DownloadOrgunit
import org.hisp.dhis.android.core.tracker.exporter.TrackerEventLimits
import org.hisp.dhis.android.core.user.internal.UserOrganisationUnitLinkStore
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@RunWith(JUnit4::class)
class TrackedEntityInstanceQueryFactoryShould {

    private val userOrganisationUnitLinkStore: UserOrganisationUnitLinkStore = mock()
    private val organisationUnitProgramLinkLinkStore: OrganisationUnitProgramLinkStore = mock()
    private val organisationUnitStore: OrganisationUnitStore = mock()
    private val programStore: ProgramStore = mock()
    private val programSettingsObjectRepository: ProgramSettingsObjectRepository = mock()
    private val programSettings: ProgramSettings = mock()
    private val lastUpdatedManager: TrackedEntityInstanceLastUpdatedManager = mock()

    private val programStageWorkingListObjectRepository: ProgramStageWorkingListCollectionRepository = mock()
    private val connectorWorkingList: StringFilterConnector<ProgramStageWorkingListCollectionRepository> = mock()

    private val teiFilterCollectionRepository: TrackedEntityInstanceFilterCollectionRepository = mock()
    private val connectorTei: StringFilterConnector<TrackedEntityInstanceFilterCollectionRepository> = mock()

    private val p1 = "program1"
    private val p2 = "program2"
    private val p3 = "program3"
    private val w1 = ProgramStageWorkingList.builder()
        .uid("workingList1")
        .program(ObjectWithUid.create(p1))
        .programStage(ObjectWithUid.create("stage1"))
        .build()

    private val f1 = TrackedEntityInstanceFilter.builder()
        .uid("filter1")
        .program(ObjectWithUid.create(p1))
        .build()

    private val ou1 = "ou1"
    private val ou1c1 = "ou1.1"
    private val ou2 = "ou2"
    private val rootOrgUnits = listOf(ou1, ou2)
    private val captureOrgUnits = listOf(ou1, ou1c1, ou2)
    private val links = listOf(
        OrganisationUnitProgramLink.builder().organisationUnit(ou1c1).program(p1).build(),
        OrganisationUnitProgramLink.builder().organisationUnit(ou1c1).program(p2).build(),
        OrganisationUnitProgramLink.builder().organisationUnit(ou2).program(p2).build(),
    )

    // Object to test
    private lateinit var queryFactory: TrackerQueryBundleFactory

    @Before
    @Throws(Exception::class)
    fun setUp() = runTest {
        whenever(userOrganisationUnitLinkStore.queryRootCaptureOrganisationUnitUids()).thenReturn(rootOrgUnits)
        whenever(userOrganisationUnitLinkStore.queryOrganisationUnitUidsByScope(any()))
            .thenReturn(captureOrgUnits)
        whenever(organisationUnitStore.isLeaf(any())).thenReturn(false)
        whenever(organisationUnitProgramLinkLinkStore.selectWhere(any()))
            .thenReturn(links)
        whenever(programStore.getUidsByProgramType(any())).thenReturn(
            listOf(p1, p2, p3),
        )
        whenever(programSettingsObjectRepository.getInternal()).thenReturn(programSettings)

        whenever(programStageWorkingListObjectRepository.byUid()).thenReturn(connectorWorkingList)
        whenever(connectorWorkingList.`in`(null)).thenReturn(programStageWorkingListObjectRepository)
        whenever(programStageWorkingListObjectRepository.blockingGet()).thenReturn(emptyList())

        whenever(teiFilterCollectionRepository.byUid()).thenReturn(connectorTei)
        whenever(connectorTei.`in`(null)).thenReturn(teiFilterCollectionRepository)
        whenever(teiFilterCollectionRepository.blockingGet()).thenReturn(emptyList())

        val commonHelper = TrackerQueryFactoryCommonHelper(
            organisationUnitStore,
            userOrganisationUnitLinkStore,
            organisationUnitProgramLinkLinkStore,
        )
        queryFactory = TrackerQueryBundleFactory(
            programStore,
            programSettingsObjectRepository,
            lastUpdatedManager,
            commonHelper,
            programStageWorkingListObjectRepository,
            teiFilterCollectionRepository,
        )
    }

    @Test
    fun create_a_single_bundle_when_global() = runTest {
        val params = ProgramDataDownloadParams()
        val queries = queryFactory.getQueries(params)
        assertThat(queries.size).isEqualTo(1)
        val query = queries[0]
        assertThat(query.orgUnits)
            .isEqualTo(rootOrgUnits.map { DownloadOrgunit(it, resolvedOuMode = OrganisationUnitMode.DESCENDANTS) })
        assertThat(query.commonParams.ouMode).isEqualTo(OrganisationUnitMode.DESCENDANTS)
        assertThat(query.commonParams.program).isNull()
    }

    @Test
    fun get_enrollment_date_value_if_defined() = runTest {
        val params = ProgramDataDownloadParams()

        val settings = ProgramSetting.builder().uid(p1).enrollmentDateDownload(DownloadPeriod.LAST_3_MONTHS).build()
        whenever(programSettings.specificSettings()).thenReturn(mapOf(p1 to settings))

        val queries = queryFactory.getQueries(params)
        assertThat(queries.size).isEqualTo(2)
        for (query in queries) {
            if (query.commonParams.program != null) {
                assertThat(query.commonParams.program).isEqualTo(p1)
                assertThat(query.commonParams.startDate).isNotNull()
            }
        }
    }

    @Test
    fun single_query_if_program_provided_by_user() = runTest {
        val params = ProgramDataDownloadParams(
            limit = 5000,
            program = p1,
        )
        val queries = queryFactory.getQueries(params)
        assertThat(queries.size).isEqualTo(1)
        for (query in queries) {
            assertThat(query.commonParams.program).isEqualTo(p1)
            assertThat(query.commonParams.limit).isEqualTo(5000)
        }
    }

    @Test
    fun single_query_if_working_list_provided_by_user() = runTest {
        val params = ProgramDataDownloadParams(
            limit = 5000,
            programStageWorkingLists = listOf(w1),
        )
        val queries = queryFactory.getQueries(params)
        assertThat(queries.size).isEqualTo(1)
        val query = queries.first()
        assertThat(query.programStageWorkingLists?.size).isEqualTo(1)
        assertThat(query.programStageWorkingLists?.first()).isEqualTo(w1)
    }

    @Test
    fun single_query_if_tei_filter_provided_by_user() = runTest {
        val params = ProgramDataDownloadParams(
            limit = 5000,
            trackedEntityInstanceFilters = listOf(f1),
        )
        val queries = queryFactory.getQueries(params)
        assertThat(queries.size).isEqualTo(1)
        val query = queries.first()
        assertThat(query.trackedEntityInstanceFilters?.size).isEqualTo(1)
        assertThat(query.trackedEntityInstanceFilters?.first()).isEqualTo(f1)
    }

    @Test
    fun apply_user_defined_limit_only_to_global_if_no_program() = runTest {
        val params = ProgramDataDownloadParams(
            limit = 5000,
        )

        val settings = ProgramSetting.builder().uid(p1).teiDownload(100).build()
        whenever(programSettings.specificSettings()).thenReturn(mapOf(p1 to settings))

        val queries = queryFactory.getQueries(params)
        assertThat(queries.size).isEqualTo(2)
        for (query in queries) {
            if (query.commonParams.program != null) {
                assertThat(query.commonParams.program).isEqualTo(p1)
                assertThat(query.commonParams.limit).isEqualTo(100)
            } else {
                assertThat(query.commonParams.limit).isEqualTo(4800)
            }
        }
    }

    @Test
    fun take_each_event_limit_from_the_user_before_the_program_and_global_settings() = runTest {
        val params = ProgramDataDownloadParams(program = p1, repeatableEventsDownload = 5)
        val specific = ProgramSetting.builder().uid(p1).repeatableEventsDownload(2).build()
        val global = ProgramSetting.builder().repeatableEventDateDownload(DownloadPeriod.LAST_MONTH).build()
        whenever(programSettings.specificSettings()).thenReturn(mapOf(p1 to specific))
        whenever(programSettings.globalSettings()).thenReturn(global)

        val eventLimits = queryFactory.getQueries(params).single().commonParams.eventLimits

        assertThat(eventLimits).containsExactly(p1, TrackerEventLimits(5, DownloadPeriod.LAST_MONTH))
    }

    @Test
    fun ignore_negative_event_counts_of_the_settings() = runTest {
        val params = ProgramDataDownloadParams(program = p1)
        val specific = ProgramSetting.builder().uid(p1).repeatableEventsDownload(-1).build()
        val global = ProgramSetting.builder().repeatableEventsDownload(3).build()
        whenever(programSettings.specificSettings()).thenReturn(mapOf(p1 to specific))
        whenever(programSettings.globalSettings()).thenReturn(global)

        val eventLimits = queryFactory.getQueries(params).single().commonParams.eventLimits

        assertThat(eventLimits).containsExactly(p1, TrackerEventLimits(3, null))
    }

    @Test
    fun single_query_if_tei_provided_by_user() = runTest {
        val params = ProgramDataDownloadParams(
            uids = listOf("tei_uid"),
        )

        val queries = queryFactory.getQueries(params)
        assertThat(queries.size).isEqualTo(1)
    }
}
