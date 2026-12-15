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
package org.hisp.dhis.android.core.trackedentity.internal

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.hisp.dhis.android.core.arch.api.executors.internal.CoroutineAPICallExecutorMock
import org.hisp.dhis.android.core.arch.db.access.DatabaseAdapter
import org.hisp.dhis.android.core.arch.handlers.internal.IdentifiableDataHandlerParams
import org.hisp.dhis.android.core.common.State
import org.hisp.dhis.android.core.enrollment.Enrollment
import org.hisp.dhis.android.core.enrollment.internal.EnrollmentHandler
import org.hisp.dhis.android.core.enrollment.internal.EnrollmentStore
import org.hisp.dhis.android.core.event.Event
import org.hisp.dhis.android.core.event.EventStatus
import org.hisp.dhis.android.core.event.internal.EventHandler
import org.hisp.dhis.android.core.event.internal.EventStore
import org.hisp.dhis.android.core.organisationunit.OrganisationUnitMode
import org.hisp.dhis.android.core.program.ProgramStage
import org.hisp.dhis.android.core.program.internal.ProgramStageStore
import org.hisp.dhis.android.core.relationship.internal.RelationshipItemRelatives
import org.hisp.dhis.android.core.relationship.internal.RelationshipManager
import org.hisp.dhis.android.core.relationship.internal.RelationshipManager
import org.hisp.dhis.android.core.settings.DownloadPeriod
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstance
import org.hisp.dhis.android.core.tracker.TrackerPostParentCallHelper
import org.hisp.dhis.android.core.tracker.exporter.EventsPage
import org.hisp.dhis.android.core.tracker.exporter.TrackerAPIQuery
import org.hisp.dhis.android.core.tracker.exporter.TrackerEventLimits
import org.hisp.dhis.android.core.tracker.exporter.TrackerEventsMode
import org.hisp.dhis.android.core.tracker.exporter.TrackerExporterNetworkHandler
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(JUnit4::class)
class SelectiveEventDownloaderShould {

    private val parentCallHelper: TrackerPostParentCallHelper = mock()
    private val enrollmentStore: EnrollmentStore = mock()
    private val eventStore: EventStore = mock()
    private val programStageStore: ProgramStageStore = mock()
    private val databaseAdapter: DatabaseAdapter = mock()
    private val networkHandler: TrackerExporterNetworkHandler = mock()
    private val persistenceCallFactory: TrackedEntityInstancePersistenceCallFactory = mock()
    private val eventHandler: EventHandler = mock()
    private val trackedEntityInstanceHandler: TrackedEntityInstanceHandler = mock()
    private val enrollmentHandler: EnrollmentHandler = mock()
    private val relationshipManager: RelationshipManager = mock()
    private val relatives = RelationshipItemRelatives()

    private val oldDate = Date(1_000)
    private val newDate = Date(2_000)
    private val now = System.currentTimeMillis()

    private lateinit var downloader: SelectiveEventDownloader

    @Before
    fun setUp() = runTest {
        whenever(parentCallHelper.useNewTrackerExporter()).doReturn(true)
        whenever(eventStore.selectStringColumnsWhereClause(any(), any())).doReturn(emptyList())
        whenever(programStageStore.selectWhere(any<String>())).doReturn(
            listOf(stage(REPEATABLE, repeatable = true), stage(NON_REPEATABLE, repeatable = false)),
        )
        // Without relationship types for the events of the program, they are requested without relationships
        whenever(relationshipManager.isTypeAvailableForEventsOf(any())).doReturn(false)
        whenever(trackedEntityInstanceHandler.handleable(any(), any())).thenAnswer {
            it.getArgument<Collection<TrackedEntityInstance>>(0)
        }
        whenever(enrollmentHandler.handleable(any(), any())).thenAnswer { it.getArgument<Collection<Enrollment>>(0) }
        downloader = SelectiveEventDownloader(
            parentCallHelper,
            enrollmentStore,
            eventStore,
            programStageStore,
            databaseAdapter,
            networkHandler,
            CoroutineAPICallExecutorMock(),
            persistenceCallFactory,
            eventHandler,
            trackedEntityInstanceHandler,
            enrollmentHandler,
            relationshipManager,
        )
    }

