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
package org.hisp.dhis.android.core.tracker.exporter

import androidx.room3.RoomRawQuery
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.hisp.dhis.android.core.arch.api.executors.internal.CoroutineAPICallExecutorMock
import org.hisp.dhis.android.core.arch.api.payload.internal.Payload
import org.hisp.dhis.android.core.arch.db.access.DatabaseAdapter
import org.hisp.dhis.android.core.arch.db.access.internal.AppDatabase
import org.hisp.dhis.android.core.enrollment.Enrollment
import org.hisp.dhis.android.core.event.Event
import org.hisp.dhis.android.core.fileresource.internal.FileResourceDownloadCall
import org.hisp.dhis.android.core.fileresource.internal.FileResourceDownloadParams
import org.hisp.dhis.android.core.organisationunit.OrganisationUnit
import org.hisp.dhis.android.core.organisationunit.OrganisationUnitMode
import org.hisp.dhis.android.core.organisationunit.internal.OrganisationUnitNetworkHandler
import org.hisp.dhis.android.core.organisationunit.internal.OrganisationUnitStore
import org.hisp.dhis.android.core.program.internal.ProgramDataDownloadParams
import org.hisp.dhis.android.core.relationship.internal.RelationshipDownloadAndPersistCallFactory
import org.hisp.dhis.android.core.systeminfo.SystemInfo
import org.hisp.dhis.android.core.systeminfo.internal.SystemInfoModuleDownloader
import org.hisp.dhis.android.core.trackedentity.TrackedEntityAttributeValue
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstance
import org.hisp.dhis.android.core.trackedentity.internal.SelectiveEventDownloader
import org.hisp.dhis.android.core.trackedentity.internal.TrackedEntityEndpointCallFactory
import org.hisp.dhis.android.core.trackedentity.internal.TrackedEntityInstanceDownloadCall
import org.hisp.dhis.android.core.trackedentity.internal.TrackedEntityInstanceLastUpdatedManager
import org.hisp.dhis.android.core.trackedentity.internal.TrackedEntityInstancePersistenceCallFactory
import org.hisp.dhis.android.core.trackedentity.internal.TrackerParentCallFactory
import org.hisp.dhis.android.core.trackedentity.internal.TrackerQueryBundle
import org.hisp.dhis.android.core.trackedentity.internal.TrackerQueryBundleFactory
import org.hisp.dhis.android.core.trackedentity.internal.TrackerQueryCommonParams
import org.hisp.dhis.android.core.trackedentity.search.TrackedEntityInstanceQueryCollectionRepository
import org.hisp.dhis.android.core.tracker.importer.internal.TrackerImporterBreakTheGlassHelper
import org.hisp.dhis.android.core.user.internal.UserOrganisationUnitLinkStore
import org.hisp.dhis.android.network.common.PayloadJson
import org.hisp.dhis.android.persistence.common.daos.D2Dao
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date
import kotlin.math.min

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(JUnit4::class)
class TrackerDownloadCallShould {

    private val userOrganisationUnitLinkStore: UserOrganisationUnitLinkStore = mock()
    private val systemInfoModuleDownloader: SystemInfoModuleDownloader = mock()
    private val systemInfo: SystemInfo = mock()
    private val relationshipDownloadAndPersistCallFactory: RelationshipDownloadAndPersistCallFactory = mock()
    private val coroutineAPICallExecutor = CoroutineAPICallExecutorMock()
    private val organisationUnitStore: OrganisationUnitStore = mock()
    private val organisationUnitNetworkHandler: OrganisationUnitNetworkHandler = mock()
    private val databaseAdapter: DatabaseAdapter = mock()
    private val appDatabase: AppDatabase = mock()
    private val d2Dao: D2Dao = mock()
    private val fileResourceDownloadCall: FileResourceDownloadCall = mock()
    private val queryFactory: TrackerQueryBundleFactory = mock()
    private val trackerCallFactory: TrackerParentCallFactory = mock()
    private val persistenceCallFactory: TrackedEntityInstancePersistenceCallFactory = mock()
    private val lastUpdatedManager: TrackedEntityInstanceLastUpdatedManager = mock()
    private val teiQueryCollectionRepository: TrackedEntityInstanceQueryCollectionRepository = mock()
    private val breakTheGlassHelper: TrackerImporterBreakTheGlassHelper = mock()
    private val selectiveEventDownloader: SelectiveEventDownloader = mock()

    private lateinit var call: TrackedEntityInstanceDownloadCall

