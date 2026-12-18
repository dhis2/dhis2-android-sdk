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
package org.hisp.dhis.android.core.relationship.internal

import org.hisp.dhis.android.core.arch.helpers.CollectionsHelper
import org.hisp.dhis.android.core.arch.helpers.internal.runBlockingOnIO
import org.hisp.dhis.android.core.common.IdentifiableColumns
import org.hisp.dhis.android.core.relationship.Relationship
import org.hisp.dhis.android.core.relationship.RelationshipConstraintType
import org.hisp.dhis.android.core.relationship.RelationshipItem
import org.koin.core.annotation.Singleton

@Singleton
internal class RelationshipManager(
    private var relationshipStore: RelationshipStore,
    private val relationshipItemStore: RelationshipItemStore,
    private val relationshipVersionManager: RelationshipDHISVersionManager,
    private val relationshipTypeStore: RelationshipTypeStore,
) {

    fun blockingGetByItem(
        searchItem: RelationshipItem,
        includeDeleted: Boolean,
        onlyAccessible: Boolean,
    ): List<Relationship> {
        return runBlockingOnIO { getByItem(searchItem, includeDeleted, onlyAccessible) }
    }

    internal suspend fun getByItem(
        searchItem: RelationshipItem,
        includeDeleted: Boolean,
        onlyAccessible: Boolean,
    ): List<Relationship> {
        val relationships = relationshipItemStore.getByItem(searchItem)
            .mapNotNull { item ->
                val relationship = relationshipStore.selectByUid(item.relationship()!!.uid())

                if (relationship != null && (includeDeleted || !CollectionsHelper.isDeleted(relationship))) {
                    val relatedType = when (item.relationshipItemType()!!) {
                        RelationshipConstraintType.FROM -> RelationshipConstraintType.TO
                        RelationshipConstraintType.TO -> RelationshipConstraintType.FROM
                    }

                    val relatedItem = relationshipItemStore
                        .getForRelationshipUidAndConstraintType(relationship.uid(), relatedType)

                    relatedItem?.let {
                        when (item.relationshipItemType()!!) {
                            RelationshipConstraintType.FROM ->
                                relationship.toBuilder()
                                    .from(item)
                                    .to(relatedItem)
                                    .build()
                            RelationshipConstraintType.TO ->
                                relationship.toBuilder()
                                    .from(relatedItem)
                                    .to(item)
                                    .build()
                        }
                    }
                } else {
                    null
                }
            }

        return if (onlyAccessible) {
            relationshipVersionManager.getOwnedRelationships(relationships, searchItem.elementUid()!!)
        } else {
            relationships
        }
    }

    /**
     * Whether some relationship type is available for the events of the [program]: the server only returns, in the
     * relationships of an event, those of types that the event owns or that are bidirectional.
     */
    internal suspend fun isTypeAvailableForEventsOf(program: String): Boolean {
        return existsAny(RelationshipTypeCollectionRepositoryHelper.availableForProgramEventsRawQuery(program))
    }

    /**
     * Whether some relationship type is available for the tracked entities of the type of the [program], with the same
     * rule as [isTypeAvailableForEventsOf].
     */
    internal suspend fun isTypeAvailableForTrackedEntitiesOf(program: String): Boolean {
        return existsAny(RelationshipTypeCollectionRepositoryHelper.availableForProgramTrackedEntitiesRawQuery(program))
    }

    /**
     * Whether some relationship type is available for the enrollments of the [program], with the same rule as
     * [isTypeAvailableForEventsOf].
     */
    internal suspend fun isTypeAvailableForEnrollmentsOf(program: String): Boolean {
        return existsAny(RelationshipTypeCollectionRepositoryHelper.availableForProgramEnrollmentsRawQuery(program))
    }

    private suspend fun existsAny(availableTypes: String): Boolean {
        return relationshipTypeStore.exists("${IdentifiableColumns.UID} IN ($availableTypes)")
    }
}