    @Test
    fun download_events_with_the_tracked_entities_without_program_or_with_the_legacy_exporter() = runTest {
        assertThat(downloader.eventsMode(null, null)).isEqualTo(TrackerEventsMode.FULL)

        whenever(parentCallHelper.useNewTrackerExporter()).doReturn(false)
        assertThat(downloader.eventsMode(PROGRAM, null)).isEqualTo(TrackerEventsMode.FULL)
        assertThat(downloader.eventsMode(PROGRAM, LIMITS)).isEqualTo(TrackerEventsMode.FULL)
    }

    @Test
    fun download_events_apart_without_local_enrollments_of_the_program_and_index_otherwise() = runTest {
        whenever(enrollmentStore.countWhere(any())).doReturn(0)
        assertThat(downloader.eventsMode(PROGRAM, null)).isEqualTo(TrackerEventsMode.NONE)

        whenever(enrollmentStore.countWhere(any())).doReturn(3)
        assertThat(downloader.eventsMode(PROGRAM, null)).isEqualTo(TrackerEventsMode.INDEX)
    }

    @Test
    fun download_the_index_with_event_limits_even_without_local_enrollments() = runTest {
        whenever(enrollmentStore.countWhere(any())).doReturn(0)
        assertThat(downloader.eventsMode(PROGRAM, LIMITS)).isEqualTo(TrackerEventsMode.INDEX)
    }

    @Test
    fun download_the_most_recent_events_of_repeatable_stages_and_keep_the_rest_as_partial() = runTest {
        givenLocalEvents()
        whenever(networkHandler.getEventsByUids(any(), any(), any())).doReturn(emptyList())
        val enrollment = enrollment(
            "e1",
            limited("oldest", daysAgo = 3),
            limited("tiedB", daysAgo = 1),
            limited("newest", daysAgo = 0),
            limited("tiedA", daysAgo = 1),
            limited("scheduled", daysAgo = 5, status = EventStatus.SCHEDULE),
            limited("nonRepeatable", daysAgo = 9, stage = NON_REPEATABLE),
            limited("invalid", daysAgo = null),
        )

        downloader.persist(listOf(tei(enrollment)), params(), relatives, query(TrackerEventsMode.INDEX, LIMITS))

        verify(networkHandler).getEventsByUids(PROGRAM, listOf("newest", "tiedA", "scheduled", "nonRepeatable"), false)
        val partial = upsertedEvents()
        assertThat(partial.map { it.uid() }).containsExactly("oldest", "tiedB")
        assertThat(partial.map { it.syncState() }.toSet()).containsExactly(State.PARTIAL)
        assertThat(partial.map { it.aggregatedSyncState() }.toSet()).containsExactly(State.PARTIAL)
        assertThat(partial.map { it.program() }.toSet()).containsExactly(PROGRAM)
        assertThat(partial.map { it.enrollment() }.toSet()).containsExactly("e1")
    }

    @Test
    fun download_only_the_events_of_repeatable_stages_within_the_period() = runTest {
        givenLocalEvents()
        whenever(networkHandler.getEventsByUids(any(), any(), any())).doReturn(emptyList())
        val enrollment = enrollment("e1", limited("recent", daysAgo = 10), limited("old", daysAgo = 60))
        val limits = TrackerEventLimits(perProgramStage = null, period = DownloadPeriod.LAST_MONTH)

        downloader.persist(listOf(tei(enrollment)), params(), relatives, query(TrackerEventsMode.INDEX, limits))

        verify(networkHandler).getEventsByUids(PROGRAM, listOf("recent"), false)
        assertThat(upsertedEvents().map { it.uid() }).containsExactly("old")
    }