    @Before
    fun setUp() = runTest {
        whenever(databaseAdapter.getCurrentDatabase()).doReturn(appDatabase)
        whenever(appDatabase.d2Dao()).doReturn(d2Dao)
        whenever(userOrganisationUnitLinkStore.count()).doReturn(1)
        whenever(queryFactory.getQueries(any())).doReturn(emptyList())
        whenever(systemInfoModuleDownloader.downloadAndReturn()).doReturn(systemInfo)
        whenever(systemInfo.serverDate).doReturn(Date())
        whenever(selectiveEventDownloader.eventsMode(anyOrNull(), anyOrNull())).doReturn(TrackerEventsMode.FULL)
        whenever(selectiveEventDownloader.uidsWithIndex(anyOrNull(), anyOrNull(), any())).doReturn(emptySet())

        call =TrackedEntityInstanceDownloadCall(
            userOrganisationUnitLinkStore,
            systemInfoModuleDownloader,
            relationshipDownloadAndPersistCallFactory,
            coroutineAPICallExecutor,
            organisationUnitStore,
            organisationUnitNetworkHandler,
            databaseAdapter,
            fileResourceDownloadCall,
            queryFactory,
            trackerCallFactory,
            persistenceCallFactory,
            lastUpdatedManager,
            teiQueryCollectionRepository,
            breakTheGlassHelper,
            selectiveEventDownloader,
        )
    }

    @Test
    fun download_missing_org_units_when_query_returns_uids() = runTest {
        val missingOrgUnitUid = "missingOrgUnit1"
        val orgUnit = OrganisationUnit.builder().uid(missingOrgUnitUid).build()
        val payload: Payload<OrganisationUnit> = mock()

        whenever(d2Dao.stringListRawQuery(any<RoomRawQuery>()))
            .doReturn(listOf(missingOrgUnitUid))
        whenever(organisationUnitNetworkHandler.getOrganisationUnitsByUid(setOf(missingOrgUnitUid)))
            .doReturn(payload)
        whenever(payload.items).doReturn(listOf(orgUnit))

        val params = ProgramDataDownloadParams()
        call.download(params).toList()

        verify(organisationUnitNetworkHandler).getOrganisationUnitsByUid(setOf(missingOrgUnitUid))
        verify(organisationUnitStore).updateOrInsert(listOf(orgUnit))
    }

    @Test
    fun not_call_network_when_no_missing_org_units() = runTest {
        whenever(d2Dao.stringListRawQuery(any<RoomRawQuery>()))
            .doReturn(emptyList())

        val params = ProgramDataDownloadParams()
        call.download(params).toList()

        verify(organisationUnitNetworkHandler, never()).getOrganisationUnitsByUid(any())
        verify(organisationUnitStore, never()).updateOrInsert(any<Collection<OrganisationUnit>>())
    }

    @Test
    fun download_multiple_missing_org_units() = runTest {
        val missingUids = listOf("orgUnit1", "orgUnit2", "orgUnit3")
        val orgUnits = missingUids.map { OrganisationUnit.builder().uid(it).build() }
        val payload: Payload<OrganisationUnit> = mock()

        whenever(d2Dao.stringListRawQuery(any<RoomRawQuery>()))
            .doReturn(missingUids)
        whenever(organisationUnitNetworkHandler.getOrganisationUnitsByUid(missingUids.toSet()))
            .doReturn(payload)
        whenever(payload.items).doReturn(orgUnits)

        val params = ProgramDataDownloadParams()
        call.download(params).toList()

        verify(organisationUnitNetworkHandler).getOrganisationUnitsByUid(missingUids.toSet())
        verify(organisationUnitStore).updateOrInsert(orgUnits)
    }

    @Test
    fun emit_progress_after_downloading_missing_org_units() = runTest {
        whenever(d2Dao.stringListRawQuery(any<RoomRawQuery>()))
            .doReturn(emptyList())

        val params = ProgramDataDownloadParams()
        val progressList = call.download(params).toList()

        assertThat(progressList).isNotEmpty()
        assertThat(progressList.last().isComplete).isTrue()
    }

    @Test
    fun download_file_resources_of_each_page_scoped_to_its_program_when_enabled() = runTest {
        val teiUids = givenASinglePageOfTeis(program = "program1")

        call.download(ProgramDataDownloadParams(downloadFileResources = true)).toList()

        val captor = argumentCaptor<FileResourceDownloadParams>()
        verify(fileResourceDownloadCall).downloadTrackerFileResources(captor.capture())

        val params = captor.firstValue
        assertThat(params.trackedEntityUids).containsExactlyElementsIn(teiUids)
        assertThat(params.programUids).containsExactly("program1")
        // Scoped to the attributes of the payload, so the files of other programs are left to their own sync.
        assertThat(params.trackedEntityAttributeUids).containsExactly("attribute1", "attribute2")
    }

