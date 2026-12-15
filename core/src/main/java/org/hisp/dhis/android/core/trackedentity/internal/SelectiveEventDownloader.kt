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

import org.hisp.dhis.android.core.arch.api.executors.internal.CoroutineAPICallExecutor
import org.hisp.dhis.android.core.arch.db.access.DatabaseAdapter
import org.hisp.dhis.android.core.arch.handlers.internal.IdentifiableDataHandlerParams
import org.hisp.dhis.android.core.common.DataColumns
import org.hisp.dhis.android.core.common.IdentifiableColumns
import org.hisp.dhis.android.core.common.State
import org.hisp.dhis.android.core.enrollment.Enrollment
import org.hisp.dhis.android.core.enrollment.internal.EnrollmentHandler
import org.hisp.dhis.android.core.enrollment.internal.EnrollmentStore
import org.hisp.dhis.android.core.event.Event
import org.hisp.dhis.android.core.event.EventStatus
import org.hisp.dhis.android.core.event.internal.EventHandler
import org.hisp.dhis.android.core.event.internal.EventStore
import org.hisp.dhis.android.core.program.internal.ProgramStageStore
import org.hisp.dhis.android.core.relationship.internal.RelationshipItemRelatives
import org.hisp.dhis.android.core.relationship.internal.RelationshipManager
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstance
import org.hisp.dhis.android.core.tracker.TrackerPostParentCallHelper
import org.hisp.dhis.android.core.tracker.exporter.EventsPage
import org.hisp.dhis.android.core.tracker.exporter.TrackerAPIQuery
import org.hisp.dhis.android.core.tracker.exporter.TrackerEventLimits
import org.hisp.dhis.android.core.tracker.exporter.TrackerEventsMode
import org.hisp.dhis.android.core.tracker.exporter.TrackerExporterNetworkHandler
import org.hisp.dhis.android.persistence.common.querybuilders.WhereClauseBuilder
import org.hisp.dhis.android.persistence.enrollment.EnrollmentTableInfo
import org.hisp.dhis.android.persistence.event.EventTableInfo
import org.hisp.dhis.android.persistence.program.ProgramStageTableInfo
import org.koin.core.annotation.Singleton
import java.util.Date
import kotlin.math.max

/**
 * Downloads the events of the tracked entities apart from them, so that a page of tracked entities with many events
 * does not have to fit in memory and, in the incremental downloads, only new or modified events are downloaded.
 */