    @Test
    fun keep_local_events_with_data_outside_the_limits_and_complete_partial_events_within_them() = runTest {
        givenLocalEvents(
            limited("synced", daysAgo = 4, syncState = State.SYNCED),
            limited("syncedModified", daysAgo = 4, syncState = State.SYNCED),
            limited("localChanges", daysAgo = 5, syncState = State.TO_UPDATE),
            limited("partialUnchanged", daysAgo = 6, syncState = State.PARTIAL),
            limited("partialBack", daysAgo = 0, syncState = State.PARTIAL),
            limited("partialDeleted", daysAgo = 7, syncState = State.PARTIAL),
        )
        whenever(networkHandler.getEventsByUids(any(), any(), any())).doReturn(emptyList())
        val enrollment = enrollment(
            "e1",
            limited("partialBack", daysAgo = 0),
            limited("newest", daysAgo = 1),
            limited("synced", daysAgo = 4),
            limited("syncedModified", daysAgo = 4).toBuilder().lastUpdated(newDate).build(),
            limited("localChanges", daysAgo = 5),
            limited("partialUnchanged", daysAgo = 6),
        )

        downloader.persist(listOf(tei(enrollment)), params(), relatives, query(TrackerEventsMode.INDEX, LIMITS))

        verify(networkHandler).getEventsByUids(PROGRAM, listOf("partialBack", "newest", "syncedModified"), false)
        val whereClause = argumentCaptor<String>()
        verify(databaseAdapter).delete(eq("Event"), whereClause.capture())
        assertThat(whereClause.firstValue).contains("'partialDeleted'")
        assertThat(whereClause.firstValue).doesNotContain("'synced'")
        assertThat(whereClause.firstValue).doesNotContain("'localChanges'")
        assertThat(whereClause.firstValue).doesNotContain("'partialUnchanged'")
        verify(eventStore, never()).updateOrInsert(any<Collection<Event>>())
    }

    @Test
    fun download_by_uid_with_the_index_with_event_limits_or_local_enrollments_of_the_program() = runTest {
        val uids = listOf("tei1", "tei2")
        assertThat(downloader.uidsWithIndex(null, LIMITS, uids)).isEmpty()
        assertThat(downloader.uidsWithIndex(PROGRAM, LIMITS, uids)).containsExactly("tei1", "tei2")

        whenever(enrollmentStore.selectStringColumnsWhereClause(any(), any())).doReturn(listOf("tei2", "tei2"))
        assertThat(downloader.uidsWithIndex(PROGRAM, null, uids)).containsExactly("tei2")

        whenever(parentCallHelper.useNewTrackerExporter()).doReturn(false)
        assertThat(downloader.uidsWithIndex(PROGRAM, LIMITS, uids)).isEmpty()
    }

    @Test
    fun refresh_the_org_units_of_the_events() = runTest {
        givenLocalEvents()
        whenever(networkHandler.getEventsByUids(any(), any(), any())).doReturn(emptyList())
        whenever(eventStore.selectStringColumnsWhereClause(any(), any())).doReturn(listOf("ou1", "ou1", "ou2"))

        downloader.persist(listOf(tei(enrollment("e1"))), params(), relatives, query(TrackerEventsMode.INDEX))

        verify(persistenceCallFactory).refreshOrganisationUnitsIfMissing(setOf("ou1", "ou2"))
    }

    @Test
    fun persist_the_tracked_entities_without_the_index_events() = runTest {
        givenLocalEvents()
        whenever(networkHandler.getEventsByUids(any(), any(), any())).doReturn(emptyList())
        val tei = tei(enrollment("e1", event("a")))
        downloader.persist(listOf(tei), params(), relatives, query(TrackerEventsMode.INDEX))

        val captor = argumentCaptor<List<TrackedEntityInstance>>()
        verify(persistenceCallFactory).persistTEIs(captor.capture(), any(), any())
        assertThat(captor.firstValue.single().enrollments()!!.single().events()).isNull()
    }