    @Test
    fun download_system_info_once_when_downloading_by_program() = runTest {
        givenASinglePageOfTeis(program = "program1")

        call.download(ProgramDataDownloadParams()).toList()

        verify(systemInfoModuleDownloader, times(1)).downloadAndReturn()
        verify(lastUpdatedManager).update(any(), any())
    }

    @Test
    fun not_download_system_info_when_downloading_by_uid() = runTest {
        val commonParams = TrackerQueryCommonParams(
            uids = listOf("tei1"),
            programs = emptyList(),
            program = null,
            startDate = null,
            hasLimitByOrgUnit = false,
            ouMode = OrganisationUnitMode.DESCENDANTS,
            orgUnitsBeforeDivision = emptyList(),
            limit = ProgramDataDownloadParams.DEFAULT_LIMIT,
        )
        val bundle = TrackerQueryBundle(commonParams, emptyList(), null, null, null)

        whenever(queryFactory.getQueries(any())).doReturn(listOf(bundle))
        whenever(d2Dao.stringListRawQuery(any<RoomRawQuery>())).doReturn(emptyList())

        val endpointCallFactory: TrackedEntityEndpointCallFactory = mock()
        whenever(trackerCallFactory.getTrackedEntityCall()).doReturn(endpointCallFactory)
        val payload: Payload<TrackedEntityInstance> = mock()
        whenever(payload.items).doReturn(emptyList())
        whenever(endpointCallFactory.getCollectionCall(any())).doReturn(payload)

        call.download(ProgramDataDownloadParams()).toList()

        verify(systemInfoModuleDownloader, never()).downloadAndReturn()
        verify(lastUpdatedManager, never()).update(any(), any())
    }

    @Test
    fun download_by_uid_with_the_index_only_the_tracked_entities_selected_for_it() = runTest {
        val endpointCallFactory = givenUidDownload(listOf("tei1", "tei2"))
        whenever(selectiveEventDownloader.uidsWithIndex(anyOrNull(), anyOrNull(), any())).doReturn(setOf("tei1"))
        whenever(endpointCallFactory.getCollectionCall(any())).doReturn(PayloadJson(listOf(tei("tei1"))))
        whenever(endpointCallFactory.getEntityCall(eq("tei2"), any())).doReturn(tei("tei2"))

        call.download(ProgramDataDownloadParams()).toList()

        val collectionQuery = argumentCaptor<TrackerAPIQuery>()
        verify(endpointCallFactory).getCollectionCall(collectionQuery.capture())
        assertThat(collectionQuery.firstValue.uids).containsExactly("tei1")
        assertThat(collectionQuery.firstValue.eventsMode).isEqualTo(TrackerEventsMode.INDEX)
        val persistQuery = argumentCaptor<TrackerAPIQuery>()
        verify(selectiveEventDownloader).persist(eq(listOf(tei("tei1"))), any(), any(), persistQuery.capture())
        assertThat(persistQuery.firstValue.eventsMode).isEqualTo(TrackerEventsMode.INDEX)
        verify(persistenceCallFactory).persistTEIs(eq(listOf(tei("tei2"))), any(), any())
    }

    @Test
    fun download_by_uid_from_the_single_endpoint_the_tracked_entities_missing_from_the_index() = runTest {
        val endpointCallFactory = givenUidDownload(listOf("tei1"))
        whenever(selectiveEventDownloader.uidsWithIndex(anyOrNull(), anyOrNull(), any())).doReturn(setOf("tei1"))
        whenever(endpointCallFactory.getCollectionCall(any())).doReturn(PayloadJson(emptyList()))
        whenever(endpointCallFactory.getEntityCall(eq("tei1"), any())).doReturn(tei("tei1"))

        call.download(ProgramDataDownloadParams()).toList()

        verify(selectiveEventDownloader, never()).persist(any(), any(), any(), any())
        verify(persistenceCallFactory).persistTEIs(eq(listOf(tei("tei1"))), any(), any())
    }

