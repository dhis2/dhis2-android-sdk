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

import kotlinx.coroutines.test.runTest
import org.hisp.dhis.android.core.arch.handlers.internal.HandleAction
import org.hisp.dhis.android.core.arch.handlers.internal.IdentifiableDataHandlerParams
import org.hisp.dhis.android.core.enrollment.Enrollment
import org.hisp.dhis.android.core.enrollment.internal.EnrollmentHandler
import org.hisp.dhis.android.core.relationship.Relationship
import org.hisp.dhis.android.core.relationship.RelationshipHelper
import org.hisp.dhis.android.core.relationship.internal.RelationshipDHISVersionManager
import org.hisp.dhis.android.core.relationship.internal.RelationshipHandler
import org.hisp.dhis.android.core.relationship.internal.RelationshipItemRelatives
import org.hisp.dhis.android.core.relationship.internal.TEIRelationshipOrphanCleaner
import org.hisp.dhis.android.core.trackedentity.TrackedEntityAttributeValue
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstance
import org.hisp.dhis.android.core.trackedentity.ownership.ProgramOwnerHandler
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever

@RunWith(JUnit4::class)
class TrackedEntityInstanceHandlerShould {
    private val relationshipVersionManager: RelationshipDHISVersionManager = mock()
    private val relationshipHandler: RelationshipHandler = mock()
    private val trackedEntityInstanceStore: TrackedEntityInstanceStore = mock()
    private val trackedEntityAttributeValueStore: TrackedEntityAttributeValueStore = mock()
    private val trackedEntityAttributeValueHandler: TrackedEntityAttributeValueHandler = mock()
    private val enrollmentHandler: EnrollmentHandler = mock()
    private val programOwnerHandler: ProgramOwnerHandler = mock()

    private val trackedEntityInstance: TrackedEntityInstance = mock()
    private val enrollment: Enrollment = mock()
    private val relationshipItemRelatives: RelationshipItemRelatives = mock()
    private val relationship: Relationship = mock()
    private val relative: TrackedEntityInstance = mock()
    private val relativeBuilder: TrackedEntityInstance.Builder = mock()
    private val enrollmentCleaner: TrackedEntityEnrollmentOrphanCleaner = mock()
    private val relationshipCleaner: TEIRelationshipOrphanCleaner = mock()
    private val relatives: RelationshipItemRelatives = mock()
    private val teiBuilder: TrackedEntityInstance.Builder = mock()

    // Constants
    private val TEI_UID = "test_tei_uid"
    private val TET_UID = "test_tet_uid"
    private val RELATIVE_UID = "relative_uid"
    private val RELATIONSHIP_TYPE = "type_uid"

    private val params =
        IdentifiableDataHandlerParams(hasAllAttributes = true, overwrite = false, asRelationship = false)

    // object to test
    private lateinit var trackedEntityInstanceHandler: TrackedEntityInstanceHandler

    @Before
    fun setUp() = runTest {
        whenever(trackedEntityInstance.uid()).doReturn(TEI_UID)
        whenever(trackedEntityInstance.trackedEntityType()).doReturn(TET_UID)
        whenever(trackedEntityInstance.enrollments).thenReturn(listOf(enrollment))
        whenever(trackedEntityInstance.relationships).thenReturn(listOf(relationship))
        whenever(trackedEntityInstance.toBuilder()).doReturn(teiBuilder)
        whenever(teiBuilder.syncState(any())).thenReturn(teiBuilder)
        whenever(teiBuilder.aggregatedSyncState(any())).thenReturn(teiBuilder)
        whenever(teiBuilder.build()).thenReturn(trackedEntityInstance)

        whenever(relationship.relationshipType()).thenReturn(RELATIONSHIP_TYPE)
        whenever(relationship.from()).thenReturn(RelationshipHelper.teiItem(TEI_UID))
        whenever(relationship.to()).thenReturn(RelationshipHelper.teiItem(RELATIVE_UID))
        whenever(relative.uid()).thenReturn(RELATIVE_UID)
        whenever(
            trackedEntityInstanceStore.updateOrInsert(any<TrackedEntityInstance>()),
        ).thenReturn(HandleAction.Insert)
        whenever(trackedEntityInstanceStore.selectUidsWhere(any())).thenReturn(listOf(TEI_UID))

        trackedEntityInstanceHandler = TrackedEntityInstanceHandler(
            relationshipVersionManager,
            relationshipHandler,
            trackedEntityInstanceStore,
            trackedEntityAttributeValueStore,
            trackedEntityAttributeValueHandler,
            enrollmentHandler,
            programOwnerHandler,
            enrollmentCleaner,
            relationshipCleaner,
        )
    }