    @Test
    fun download_new_and_modified_events_and_delete_synced_events_missing_from_the_index() = runTest {
        givenLocalEvents(
            event("unchanged", State.SYNCED, oldDate),
            event("modified", State.SYNCED, oldDate),
            event("deletedInServer", State.SYNCED, oldDate),
            event("localChanges", State.TO_UPDATE, oldDate),
            event("relationship", State.RELATIONSHIP, oldDate),
            event("missing", State.SYNCED, oldDate),
            event("toPost", State.TO_POST, oldDate),
        )
        val enrollment = enrollment(
            "e1",
            event("new", lastUpdated = newDate),
            event("unchanged", lastUpdated = oldDate),
            event("modified", lastUpdated = newDate),
            event("deletedInServer", lastUpdated = newDate, deleted = true),
            event("localChanges", lastUpdated = newDate),
            event("relationship", lastUpdated = oldDate),
        )
        whenever(networkHandler.getEventsByUids(any(), any(), any())).doReturn(emptyList())

        downloader.persist(listOf(tei(enrollment)), params(), relatives, query(TrackerEventsMode.INDEX))

        verify(networkHandler).getEventsByUids(PROGRAM, listOf("new", "modified", "relationship"), false)
        val whereClause = argumentCaptor<String>()
        verify(databaseAdapter).delete(eq("Event"), whereClause.capture())
        assertThat(whereClause.firstValue).contains("'deletedInServer'")
        assertThat(whereClause.firstValue).contains("'missing'")
        assertThat(whereClause.firstValue).doesNotContain("'toPost'")
        assertThat(whereClause.firstValue).doesNotContain("'unchanged'")
    }

    @Test
    fun download_events_with_local_changes_when_overwriting() = runTest {
        givenLocalEvents(event("localChanges", State.TO_UPDATE, oldDate))
        whenever(networkHandler.getEventsByUids(any(), any(), any())).doReturn(emptyList())

        val enrollment = enrollment("e1", event("localChanges", lastUpdated = oldDate))
        downloader.persist(listOf(tei(enrollment)), params(overwrite = true), relatives, query(TrackerEventsMode.INDEX))

        verify(networkHandler).getEventsByUids(PROGRAM, listOf("localChanges"), false)
    }

    @Test
    fun ignore_events_that_were_not_requested() = runTest {
        givenLocalEvents()
        whenever(networkHandler.getEventsByUids(any(), any(), any())).doReturn(listOf(event("new"), event("other")))

        val enrollment = enrollment("e1", event("new", lastUpdated = newDate))
        downloader.persist(listOf(tei(enrollment)), params(), relatives, query(TrackerEventsMode.INDEX))

        assertThat(handledEvents().single().map { it.uid() }).containsExactly("new")
    }

    @Test
    fun download_by_enrollment_the_enrollments_whose_events_are_all_downloaded() = runTest {
        givenLocalEvents(event("unchanged", State.SYNCED, oldDate, enrollment = "mixed"))
        whenever(networkHandler.getEventsOfEnrollments(any(), any(), any(), any(), any()))
            .doReturn(EventsPage(emptyList(), 1))
        whenever(networkHandler.getEventsByUids(any(), any(), any())).doReturn(emptyList())
        val full = List(4) { i -> enrollment("e$i", *Array(PAGE_SIZE) { event("e$i-$it", lastUpdated = newDate) }) }
        val mixed = enrollment(
            "mixed",
            event("unchanged", lastUpdated = oldDate),
            event("new", lastUpdated = newDate),
        )

        downloader.persist((full + mixed).map { tei(it) }, params(), relatives, query(TrackerEventsMode.INDEX))

        // The first batch is sized by the events of the index
        verify(networkHandler).getEventsOfEnrollments(PROGRAM, listOf("e0", "e1", "e2"), 1, PAGE_SIZE, false)
        verify(networkHandler).getEventsOfEnrollments(PROGRAM, listOf("e3"), 1, PAGE_SIZE, false)
        verify(networkHandler, times(2)).getEventsOfEnrollments(any(), any(), any(), any(), any())
        verify(networkHandler).getEventsByUids(PROGRAM, listOf("new"), false)
    }

    @Test
    fun download_by_uid_the_enrollments_whose_events_fit_in_one_request() = runTest {
        givenLocalEvents()
        whenever(networkHandler.getEventsByUids(any(), any(), any())).doReturn(emptyList())
        val enrollments = listOf(
            enrollment("e1", event("a", lastUpdated = newDate), event("b", lastUpdated = newDate)),
            enrollment("e2", event("c", lastUpdated = newDate)),
        )

        downloader.persist(enrollments.map { tei(it) }, params(), relatives, query(TrackerEventsMode.INDEX))

        verify(networkHandler).getEventsByUids(PROGRAM, listOf("a", "b", "c"), false)
        verify(networkHandler, never()).getEventsOfEnrollments(any(), any(), any(), any(), any())
    }