    private suspend fun givenUidDownload(uids: List<String>): TrackedEntityEndpointCallFactory {
        val commonParams = TrackerQueryCommonParams(
            uids = uids,
            programs = listOf("program1"),
            program = "program1",
            startDate = null,
            hasLimitByOrgUnit = false,
            ouMode = OrganisationUnitMode.ACCESSIBLE,
            orgUnitsBeforeDivision = emptyList(),
            limit = ProgramDataDownloadParams.DEFAULT_LIMIT,
        )
        whenever(queryFactory.getQueries(any()))
            .doReturn(listOf(TrackerQueryBundle(commonParams, emptyList(), null, null, null)))
        whenever(d2Dao.stringListRawQuery(any<RoomRawQuery>())).doReturn(emptyList())
        val endpointCallFactory: TrackedEntityEndpointCallFactory = mock()
        whenever(trackerCallFactory.getTrackedEntityCall()).doReturn(endpointCallFactory)
        return endpointCallFactory
    }

    private fun tei(uid: String): TrackedEntityInstance = TrackedEntityInstance.builder().uid(uid).build()

    @Test
    fun not_download_system_info_when_there_is_nothing_to_download() = runTest {
        whenever(d2Dao.stringListRawQuery(any<RoomRawQuery>())).doReturn(emptyList())

        call.download(ProgramDataDownloadParams()).toList()

        verify(systemInfoModuleDownloader, never()).downloadAndReturn()
    }

    @Test
    fun not_download_file_resources_when_disabled() = runTest {
        givenASinglePageOfTeis(program = "program1")

        call.download(ProgramDataDownloadParams()).toList()

        verify(fileResourceDownloadCall, never()).downloadTrackerFileResources(any())
    }

    private suspend fun givenASinglePageOfTeis(program: String): List<String> {
        val orgUnitUid = "orgUnit1"
        val commonParams = TrackerQueryCommonParams(
            uids = emptyList(),
            programs = listOf(program),
            program = null,
            startDate = null,
            hasLimitByOrgUnit = false,
            ouMode = OrganisationUnitMode.DESCENDANTS,
            orgUnitsBeforeDivision = listOf(orgUnitUid),
            limit = ProgramDataDownloadParams.DEFAULT_LIMIT,
        )
        val bundle = TrackerQueryBundle(
            commonParams,
            listOf(DownloadOrgunit(orgUnitUid, resolvedOuMode = OrganisationUnitMode.DESCENDANTS)),
            null,
            null,
            null,
        )

        whenever(queryFactory.getQueries(any())).doReturn(listOf(bundle))
        whenever(d2Dao.stringListRawQuery(any<RoomRawQuery>())).doReturn(emptyList())

        val endpointCallFactory: TrackedEntityEndpointCallFactory = mock()
        whenever(trackerCallFactory.getTrackedEntityCall()).doReturn(endpointCallFactory)

        val teiUids = listOf("tei1", "tei2")
        val attributesByTei = mapOf(
            "tei1" to listOf("attribute1"),
            "tei2" to listOf("attribute1", "attribute2"),
        )
        val teis = teiUids.map { teiUid ->
            TrackedEntityInstance.builder()
                .uid(teiUid)
                .trackedEntityAttributeValues(
                    attributesByTei.getValue(teiUid).map { attributeUid ->
                        TrackedEntityAttributeValue.builder()
                            .trackedEntityAttribute(attributeUid)
                            .trackedEntityInstance(teiUid)
                            .value("fileResource-$teiUid-$attributeUid")
                            .build()
                    },
                )
                .build()
        }
        val payload: Payload<TrackedEntityInstance> = mock()
        whenever(payload.items).doReturn(teis)
        whenever(endpointCallFactory.getCollectionCall(any())).doReturn(payload)

        return teiUids
    }

    @Test
    fun not_download_the_same_program_more_than_once_when_it_is_exhausted() = runTest {
        val programUids = listOf("program1", "program2", "program3")
        val orgUnitUid = "orgUnit1"

        val commonParams = TrackerQueryCommonParams(
            uids = emptyList(),
            programs = programUids,
            program = null,
            startDate = null,
            hasLimitByOrgUnit = false,
            ouMode = OrganisationUnitMode.DESCENDANTS,
            orgUnitsBeforeDivision = listOf(orgUnitUid),
            limit = ProgramDataDownloadParams.DEFAULT_LIMIT,
        )
        val bundle = TrackerQueryBundle(
            commonParams = commonParams,
            orgUnits = listOf(DownloadOrgunit(orgUnitUid, resolvedOuMode = OrganisationUnitMode.DESCENDANTS)),
            null,
            null,
            null,
        )

        whenever(queryFactory.getQueries(any())).doReturn(listOf(bundle))
        whenever(d2Dao.stringListRawQuery(any<RoomRawQuery>())).doReturn(emptyList())

        val endpointCallFactory: TrackedEntityEndpointCallFactory = mock()
        whenever(trackerCallFactory.getTrackedEntityCall()).doReturn(endpointCallFactory)

        // Each program has fewer TEIs than the page size, so it is exhausted in its first page
        // and should not be queried again in subsequent bundle iterations.
        val payload: Payload<TrackedEntityInstance> = mock()
        val teis = (1..6).map { mock<TrackedEntityInstance>() }
        whenever(payload.items).doReturn(teis)
        whenever(endpointCallFactory.getCollectionCall(any())).doReturn(payload)

        call.download(ProgramDataDownloadParams()).toList()

        val captor = argumentCaptor<TrackerAPIQuery>()
        verify(endpointCallFactory, times(programUids.size)).getCollectionCall(captor.capture())

        val downloadedPrograms = captor.allValues.map { it.commonParams.program }
        assertThat(downloadedPrograms).containsExactlyElementsIn(programUids)
    }

