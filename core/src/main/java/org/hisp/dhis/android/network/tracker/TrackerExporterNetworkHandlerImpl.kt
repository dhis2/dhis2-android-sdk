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

package org.hisp.dhis.android.network.tracker

import org.hisp.dhis.android.core.arch.api.HttpServiceClient
import org.hisp.dhis.android.core.arch.api.payload.internal.Payload
import org.hisp.dhis.android.core.category.internal.DefaultCategoryComboManager
import org.hisp.dhis.android.core.enrollment.Enrollment
import org.hisp.dhis.android.core.event.Event
import org.hisp.dhis.android.core.organisationunit.OrganisationUnitMode
import org.hisp.dhis.android.core.relationship.internal.RelationshipItemRelative
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstance
import org.hisp.dhis.android.core.trackedentity.search.TrackedEntityInstanceQueryOnline
import org.hisp.dhis.android.core.trackedentity.search.TrackedEntityInstanceQueryOnlineHelper.Companion.toAPIFilterFormat
import org.hisp.dhis.android.core.trackedentity.search.TrackedEntityInstanceQueryOnlineHelper.Companion.toAPIOrderFormat
import org.hisp.dhis.android.core.trackedentity.search.TrackedEntityInstanceQueryScopeOrderByItem.Companion.DEFAULT_TRACKER_ORDER
import org.hisp.dhis.android.core.tracker.TrackerExporterVersion
import org.hisp.dhis.android.core.tracker.exporter.EventsPage
import org.hisp.dhis.android.core.tracker.exporter.TrackerAPIQuery
import org.hisp.dhis.android.core.tracker.exporter.TrackerEventsMode
import org.hisp.dhis.android.core.tracker.exporter.TrackerExporterNetworkHandler
import org.hisp.dhis.android.core.tracker.exporter.TrackerQueryHelper.getOrgunits
import org.hisp.dhis.android.core.util.simpleDateFormat
import org.hisp.dhis.android.network.common.PayloadJson
import org.koin.core.annotation.Singleton