    @Test
    fun request_the_event_relationships_if_a_relationship_type_is_available_for_the_events_of_the_program() = runTest {
        givenLocalEvents()
        whenever(relationshipManager.isTypeAvailableForEventsOf(PROGRAM)).doReturn(true)
        whenever(networkHandler.getEventsOfEnrollments(any(), any(), any(), any(), any()))
            .doReturn(EventsPage(emptyList(), 1))
        whenever(networkHandler.getEventsByUids(any(), any(), any())).doReturn(emptyList())

        downloader.persist(listOf(tei(enrollment("e1"))), params(), relatives, query(TrackerEventsMode.NONE))
        val changed = enrollment("e2", event("new", lastUpdated = newDate))
        downloader.persist(listOf(tei(changed)), params(), relatives, query(TrackerEventsMode.INDEX))

        verify(networkHandler).getEventsOfEnrollments(PROGRAM, listOf("e1"), 1, PAGE_SIZE, true)
        verify(networkHandler).getEventsByUids(PROGRAM, listOf("new"), true)
    }

    @Test
    fun skip_the_events_of_the_tracked_entities_and_enrollments_that_the_handlers_skip() = runTest {
        givenLocalEvents()
        whenever(networkHandler.getEventsByUids(any(), any())).doReturn(emptyList())
        val skippedTei = tei(enrollment("ofSkippedTei", event("a", lastUpdated = newDate)))
        val tei = tei(
            enrollment("skipped", event("b", lastUpdated = newDate)),
            enrollment("handled", event("c", lastUpdated = newDate)),
        )
        whenever(trackedEntityInstanceHandler.handleable(any(), any())).doReturn(listOf(tei))
        whenever(enrollmentHandler.handleable(any(), any())).thenAnswer {
            it.getArgument<Collection<Enrollment>>(0).filter { enrollment -> enrollment.uid() != "skipped" }
        }

        downloader.persist(listOf(skippedTei, tei), params(), relatives, query(TrackerEventsMode.INDEX))

        verify(networkHandler).getEventsByUids(PROGRAM, listOf("c"))
    }

    @Test
    fun ignore_deleted_enrollments_and_enrollments_of_other_programs() = runTest {
        val enrollments = listOf(
            enrollment("e1"),
            enrollment("deleted").toBuilder().deleted(true).build(),
            enrollment("other").toBuilder().program("otherProgram").build(),
        )
        whenever(networkHandler.getEventsOfEnrollments(any(), any(), any(), any(), any()))
            .doReturn(EventsPage(emptyList(), 1))

        downloader.persist(listOf(tei(*enrollments.toTypedArray())), params(), relatives, query(TrackerEventsMode.NONE))

        verify(networkHandler).getEventsOfEnrollments(PROGRAM, listOf("e1"), 1, PAGE_SIZE, false)
    }

    @Test
    fun download_the_events_of_a_batch_of_enrollments_in_one_page_when_they_fit() = runTest {
        val events = listOf(event("a", enrollment = "e1"), event("b", enrollment = "e2"), event("c", enrollment = "x"))
        whenever(networkHandler.getEventsOfEnrollments(any(), any(), any(), any(), any()))
            .doReturn(EventsPage(events, 1))

        downloader.persist(
            listOf(tei(enrollment("e1")), tei(enrollment("e2"))),
            params(),
            relatives,
            query(TrackerEventsMode.NONE),
        )

        verify(networkHandler).getEventsOfEnrollments(PROGRAM, listOf("e1", "e2"), 1, PAGE_SIZE, false)
        verify(networkHandler, never()).getEventsOfEnrollments(any(), any(), eq(2), any(), any())
        assertThat(handledEvents().single().map { it.uid() }).containsExactly("a", "b")
    }

    @Test
    fun stop_at_the_last_page_even_if_it_is_full() = runTest {
        whenever(networkHandler.getEventsOfEnrollments(any(), any(), any(), any(), any()))
            .doReturn(EventsPage(fullPage("e1"), 1))

        downloader.persist(listOf(tei(enrollment("e1"))), params(), relatives, query(TrackerEventsMode.NONE))

        verify(networkHandler, times(1)).getEventsOfEnrollments(any(), any(), any(), any(), any())
    }