@Singleton
@Suppress("LongParameterList", "TooManyFunctions")
internal class SelectiveEventDownloader(
    private val parentCallHelper: TrackerPostParentCallHelper,
    private val enrollmentStore: EnrollmentStore,
    private val eventStore: EventStore,
    private val programStageStore: ProgramStageStore,
    private val databaseAdapter: DatabaseAdapter,
    private val networkHandler: TrackerExporterNetworkHandler,
    private val coroutineAPICallExecutor: CoroutineAPICallExecutor,
    private val persistenceCallFactory: TrackedEntityInstancePersistenceCallFactory,
    private val eventHandler: EventHandler,
    private val relationshipManager: RelationshipManager,
    private val trackedEntityInstanceHandler: TrackedEntityInstanceHandler,
    private val enrollmentHandler: EnrollmentHandler,
) {

    suspend fun eventsMode(program: String?, eventLimits: TrackerEventLimits?): TrackerEventsMode {
        return when {
            program == null || !parentCallHelper.useNewTrackerExporter() -> TrackerEventsMode.FULL
            eventLimits != null -> TrackerEventsMode.INDEX
            enrollmentStore.countWhere(
                WhereClauseBuilder().appendKeyStringValue(EnrollmentTableInfo.Columns.PROGRAM, program).build(),
            ) == 0 -> TrackerEventsMode.NONE
            else -> TrackerEventsMode.INDEX
        }
    }

    suspend fun uidsWithIndex(program: String?, eventLimits: TrackerEventLimits?, teiUids: List<String>): Set<String> {
        return when {
            program == null || !parentCallHelper.useNewTrackerExporter() -> emptySet()
            eventLimits != null -> teiUids.toSet()
            else -> teiUids.chunked(UIDS_PER_STATEMENT).flatMap { chunk ->
                enrollmentStore.selectStringColumnsWhereClause(
                    EnrollmentTableInfo.Columns.TRACKED_ENTITY_INSTANCE,
                    WhereClauseBuilder()
                        .appendKeyStringValue(EnrollmentTableInfo.Columns.PROGRAM, program)
                        .appendInKeyStringValues(EnrollmentTableInfo.Columns.TRACKED_ENTITY_INSTANCE, chunk)
                        .build(),
                )
            }.toSet()
        }
    }

    suspend fun persist(
        items: List<TrackedEntityInstance>,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives,
        query: TrackerAPIQuery,
    ) {
        val program = requireNotNull(query.commonParams.program) { "Events are only downloaded apart by program" }
        val childParams = IdentifiableDataHandlerParams(
            hasAllAttributes = false,
            overwrite = params.overwrite,
            asRelationship = false,
        )
        // Before persisting, while the stored states still tell which ones have local changes
        val enrollments = handleableEnrollments(items, program, params, childParams)

        // The index events are incomplete: they must never reach the EventHandler (it would delete the data values).
        // Without events, the enrollment handler does not run the event orphan cleaner either.
        persistenceCallFactory.persistTEIs(items.map { withoutEvents(it) }, params, relatives)

        if (query.eventsMode == TrackerEventsMode.NONE) {
            downloadAllEvents(program, enrollments.map { it.uid() }, childParams, relatives)
        } else {
            downloadChangedEvents(program, enrollments, childParams, relatives, query.eventLimits)
        }
        refreshMissingOrganisationUnits(enrollments.map { it.uid() })
    }

    /**
     * Enrollments of the [program] that the handlers store: unless overwriting, those with local changes or of tracked
     * entities with local changes are skipped, and so are their events.
     */
    private suspend fun handleableEnrollments(
        items: List<TrackedEntityInstance>,
        program: String,
        params: IdentifiableDataHandlerParams,
        enrollmentParams: IdentifiableDataHandlerParams,
    ): List<Enrollment> {
        val enrollments = trackedEntityInstanceHandler.handleable(items, params)
            .flatMap { it.enrollments().orEmpty() }
            .filter { it.program() == program && it.deleted() != true }
        return enrollmentHandler.handleable(enrollments, enrollmentParams).toList()
    }

    /**
     * Pages through the events of batches of enrollments of up to [MAX_PAGES_PER_BATCH] pages: the server penalizes
     * deep paging. The batches are sized by the events per enrollment of the previous one. Of a batch with more pages,
     * only the enrollments complete in its first page are kept, and the rest goes in smaller batches.
     */
    private suspend fun downloadAllEvents(
        program: String,
        enrollmentUids: List<String>,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives,
        initialBatchSize: Int = ENROLLMENTS_PER_REQUEST,
    ) {
        var remaining = enrollmentUids
        var batchSize = initialBatchSize
        while (remaining.isNotEmpty()) {
            val batch = remaining.take(batchSize)
            val firstPage = getEventsPage(program, batch, page = 1)
            val pageCount = firstPage.pageCount ?: 1
            if (pageCount > MAX_PAGES_PER_BATCH && batch.size > 1) {
                val complete = storeCompleteEnrollments(batch, firstPage, params, relatives)
                remaining = remaining.filterNot { complete.contains(it) }
                batchSize = batchSize(pageCount * EVENTS_PAGE_SIZE, batch.size)
            } else {
                val events = downloadBatch(program, batch, firstPage, params, relatives)
                remaining = remaining.drop(batch.size)
                batchSize = batchSize(events, batch.size)
            }
        }
    }

    /**
     * Stores the events of the enrollments complete in the [firstPage] of the [batch], and returns them. The events
     * come by enrollment: all of them are complete but the last one, which may continue in the next page.
     */
    private suspend fun storeCompleteEnrollments(
        batch: List<String>,
        firstPage: EventsPage,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives,
    ): Set<String> {
        val inBatch = batch.toSet()
        val complete = firstPage.events.mapNotNull { it.enrollment() }
            .filter { inBatch.contains(it) }.distinct().dropLast(1).toSet()
        handleEvents(complete, firstPage.events, params, relatives)
        return complete
    }

    /**
     * Enrollments per batch for [MAX_PAGES_PER_BATCH] pages of events, if they have as many events as the [enrollments]
     * of a batch with [events].
     */
    private fun batchSize(events: Int, enrollments: Int): Int {
        val eventsPerEnrollment = max(1, (events + enrollments - 1) / enrollments)
        return (MAX_PAGES_PER_BATCH * EVENTS_PAGE_SIZE / eventsPerEnrollment).coerceIn(1, ENROLLMENTS_PER_REQUEST)
    }

    /**
     * Stores the [firstPage] of the events of the [batch] and downloads the following ones. Returns how many events the
     * batch has.
     */
    private suspend fun downloadBatch(
        program: String,
        batch: List<String>,
        firstPage: EventsPage,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives,
    ): Int {
        handleEvents(batch, firstPage.events, params, relatives)
        var lastPage = firstPage
        var events = firstPage.events.size
        val pageCount = lastPage.pageCount
        var page = 1
        while (lastPage.events.size == EVENTS_PAGE_SIZE && (pageCount == null || page < pageCount)) {
            lastPage = downloadEventsPage(program, batch, ++page, params, relatives)
            events += lastPage.events.size
        }
        return events
    }

    private suspend fun downloadEventsPage(
        program: String,
        enrollmentUids: List<String>,
        page: Int,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives,
    ): EventsPage {
        val eventsPage = getEventsPage(program, enrollmentUids, page)
        handleEvents(enrollmentUids, eventsPage.events, params, relatives)
        return eventsPage
    }

    private suspend fun getEventsPage(program: String, enrollmentUids: List<String>, page: Int): EventsPage {
        val withRelationships = relationshipManager.isTypeAvailableForEventsOf(program)
        return coroutineAPICallExecutor.wrap(storeError = true) {
            networkHandler.getEventsOfEnrollments(program, enrollmentUids, page, EVENTS_PAGE_SIZE, withRelationships)
        }.getOrThrow()
    }

    /**
     * Stores the [events] of the [enrollmentUids]: a server that ignores the enrollments parameter returns others.
     */
    private suspend fun handleEvents(
        enrollmentUids: Collection<String>,
        events: List<Event>,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives,
    ) {
        val requested = enrollmentUids.toSet()
        eventHandler.handleMany(events.filter { requested.contains(it.enrollment()) }, params, relatives)
    }

    /**
     * Compares the event index of the [enrollments] with the local events: downloads the new or modified ones and
     * deletes the synced ones that are not in the index. With [eventLimits], the new events outside them are stored
     * as [State.PARTIAL] instead; the local ones with data stay complete.
     */
    private suspend fun downloadChangedEvents(
        program: String,
        enrollments: List<Enrollment>,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives,
        eventLimits: TrackerEventLimits?,
    ) {
        val localEvents = localEvents(enrollments.map { it.uid() })
        val limits = eventLimits?.let {
            ProgramEventLimits(it.perProgramStage, it.occurredAfter(), repeatableStages(program))
        }
        val changes = enrollments.map { enrollment ->
            compareWithIndex(program, enrollment, localEvents[enrollment.uid()].orEmpty(), limits, params.overwrite)
        }

        deleteSyncedEvents(changes.flatMap { it.toDelete })
        val partialEvents = changes.flatMap { it.toPartial }
        if (partialEvents.isNotEmpty()) {
            eventStore.updateOrInsert(partialEvents)
        }
        val (wholeEnrollments, rest) = changes.partition { it.wholeEnrollment }
        downloadEvents(
            program,
            wholeEnrollments.associate { it.enrollment to it.toDownload },
            rest.flatMap { it.toDownload },
            params,
            relatives,
        )
    }

    /**
     * What the index of the [enrollment] requires compared with its [local] events: the events to download, the new
     * partial events and the synced events to delete.
     */
    private fun compareWithIndex(
        program: String,
        enrollment: Enrollment,
        local: List<Event>,
        limits: ProgramEventLimits?,
        overwrite: Boolean,
    ): EnrollmentChanges {
        val indexEvents = indexEvents(enrollment, withLimits = limits != null)
        val localByUid = local.associateBy { it.uid() }
        val withinLimits = limits?.let { completeEvents(indexEvents.values, it) } ?: indexEvents.keys
        // Turning a local event with data into a partial one would delete its data
        val (completeEvents, partialEvents) = indexEvents.values.partition {
            withinLimits.contains(it.uid()) || hasData(localByUid[it.uid()])
        }

        val changed = completeEvents.filter { needsDownload(localByUid[it.uid()], it, overwrite) }.map { it.uid() }
        return EnrollmentChanges(
            enrollment = enrollment.uid(),
            toDownload = changed,
            wholeEnrollment = partialEvents.isEmpty() && changed.isNotEmpty() && changed.size == completeEvents.size,
            toPartial = partialEvents.filter { storesPartial(localByUid[it.uid()], it) }
                .map { partialEvent(it, program, enrollment.uid()) },
            toDelete = local
                .filter { DELETABLE_STATES.contains(it.syncState()) && !indexEvents.containsKey(it.uid()) }
                .map { it.uid() },
        )
    }

    /**
     * Events of the index of the [enrollment] that can be stored. Without limits the index lacks the fields of the
     * validity rule, which the event handler applies later.
     */
    private fun indexEvents(enrollment: Enrollment, withLimits: Boolean): Map<String, Event> {
        return enrollment.events().orEmpty()
            .filter { it.deleted() != true && (!withLimits || EventHandler.isValid(it)) }
            .associateBy { it.uid() }
    }

    /**
     * Downloads the [fullEnrollments], whose events are all downloaded, by enrollment (pages hold more events than
     * requests by uid) unless their events fit in one request by uid, and the [eventUids] by uid. An event created
     * after the index arrives complete even if it is outside the limits.
     */
    private suspend fun downloadEvents(
        program: String,
        fullEnrollments: Map<String, List<String>>,
        eventUids: List<String>,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives,
    ) {
        val fullEvents = fullEnrollments.values.sumOf { it.size }
        if (fullEvents > EVENTS_PER_REQUEST) {
            val initialBatchSize = batchSize(fullEvents, fullEnrollments.size)
            downloadAllEvents(program, fullEnrollments.keys.toList(), params, relatives, initialBatchSize)
            downloadEventsByUid(program, eventUids, params, relatives)
        } else {
            downloadEventsByUid(program, eventUids + fullEnrollments.values.flatten(), params, relatives)
        }
    }

    /**
     * Downloads and stores the events with the [uids], [EVENTS_PER_REQUEST] per request.
     */
    private suspend fun downloadEventsByUid(
        program: String,
        uids: List<String>,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives,
    ) {
        val withRelationships = relationshipManager.isTypeAvailableForEventsOf(program)
        uids.chunked(EVENTS_PER_REQUEST).forEach { chunk ->
            val events = coroutineAPICallExecutor.wrap(storeError = true) {
                networkHandler.getEventsByUids(program, chunk, withRelationships)
            }.getOrThrow()
            // A server that ignores the uids parameter returns other events
            val requested = chunk.toSet()
            eventHandler.handleMany(events.filter { requested.contains(it.uid()) }, params, relatives)
        }
    }

    /**
     * Uids of the [events] of an enrollment that are downloaded with their data: all but the events of repeatable
     * stages outside the [limits]. Scheduled and overdue events are always downloaded.
     */
    private fun completeEvents(events: Collection<Event>, limits: ProgramEventLimits): Set<String> {
        val (limited, unlimited) = events.partition {
            limits.repeatableStages.contains(it.programStage()) && !UNLIMITED_STATUSES.contains(it.status())
        }
        val selected = limited.groupBy { it.programStage() }.values.flatMap { selectWithinLimits(it, limits) }
        return (unlimited + selected).mapTo(mutableSetOf()) { it.uid() }
    }

    /**
     * Events of one repeatable stage within the [limits]: those of the period, the most recent first, cut at N. Ties
     * are broken by uid, so that the selection does not depend on the order of the server.
     */
    private fun selectWithinLimits(stageEvents: List<Event>, limits: ProgramEventLimits): List<Event> {
        val occurredAfter = limits.occurredAfter
        val selected = stageEvents
            .filter { event -> occurredAfter == null || eventDate(event)?.before(occurredAfter) == false }
            .sortedWith(compareByDescending<Event> { eventDate(it) }.thenBy { it.uid() })
        return limits.perProgramStage?.let { selected.take(it) } ?: selected
    }

    private fun eventDate(event: Event): Date? = event.eventDate() ?: event.dueDate()

    private suspend fun repeatableStages(program: String): Set<String> {
        val whereClause = WhereClauseBuilder()
            .appendKeyStringValue(ProgramStageTableInfo.Columns.PROGRAM, program)
            .build()
        return programStageStore.selectWhere(whereClause).filter { it.repeatable() == true }.map { it.uid() }.toSet()
    }

    private fun hasData(local: Event?): Boolean {
        return local != null && local.syncState() != State.PARTIAL && local.syncState() != State.RELATIONSHIP
    }

    /**
     * Whether an event outside the limits is stored as partial: it is new or a partial one that changed. Events
     * downloaded as relationship items are kept as they are.
     */
    private fun storesPartial(local: Event?, server: Event): Boolean {
        return when {
            local == null -> true
            local.syncState() == State.PARTIAL -> local.lastUpdated() != server.lastUpdated()
            else -> false
        }
    }

    private fun partialEvent(server: Event, program: String, enrollment: String): Event {
        return server.toBuilder()
            .enrollment(enrollment)
            .program(program)
            .deleted(false)
            .syncState(State.PARTIAL)
            .aggregatedSyncState(State.PARTIAL)
            .build()
    }

    private fun needsDownload(local: Event?, server: Event, overwrite: Boolean): Boolean {
        return when {
            // New events, and those downloaded as relationship items or partial, lack their data values
            local == null || !hasData(local) -> true
            SYNCED_STATES.contains(local.syncState()) -> local.lastUpdated() != server.lastUpdated()
            else -> overwrite
        }
    }

    private suspend fun localEvents(enrollmentUids: List<String>): Map<String, List<Event>> {
        return enrollmentUids.chunked(UIDS_PER_STATEMENT).flatMap { chunk ->
            eventStore.selectWhere(
                WhereClauseBuilder().appendInKeyStringValues(EventTableInfo.Columns.ENROLLMENT, chunk).build(),
            )
        }.groupBy { it.enrollment().orEmpty() }
    }

    private suspend fun deleteSyncedEvents(uids: List<String>) {
        uids.chunked(UIDS_PER_STATEMENT).forEach { chunk ->
            val whereClause = WhereClauseBuilder()
                .appendInKeyStringValues(IdentifiableColumns.UID, chunk)
                .appendInKeyEnumValues(DataColumns.SYNC_STATE, DELETABLE_STATES)
                .build()
            databaseAdapter.delete(EventTableInfo.TABLE_INFO.name(), whereClause)
        }
    }

    /**
     * The org units of the events, like those of the tracked entities and enrollments, must be in the database.
     */
    private suspend fun refreshMissingOrganisationUnits(enrollmentUids: List<String>) {
        val organisationUnits = enrollmentUids.chunked(UIDS_PER_STATEMENT).flatMap { chunk ->
            eventStore.selectStringColumnsWhereClause(
                EventTableInfo.Columns.ORGANISATION_UNIT,
                WhereClauseBuilder().appendInKeyStringValues(EventTableInfo.Columns.ENROLLMENT, chunk).build(),
            )
        }.toSet()
        persistenceCallFactory.refreshOrganisationUnitsIfMissing(organisationUnits)
    }

    private fun withoutEvents(tei: TrackedEntityInstance): TrackedEntityInstance {
        return tei.toBuilder()
            .enrollments(tei.enrollments()?.map { it.toBuilder().events(null).build() })
            .build()
    }

    /**
     * Event limits of a program, with what applying them needs: the start of the period and the repeatable stages.
     */
    private data class ProgramEventLimits(
        val perProgramStage: Int?,
        val occurredAfter: Date?,
        val repeatableStages: Set<String>,
    )

    /**
     * What the index of one enrollment requires compared with its local events.
     */
    private data class EnrollmentChanges(
        val enrollment: String,
        val toDownload: List<String>,
        /** All its events are downloaded and none is partial, so that they can go by enrollment. */
        val wholeEnrollment: Boolean,
        val toPartial: List<Event>,
        val toDelete: List<String>,
    )

    companion object {
        private val SYNCED_STATES = listOf(State.SYNCED, State.SYNCED_VIA_SMS)
        private val DELETABLE_STATES = SYNCED_STATES + State.PARTIAL
        private val UNLIMITED_STATUSES = setOf(EventStatus.SCHEDULE, EventStatus.OVERDUE)

        // 500 uids (~6 KB URL) work, 1000 return HTTP 414
        private const val EVENTS_PER_REQUEST = 300
        // The enrollment uids also go in the URL
        private const val ENROLLMENTS_PER_REQUEST = 300
        // Larger pages are faster but raise the memory peak: about 100 MB with 3000 events of 9 data values
        private const val EVENTS_PAGE_SIZE = 2500
        private const val MAX_PAGES_PER_BATCH = 3
        private const val UIDS_PER_STATEMENT = 500
    }
}
