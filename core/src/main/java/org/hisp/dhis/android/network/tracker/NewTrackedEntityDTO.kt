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

import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.JsonNames
import org.hisp.dhis.android.core.trackedentity.NewTrackerImporterTrackedEntity
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstance
import org.hisp.dhis.android.network.common.PayloadJson
import org.hisp.dhis.android.network.common.dto.BaseDeletableDataObjectDTO
import org.hisp.dhis.android.network.common.dto.GeometryDTO
import org.hisp.dhis.android.network.common.dto.PagerDTO
import org.hisp.dhis.android.network.common.dto.ZonedDateDTO
import org.hisp.dhis.android.network.common.dto.toDto
import org.hisp.dhis.android.network.common.dto.toZonedDateDto

@Serializable
internal data class NewTrackedEntityDTO(
    override val deleted: Boolean?,
    val trackedEntity: String,
    val createdAt: ZonedDateDTO?,
    val updatedAt: ZonedDateDTO?,
    val createdAtClient: ZonedDateDTO?,
    val updatedAtClient: ZonedDateDTO?,
    val orgUnit: String?,
    val trackedEntityType: String?,
    val geometry: GeometryDTO?,
    val attributes: List<NewTrackedEntityAttributeValueDTO> = emptyList(),
    val enrollments: List<NewEnrollmentDTO> = emptyList(),
    val programOwners: List<NewProgramOwnerDTO>?,
    val relationships: List<NewRelationshipDTO>? = null,
) : BaseDeletableDataObjectDTO {
    fun toDomain(defaultCategoryOptionComboUid: String?): TrackedEntityInstance {
        val teiAttributeValues = attributes.mapNotNull { it.toDomain(trackedEntity) }
        val enrollmentAttributeValues =
            enrollments.flatMap { it.attributes.orEmpty().mapNotNull { it.toDomain(trackedEntity) } }
        val attributes = (teiAttributeValues + enrollmentAttributeValues).distinctBy { it.trackedEntityAttribute() }

        return TrackedEntityInstance.builder().apply {
            uid(trackedEntity)
            deleted(deleted)
            created(createdAt?.toDomain())
            lastUpdated(updatedAt?.toDomain())
            createdAtClient(createdAtClient?.toDomain())
            lastUpdatedAtClient(updatedAtClient?.toDomain())
            organisationUnit(orgUnit)
            trackedEntityType(trackedEntityType)
            geometry(geometry?.toDomain())
            enrollments(enrollments.map { it.toDomain(defaultCategoryOptionComboUid) })
            trackedEntityAttributeValues(attributes)
            programOwners(programOwners?.map { it.toDomain() })
            relationships(relationships?.map { it.toDomain() })
        }.build()
    }

    companion object {
        /**
         * Nested collections left out when only the tracked entity itself is needed, e.g. as a relationship item.
         */
        val CHILDREN = setOf("enrollments", "programOwners", "relationships")

        /**
         * Nested collections left out by the online search, which keeps the program owners.
         */
        val SEARCH_EXCLUDED = setOf("enrollments", "relationships")

        /**
         * Nested events reduced to the index used by the selective event download.
         */
        val EVENT_INDEX = mapOf("enrollments.events" to NewEventDTO.INDEX)

        /**
         * Nested events reduced to the index used by the selective event download with event limits.
         */
        val EVENT_LIMITS_INDEX = mapOf("enrollments.events" to NewEventDTO.LIMITS_INDEX)

        /**
         * Nested relationships, left out when no relationship type is available for the tracked entities of the
         * program: the server loads them with one query per tracked entity.
         */
        val RELATIONSHIPS = setOf("relationships")

        /**
         * Enrollments without the [excluded] properties, like [NewEnrollmentDTO.EVENTS].
         */
        fun enrollmentsWithout(excluded: Set<String>): Map<String, Set<String>> {
            return mapOf("enrollments" to NewEnrollmentDTO.serializer().descriptor.elementNames.toSet() - excluded)
        }
    }
}

internal fun NewTrackerImporterTrackedEntity.toDto(): NewTrackedEntityDTO {
    return NewTrackedEntityDTO(
        deleted = deleted,
        trackedEntity = uid,
        createdAt = createdAt?.toZonedDateDto(),
        updatedAt = updatedAt?.toZonedDateDto(),
        createdAtClient = createdAtClient?.toZonedDateDto(),
        updatedAtClient = updatedAtClient?.toZonedDateDto(),
        orgUnit = organisationUnit,
        trackedEntityType = trackedEntityType,
        geometry = geometry?.let { it.toDto() },
        attributes = trackedEntityAttributeValues?.map { it.toDto() } ?: emptyList(),
        enrollments = enrollments?.map { it.toDto() } ?: emptyList(),
        programOwners = programOwners?.map { it.toDto() },
    )
}

@Serializable
internal class NewTrackedEntityPayload(
    override val pager: PagerDTO?,
    val page: Int?,
    val pageCount: Int?,
    val pageSize: Int?,
    val total: Int?,
    @JsonNames("instances", "trackedEntities") override val items: List<NewTrackedEntityDTO> = emptyList(),
) : PayloadJson<NewTrackedEntityDTO>(pager, items) {

    override fun pager(): PagerDTO {
        return pager ?: PagerDTO(page, pageCount, pageSize, total)
    }
}