    @Test
    fun page_through_the_batch_when_it_has_few_pages() = runTest {
        val batch = listOf("e1", "e2")
        whenever(networkHandler.getEventsOfEnrollments(PROGRAM, batch, 1, PAGE_SIZE, false))
            .doReturn(EventsPage(fullPage("e1"), 2))
        whenever(networkHandler.getEventsOfEnrollments(PROGRAM, batch, 2, PAGE_SIZE, false))
            .doReturn(EventsPage(listOf(event("last", enrollment = "e2")), null))

        downloader.persist(batch.map { tei(enrollment(it)) }, params(), relatives, query(TrackerEventsMode.NONE))

        verify(networkHandler).getEventsOfEnrollments(PROGRAM, batch, 2, PAGE_SIZE, false)
        verify(networkHandler, never()).getEventsOfEnrollments(PROGRAM, listOf("e1"), 1, PAGE_SIZE, false)
        assertThat(handledEvents(times = 2).flatten()).hasSize(PAGE_SIZE + 1)
    }

    @Test
    fun download_the_batch_again_in_batches_sized_by_its_events_when_it_has_many_pages() = runTest {
        val all = listOf("e1", "e2", "e3", "e4")
        val resized = listOf("e1", "e2", "e3")
        whenever(networkHandler.getEventsOfEnrollments(PROGRAM, all, 1, PAGE_SIZE, false))
            .doReturn(EventsPage(fullPage("e1"), 4))
        whenever(networkHandler.getEventsOfEnrollments(PROGRAM, resized, 1, PAGE_SIZE, false))
            .doReturn(EventsPage(fullPage("e1"), 3))
        whenever(networkHandler.getEventsOfEnrollments(PROGRAM, resized, 2, PAGE_SIZE, false))
            .doReturn(EventsPage(fullPage("e2"), null))
        whenever(networkHandler.getEventsOfEnrollments(PROGRAM, resized, 3, PAGE_SIZE, false))
            .doReturn(EventsPage(listOf(event("x", enrollment = "e3")), null))
        whenever(networkHandler.getEventsOfEnrollments(PROGRAM, listOf("e4"), 1, PAGE_SIZE, false))
            .doReturn(EventsPage(listOf(event("last", enrollment = "e4")), 1))

        downloader.persist(all.map { tei(enrollment(it)) }, params(), relatives, query(TrackerEventsMode.NONE))

        verify(networkHandler, never()).getEventsOfEnrollments(PROGRAM, all, 2, PAGE_SIZE, false)
        verify(networkHandler).getEventsOfEnrollments(PROGRAM, resized, 3, PAGE_SIZE, false)
        verify(networkHandler).getEventsOfEnrollments(PROGRAM, listOf("e4"), 1, PAGE_SIZE, false)
    }

    @Test
    fun keep_the_enrollments_complete_in_the_first_page_of_a_batch_with_many_pages() = runTest {
        val all = listOf("e1", "e2", "e3", "e4")
        val rest = listOf("e2", "e3", "e4")
        val firstPage = List(PAGE_SIZE) { event("ev$it", enrollment = if (it < 10) "e1" else "e2") }
        whenever(networkHandler.getEventsOfEnrollments(PROGRAM, all, 1, PAGE_SIZE, false))
            .doReturn(EventsPage(firstPage, 4))
        whenever(networkHandler.getEventsOfEnrollments(PROGRAM, rest, 1, PAGE_SIZE, false))
            .doReturn(EventsPage(listOf(event("last", enrollment = "e4")), 1))

        downloader.persist(all.map { tei(enrollment(it)) }, params(), relatives, query(TrackerEventsMode.NONE))

        val handled = handledEvents(times = 2)
        assertThat(handled[0]).hasSize(10)
        assertThat(handled[0].map { it.enrollment() }.toSet()).containsExactly("e1")
        assertThat(handled[1].map { it.uid() }).containsExactly("last")
    }