    @Test
    fun download_the_tracked_entities_without_events_in_pages_of_500() = runTest {
        whenever(selectiveEventDownloader.eventsMode(anyOrNull(), anyOrNull())).doReturn(TrackerEventsMode.NONE)
        val pages = givenTeis(total = 20, eventsPerTei = 0)

        call.download(ProgramDataDownloadParams()).toList()

        assertThat(pages).containsExactly(1 to 500)
    }

    @Test
    fun grow_the_index_pages_when_the_tracked_entities_have_few_events() = runTest {
        whenever(selectiveEventDownloader.eventsMode(anyOrNull(), anyOrNull())).doReturn(TrackerEventsMode.INDEX)
        val pages = givenTeis(total = 300, eventsPerTei = 1)

        call.download(ProgramDataDownloadParams()).toList()

        assertThat(pages).containsExactly(1 to 50, 2 to 50, 2 to 100, 2 to 200).inOrder()
    }

    @Test
    fun shrink_the_index_pages_when_the_tracked_entities_have_many_events() = runTest {
        whenever(selectiveEventDownloader.eventsMode(anyOrNull(), anyOrNull())).doReturn(TrackerEventsMode.INDEX)
        val pages = givenTeis(total = 80, eventsPerTei = 1000)

        call.download(ProgramDataDownloadParams()).toList()

        assertThat(pages).containsExactly(1 to 50, 3 to 25, 4 to 25).inOrder()
    }

    /**
     * [total] tracked entities of one program, served by page. Returns the (page, pageSize) of each request.
     */
    private suspend fun givenTeis(total: Int, eventsPerTei: Int): List<Pair<Int, Int>> {
        val orgUnitUid = "orgUnit1"
        val commonParams = TrackerQueryCommonParams(
            uids = emptyList(),
            programs = listOf("program1"),
            program = null,
            startDate = null,
            hasLimitByOrgUnit = false,
            ouMode = OrganisationUnitMode.DESCENDANTS,
            orgUnitsBeforeDivision = listOf(orgUnitUid),
            limit = ProgramDataDownloadParams.DEFAULT_LIMIT,
        )
        val bundle = TrackerQueryBundle(
            commonParams,
            listOf(DownloadOrgunit(orgUnitUid, resolvedOuMode = OrganisationUnitMode.DESCENDANTS)),
            null,
            null,
            null,
        )
        whenever(queryFactory.getQueries(any())).doReturn(listOf(bundle))
        whenever(d2Dao.stringListRawQuery(any<RoomRawQuery>())).doReturn(emptyList())
        val endpointCallFactory: TrackedEntityEndpointCallFactory = mock()
        whenever(trackerCallFactory.getTrackedEntityCall()).doReturn(endpointCallFactory)

        val events = List(eventsPerTei) { Event.builder().uid("event$it").build() }
        val pages = mutableListOf<Pair<Int, Int>>()
        whenever(endpointCallFactory.getCollectionCall(any())).thenAnswer { invocation ->
            val query = invocation.getArgument<TrackerAPIQuery>(0)
            pages += query.page to query.pageSize
            val teis = ((query.page - 1) * query.pageSize until min(query.page * query.pageSize, total)).map { i ->
                val enrollment = Enrollment.builder()
                    .uid("enrollment$i")
                    .attributeOptionCombo("aoc")
                    .events(events)
                    .build()
                TrackedEntityInstance.builder().uid("tei$i").enrollments(listOf(enrollment)).build()
            }
            PayloadJson(teis)
        }
        return pages
    }
}