    @Test
    fun do_nothing_when_passing_null_argument() = runTest {
        trackedEntityInstanceHandler.handleMany(null, params, relationshipItemRelatives)

        // verify that tracked entity instance store is never called
        verify(trackedEntityInstanceStore, never()).deleteIfExists(any())
        verify(trackedEntityInstanceStore, never()).updateOrInsert(any<TrackedEntityInstance>())
        verify(trackedEntityAttributeValueHandler, never()).handleMany(any(), any())
        verifyNoMoreInteractions(trackedEntityAttributeValueStore)
        verify(enrollmentHandler, never()).handleMany(any(), any(), any())
        verify(enrollmentCleaner, never()).deleteOrphan(any(), any(), anyOrNull())
        verify(programOwnerHandler, never()).handleMany(any())
        verify(relationshipCleaner, never()).deleteOrphan(any(), any())
    }

    @Test
    fun invoke_delete_when_handle_program_tracked_entity_instance_set_as_deleted() = runTest {
        whenever(trackedEntityInstance.deleted()).thenReturn(true)

        trackedEntityInstanceHandler.handleMany(listOf(trackedEntityInstance), params, relationshipItemRelatives)

        // verify that tracked entity instance store is only called with delete
        verify(trackedEntityInstanceStore, times(1)).deleteIfExists(any())
        verify(trackedEntityInstanceStore, never()).updateOrInsert(any<TrackedEntityInstance>())
        verify(trackedEntityAttributeValueHandler, never()).handleMany(any(), any())
        verify(relationshipHandler, times(1)).deleteLinkedRelationships(any())
        verifyNoMoreInteractions(trackedEntityAttributeValueStore)

        // verify that enrollment handler is never called
        verify(enrollmentHandler, never()).handleMany(any(), any(), any())
        verify(programOwnerHandler, never()).handleMany(any())
    }

    @Test
    fun invoke_only_update_or_insert_when_handle_tracked_entity_instance_inserted() = runTest {
        whenever(trackedEntityInstance.deleted()).doReturn(false)
        whenever(trackedEntityInstanceStore.updateOrInsert(any<TrackedEntityInstance>())).doReturn(HandleAction.Update)
        whenever(trackedEntityInstance.trackedEntityAttributeValues()).doReturn(
            listOf(
                TrackedEntityAttributeValue.builder().trackedEntityAttribute(
                    "att",
                ).trackedEntityInstance("tei").build(),
            ),
        )

        trackedEntityInstanceHandler.handleMany(listOf(trackedEntityInstance), params, relationshipItemRelatives)

        // verify that tracked entity instance store is only called with update
        verify(trackedEntityInstanceStore, times(1)).updateOrInsert(any<TrackedEntityInstance>())
        verify(trackedEntityInstanceStore, never()).deleteIfExists(any())
        verify(relationshipHandler, never()).deleteLinkedRelationships(any())
        verify(trackedEntityAttributeValueHandler, times(1)).handleMany(any(), any())
        verify(trackedEntityAttributeValueStore, times(1))
            .deleteByInstanceAndNotInAccessibleAttributes(any(), any(), any(), any())

        // verify that enrollment handler is called once
        verify(enrollmentHandler, times(1)).handleMany(any(), any(), any())
        verify(programOwnerHandler, times(1)).handleMany(any(), any())
    }