@Singleton
@Suppress("TooManyFunctions")
internal class TrackerExporterNetworkHandlerImpl(
    httpServiceClient: HttpServiceClient,
    private val parameterManager: TrackerExporterParameterManager,
    private val defaultCategoryComboManager: DefaultCategoryComboManager,
) : TrackerExporterNetworkHandler {
    private val service = TrackerExporterService(httpServiceClient)

    override suspend fun getTrackedEntityCollectionCall(
        query: TrackerAPIQuery,
    ): Payload<TrackedEntityInstance> {
        val programStatus = query.getProgramStatus()
        val programStartDate = query.getProgramStartDate()

        val apiPayload = service.getTrackedEntityInstances(
            exclude = trackedEntityExclusions(query),
            select = eventSelection(query) + enrollmentSelection(query),
            trackedEntityInstances = parameterManager.getTrackedEntitiesParameter(query.uids),
            orgUnits = parameterManager.getOrgunitsParameter(getOrgunits(query)),
            orgUnitMode = parameterManager.getOrgunitModeParameter(query.commonParams.ouMode),
            program = query.commonParams.program,
            programStatus = programStatus,
            programStartDate = programStartDate,
            order = DEFAULT_TRACKER_ORDER.toAPIString(TrackerExporterVersion.V2),
            paging = true,
            page = query.page,
            pageSize = query.pageSize,
            lastUpdatedStartDate = query.lastUpdatedStr,
            includeDeleted = true,
        )
        val defaultCategoryOptionComboUid = defaultCategoryComboManager.suspendGetDefaultCategoryOptionComboUid()
        return apiPayload.mapItems { it.toDomain(defaultCategoryOptionComboUid) }
    }

    override suspend fun getTrackedEntityEntityCall(
        uid: String,
        query: TrackerAPIQuery,
    ): TrackedEntityInstance {
        val programStatus = query.getProgramStatus()
        val programStartDate = query.getProgramStartDate()

        val apiDto = service.getSingleTrackedEntityInstance(
            trackedEntityInstanceUid = uid,
            orgUnitMode = parameterManager.getOrgunitModeParameter(query.commonParams.ouMode),
            program = query.commonParams.program,
            programStatus = programStatus,
            programStartDate = programStartDate,
            includeDeleted = true,
        )
        return apiDto.toDomain(defaultCategoryComboManager.suspendGetDefaultCategoryOptionComboUid())
    }

    override suspend fun getTrackedEntityRelationshipEntityCall(
        item: RelationshipItemRelative,
        program: String?,
    ): Payload<TrackedEntityInstance> {
        val apiPayload = service.getSingleTrackedEntityInstance(
            exclude = NewTrackedEntityDTO.CHILDREN,
            trackedEntityInstanceUid = item.itemUid,
            orgUnitMode = parameterManager.getOrgunitModeParameter(OrganisationUnitMode.ACCESSIBLE),
            program = program,
            programStatus = null,
            programStartDate = null,
            includeDeleted = true,
        )
        val defaultCategoryOptionComboUid = defaultCategoryComboManager.suspendGetDefaultCategoryOptionComboUid()
        return PayloadJson(listOf(apiPayload.toDomain(defaultCategoryOptionComboUid)))
    }

    override suspend fun getEventQueryCall(
        query: TrackedEntityInstanceQueryOnline,
    ): Payload<Event> {
        return getEventQueryInternal<NewEventPayload, NewEventDTO>(query).mapItems(NewEventDTO::toDomain)
    }

    override suspend fun getEventQueryForSearch(query: TrackedEntityInstanceQueryOnline): List<Event> {
        return getEventQueryInternal<NewEventTrackedEntityPayload, NewEventTrackedEntityDTO>(query)
            .items.map(NewEventTrackedEntityDTO::toDomain)
    }

    private suspend inline fun <reified P : PayloadJson<DTO>, reified DTO> getEventQueryInternal(
        query: TrackedEntityInstanceQueryOnline,
    ): P {
        return service.getEvents<P, DTO>(
            orgUnit = query.orgUnits.firstOrNull(),
            orgUnitMode = parameterManager.getOrgunitModeParameter(query.orgUnitMode),
            status = query.eventStatus?.toString(),
            program = query.program,
            programStage = query.programStage,
            programStatus = query.enrollmentStatus?.toString(),
            filter = toAPIFilterFormat(query.dataValueFilter, upper = false),
            filterAttributes = toAPIFilterFormat(query.attributeFilter, upper = false),
            followUp = query.followUp,
            occurredAfter = query.eventStartDate.simpleDateFormat(),
            occurredBefore = query.eventEndDate.simpleDateFormat(),
            scheduledAfter = query.dueStartDate.simpleDateFormat(),
            scheduledBefore = query.dueEndDate.simpleDateFormat(),
            enrollmentEnrolledAfter = query.programStartDate.simpleDateFormat(),
            enrollmentEnrolledBefore = query.programEndDate.simpleDateFormat(),
            enrollmentOccurredAfter = query.incidentStartDate.simpleDateFormat(),
            enrollmentOccurredBefore = query.incidentEndDate.simpleDateFormat(),
            order = toAPIOrderFormat(query.order, TrackerExporterVersion.V2),
            assignedUserMode = query.assignedUserMode?.toString(),
            paging = query.paging,
            pageSize = query.pageSize.takeIf { query.paging },
            page = query.page.takeIf { query.paging },
            updatedAfter = query.lastUpdatedStartDate.simpleDateFormat(),
            updatedBefore = query.lastUpdatedEndDate.simpleDateFormat(),
            includeDeleted = query.includeDeleted,
        )
    }

    override suspend fun getTrackedEntityQuery(
        query: TrackedEntityInstanceQueryOnline,
    ): Payload<TrackedEntityInstance> {
        val apiPayload = service.getTrackedEntityInstances(
            exclude = NewTrackedEntityDTO.SEARCH_EXCLUDED,
            trackedEntityInstances = parameterManager.getTrackedEntitiesParameter(query.uids),
            orgUnits = parameterManager.getOrgunitsParameter(getOrgunits(query)),
            orgUnitMode = parameterManager.getOrgunitModeParameter(query.orgUnitMode),
            program = query.program,
            programStage = query.programStage,
            programStartDate = query.programStartDate.simpleDateFormat(),
            programEndDate = query.programEndDate.simpleDateFormat(),
            programStatus = query.enrollmentStatus?.toString(),
            programIncidentStartDate = query.incidentStartDate.simpleDateFormat(),
            programIncidentEndDate = query.incidentEndDate.simpleDateFormat(),
            followUp = query.followUp,
            eventStartDate = query.eventStartDate.simpleDateFormat(),
            eventEndDate = query.eventEndDate.simpleDateFormat(),
            eventStatus = query.eventStatus?.toString(),
            trackedEntityType = query.trackedEntityType,
            filter = toAPIFilterFormat(query.attributeFilter, upper = true),
            assignedUserMode = query.assignedUserMode?.toString(),
            lastUpdatedStartDate = query.lastUpdatedStartDate.simpleDateFormat(),
            lastUpdatedEndDate = query.lastUpdatedEndDate.simpleDateFormat(),
            order = toAPIOrderFormat(query.order, TrackerExporterVersion.V2),
            paging = query.paging,
            page = query.page.takeIf { query.paging },
            pageSize = query.pageSize.takeIf { query.paging },
        )
        val defaultCategoryOptionComboUid = defaultCategoryComboManager.suspendGetDefaultCategoryOptionComboUid()
        return apiPayload.mapItems { it.toDomain(defaultCategoryOptionComboUid) }
    }

    override suspend fun getEnrollmentRelationshipEntityCall(item: RelationshipItemRelative): Enrollment {
        val apiPayload = service.getEnrollmentSingle(
            enrollmentUid = item.itemUid,
        )
        return apiPayload.toDomain(defaultCategoryComboManager.suspendGetDefaultCategoryOptionComboUid())
    }

    override suspend fun getEventCollectionCall(eventQuery: TrackerAPIQuery): Payload<Event> {
        val apiPayload = service.getEvents<NewEventPayload, NewEventDTO>(
            exclude = eventExclusions(eventQuery.eventRelationships),
            orgUnit = eventQuery.orgUnit,
            orgUnitMode = parameterManager.getOrgunitModeParameter(eventQuery.commonParams.ouMode),
            program = eventQuery.commonParams.program,
            occurredAfter = eventQuery.getEventStartDate(),
            paging = true,
            page = eventQuery.page,
            pageSize = eventQuery.pageSize,
            updatedAfter = eventQuery.lastUpdatedStr,
            includeDeleted = true,
            eventUid = parameterManager.getEventsParameter(eventQuery.uids),
        )
        return apiPayload.mapItems(NewEventDTO::toDomain)
    }

    override suspend fun getEventsByUids(
        program: String,
        uids: Collection<String>,
        withRelationships: Boolean,
    ): List<Event> {
        val apiPayload = service.getEvents<NewEventPayload, NewEventDTO>(
            exclude = eventExclusions(withRelationships),
            orgUnit = null,
            orgUnitMode = parameterManager.getOrgunitModeParameter(OrganisationUnitMode.ACCESSIBLE),
            program = program,
            paging = false,
            page = null,
            pageSize = null,
            updatedAfter = null,
            includeDeleted = true,
            eventUid = parameterManager.getEventsParameter(uids),
        )
        return apiPayload.items.map(NewEventDTO::toDomain)
    }

    override suspend fun getEventsOfEnrollments(
        program: String,
        enrollmentUids: Collection<String>,
        page: Int,
        pageSize: Int,
        withRelationships: Boolean,
    ): EventsPage {
        val apiPayload = service.getEvents<NewEventPayload, NewEventDTO>(
            exclude = eventExclusions(withRelationships),
            orgUnit = null,
            orgUnitMode = parameterManager.getOrgunitModeParameter(OrganisationUnitMode.ACCESSIBLE),
            program = program,
            // Ordered by enrollment and then by event to guarantee repeatable responses with different pagination
            order = "enrollment:asc,event:asc",
            paging = true,
            page = page,
            pageSize = pageSize,
            updatedAfter = null,
            includeDeleted = false,
            enrollments = enrollmentUids,
            totalPages = page == 1,
        )
        return EventsPage(apiPayload.items.map(NewEventDTO::toDomain), apiPayload.pager().pageCount)
    }

    override suspend fun getEventRelationshipEntityCall(item: RelationshipItemRelative): Payload<Event> {
        val apiPayload = service.getEventSingle(
            eventUid = parameterManager.getEventsParameter(listOf(item.itemUid)),
            orgUnitMode = parameterManager.getOrgunitModeParameter(OrganisationUnitMode.ACCESSIBLE),
        )
        return apiPayload.mapItems(NewEventDTO::toDomain)
    }

    private fun eventExclusions(withRelationships: Boolean): Set<String> {
        return if (withRelationships) emptySet() else NewEventDTO.RELATIONSHIPS
    }

    private fun trackedEntityExclusions(query: TrackerAPIQuery): Set<String> {
        return if (query.trackedEntityRelationships) emptySet() else NewTrackedEntityDTO.RELATIONSHIPS
    }

    private fun eventSelection(query: TrackerAPIQuery): Map<String, Set<String>> {
        return when (query.eventsMode) {
            TrackerEventsMode.FULL, TrackerEventsMode.NONE -> emptyMap()
            TrackerEventsMode.INDEX -> when (query.eventLimits) {
                null -> NewTrackedEntityDTO.EVENT_INDEX
                else -> NewTrackedEntityDTO.EVENT_LIMITS_INDEX
            }
        }
    }

    /**
     * Enrollments without their events in [TrackerEventsMode.NONE], which downloads them apart, and without their
     * relationships when they are not requested.
     */
    private fun enrollmentSelection(query: TrackerAPIQuery): Map<String, Set<String>> {
        val events = if (query.eventsMode == TrackerEventsMode.NONE) NewEnrollmentDTO.EVENTS else emptySet()
        val relationships = if (query.enrollmentRelationships) emptySet() else NewEnrollmentDTO.RELATIONSHIPS
        val excluded = events + relationships
        return if (excluded.isEmpty()) emptyMap() else NewTrackedEntityDTO.enrollmentsWithout(excluded)
    }
}