    @Test
    fun download_the_events_of_up_to_300_enrollments_per_request() = runTest {
        val uids = List(302) { "e$it" }
        whenever(networkHandler.getEventsOfEnrollments(any(), any(), any(), any(), any()))
            .doReturn(EventsPage(emptyList(), 1))

        downloader.persist(uids.map { tei(enrollment(it)) }, params(), relatives, query(TrackerEventsMode.NONE))

        verify(networkHandler).getEventsOfEnrollments(PROGRAM, uids.take(300), 1, PAGE_SIZE, false)
        verify(networkHandler).getEventsOfEnrollments(PROGRAM, uids.drop(300), 1, PAGE_SIZE, false)
    }

    private suspend fun givenLocalEvents(vararg events: Event) {
        whenever(eventStore.selectWhere(any<String>())).doReturn(events.toList())
    }

    private suspend fun upsertedEvents(): Collection<Event> {
        val captor = argumentCaptor<Collection<Event>>()
        verify(eventStore).updateOrInsert(captor.capture())
        return captor.firstValue
    }

    private suspend fun handledEvents(times: Int = 1): List<Collection<Event>> {
        val captor = argumentCaptor<Collection<Event>>()
        verify(eventHandler, times(times)).handleMany(captor.capture(), any(), any())
        return captor.allValues
    }

    private fun fullPage(enrollment: String): List<Event> {
        return List(PAGE_SIZE) { event("$enrollment-$it", enrollment = enrollment) }
    }

    private fun event(
        uid: String,
        syncState: State? = null,
        lastUpdated: Date? = null,
        deleted: Boolean? = null,
        enrollment: String = "e1",
    ): Event {
        return Event.builder()
            .uid(uid)
            .enrollment(enrollment)
            .syncState(syncState)
            .lastUpdated(lastUpdated)
            .deleted(deleted)
            .build()
    }

    /**
     * Event of the index with event limits, dated [daysAgo] days ago (no date if null).
     */
    private fun limited(
        uid: String,
        daysAgo: Int?,
        stage: String = REPEATABLE,
        status: EventStatus = EventStatus.COMPLETED,
        syncState: State? = null,
    ): Event {
        val date = daysAgo?.let { Date(now - it * DAY_MILLIS) }
        return event(uid, syncState, lastUpdated = oldDate).toBuilder()
            .programStage(stage)
            .organisationUnit("ou")
            .status(status)
            .eventDate(date.takeIf { status != EventStatus.SCHEDULE })
            .dueDate(date)
            .build()
    }

    private fun stage(uid: String, repeatable: Boolean): ProgramStage {
        return ProgramStage.builder().uid(uid).repeatable(repeatable).build()
    }

    private fun enrollment(uid: String, vararg events: Event): Enrollment {
        return Enrollment.builder()
            .uid(uid)
            .program(PROGRAM)
            .attributeOptionCombo("aoc")
            .events(events.map { it.toBuilder().enrollment(uid).build() })
            .build()
    }

    private fun tei(vararg enrollments: Enrollment): TrackedEntityInstance {
        return TrackedEntityInstance.builder()
            .uid("tei-${enrollments.first().uid()}")
            .enrollments(enrollments.toList())
            .build()
    }

    private fun params(overwrite: Boolean = false): IdentifiableDataHandlerParams {
        return IdentifiableDataHandlerParams(hasAllAttributes = true, overwrite = overwrite, asRelationship = false)
    }

    private fun query(eventsMode: TrackerEventsMode, eventLimits: TrackerEventLimits? = null): TrackerAPIQuery {
        return TrackerAPIQuery(
            commonParams = TrackerQueryCommonParams(
                uids = emptyList(),
                programs = listOf(PROGRAM),
                program = PROGRAM,
                startDate = null,
                hasLimitByOrgUnit = false,
                ouMode = OrganisationUnitMode.DESCENDANTS,
                orgUnitsBeforeDivision = emptyList(),
                limit = 50,
                eventLimits = eventLimits?.let { mapOf(PROGRAM to it) }.orEmpty(),
            ),
            eventsMode = eventsMode,
        )
    }

    companion object {
        private const val PROGRAM = "program"
        private const val PAGE_SIZE = 2500
        private const val REPEATABLE = "repeatable"
        private const val NON_REPEATABLE = "nonRepeatable"
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
        private val LIMITS = TrackerEventLimits(perProgramStage = 2, period = null)
    }
}