    @Test
    fun invoke_cleaners_if_full_update() = runTest {
        whenever(
            trackedEntityInstanceStore.updateOrInsert(any<TrackedEntityInstance>()),
        ).thenReturn(HandleAction.Update)

        trackedEntityInstanceHandler.handleMany(listOf(trackedEntityInstance), params, relatives)

        verify(enrollmentCleaner, times(1)).deleteOrphan(any(), anyOrNull(), anyOrNull())
        verify(relationshipCleaner, times(1)).deleteOrphan(any(), anyOrNull())
    }

    @Test
    fun invoke_relationship_handler_with_relationship_from_version_manager() = runTest {
        whenever(relationshipVersionManager.getOwnedRelationships(listOf(relationship), TEI_UID))
            .doReturn(listOf(relationship))
        whenever(relative.toBuilder()).doReturn(relativeBuilder)
        whenever(relativeBuilder.syncState(any())).doReturn(relativeBuilder)
        whenever(relativeBuilder.aggregatedSyncState(any())).doReturn(relativeBuilder)
        whenever(relativeBuilder.build()).doReturn(relative)

        trackedEntityInstanceHandler.handleMany(listOf(trackedEntityInstance), params, relatives)

        verify(relationshipHandler, times(1)).handleMany(any(), any())
        verify(relationshipVersionManager, times(1)).saveRelativesIfNotExist(
            listOf(relationship),
            TEI_UID,
            relatives,
        )
    }

    @Test
    fun do_not_invoke_relationship_repository_when_no_relative() = runTest {
        trackedEntityInstanceHandler.handleMany(listOf(trackedEntityInstance), params, relationshipItemRelatives)

        verify(relationshipHandler, never()).handle(any())
    }

    @Test
    fun delete_orphan_attributes_if_as_relationship() = runTest {
        val thisParams = params.copy(asRelationship = true)
        trackedEntityInstanceHandler.handleMany(listOf(trackedEntityInstance), thisParams, relatives)

        verify(trackedEntityInstanceStore, times(1)).updateOrInsert(any<TrackedEntityInstance>())
        verify(trackedEntityInstanceStore, never()).deleteIfExists(any())
        verify(trackedEntityAttributeValueHandler, times(1)).handleMany(any(), any())
        verify(trackedEntityAttributeValueStore, times(1)).deleteByInstanceAndNotInAttributes(any(), any())
        verifyNoMoreInteractions(trackedEntityAttributeValueStore)
    }

    @Test
    fun delete_orphan_program_attribute_values_if_not_all_attributes_and_program() = runTest {
        val thisParams = params.copy(hasAllAttributes = false, program = "program")
        trackedEntityInstanceHandler.handleMany(listOf(trackedEntityInstance), thisParams, relatives)

        verify(trackedEntityInstanceStore, times(1)).updateOrInsert(any<TrackedEntityInstance>())
        verify(trackedEntityInstanceStore, never()).deleteIfExists(any())
        verify(trackedEntityAttributeValueHandler, times(1)).handleMany(any(), any())
        verify(trackedEntityAttributeValueStore, times(1)).deleteByInstanceAndNotInProgramAttributes(
            any(),
            any(),
            any(),
        )
        verifyNoMoreInteractions(trackedEntityAttributeValueStore)
    }

    @Test
    fun keep_the_stored_relationships_of_a_tracked_entity_downloaded_without_them() = runTest {
        whenever(trackedEntityInstance.relationships).thenReturn(null)
        whenever(
            trackedEntityInstanceStore.updateOrInsert(any<TrackedEntityInstance>()),
        ).thenReturn(HandleAction.Update)

        trackedEntityInstanceHandler.handleMany(listOf(trackedEntityInstance), params, relatives)

        verify(trackedEntityInstanceStore, times(1)).updateOrInsert(any<TrackedEntityInstance>())
        verify(relationshipVersionManager, never()).getOwnedRelationships(any(), any())
        verifyNoInteractions(relationshipCleaner)
    }
}
