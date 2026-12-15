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
package org.hisp.dhis.android.core.arch.handlers.internal

import org.hisp.dhis.android.core.arch.db.stores.internal.IdentifiableDataObjectStore
import org.hisp.dhis.android.core.arch.helpers.CollectionsHelper
import org.hisp.dhis.android.core.arch.helpers.UidsHelper.getUidsList
import org.hisp.dhis.android.core.common.DataColumns
import org.hisp.dhis.android.core.common.DeletableDataObject
import org.hisp.dhis.android.core.common.IdentifiableColumns
import org.hisp.dhis.android.core.common.ObjectWithUidInterface
import org.hisp.dhis.android.core.common.State
import org.hisp.dhis.android.core.relationship.Relationship
import org.hisp.dhis.android.core.relationship.internal.RelationshipDHISVersionManager
import org.hisp.dhis.android.core.relationship.internal.RelationshipHandler
import org.hisp.dhis.android.core.relationship.internal.RelationshipItemRelatives
import org.hisp.dhis.android.persistence.common.querybuilders.WhereClauseBuilder

@Suppress("TooManyFunctions")
internal abstract class IdentifiableDataHandlerImpl<O>(
    val store: IdentifiableDataObjectStore<O>,
    private val relationshipVersionManager: RelationshipDHISVersionManager,
    private val relationshipHandler: RelationshipHandler,
) : IdentifiableDataHandler<O> where O : DeletableDataObject, O : ObjectWithUidInterface {

    @JvmSuppressWildcards
    protected suspend fun handle(
        o: O?,
        transformer: suspend (O) -> O,
        oTransformedCollection: MutableList<O>,
        params: IdentifiableDataHandlerParams,
    ) {
        if (o == null) {
            return
        }
        val oTransformed = handleInternal(o, transformer, params)
        oTransformedCollection.add(oTransformed)
    }

    @JvmSuppressWildcards
    protected suspend fun handle(
        o: O?,
        transformer: suspend (O) -> O,
        oTransformedCollection: MutableList<O>,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives?,
    ) {
        if (o == null) {
            return
        }
        val oTransformed = handleInternal(o, transformer, params, relatives)
        oTransformedCollection.add(oTransformed)
    }

    private suspend fun handleInternal(o: O, transformer: suspend (O) -> O, params: IdentifiableDataHandlerParams): O {
        val o2 = beforeObjectHandled(o, params)
        val o3 = transformer(o2)
        val action = deleteOrPersist(o3)
        afterObjectHandled(o3, action, params, null)
        return o3
    }

    private suspend fun handleInternal(
        o: O,
        transformer: suspend (O) -> O,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives?,
    ): O {
        val o2 = beforeObjectHandled(o, params)
        val o3 = transformer(o2)
        val action = deleteOrPersist(o3)
        afterObjectHandled(o3, action, params, relatives)
        return o3
    }

    @JvmSuppressWildcards
    override suspend fun handleMany(
        oCollection: Collection<O>?,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives?,
    ) {
        if (oCollection == null) {
            return
        }
        val transformer: suspend (O) -> O =
            if (params.asRelationship) {
                relationshipTransformer()
            } else {
                { o: O -> addSyncedState(o) }
            }

        val preHandledCollection = beforeCollectionHandled(oCollection, params)
        val transformedCollection: MutableList<O> = ArrayList(preHandledCollection.size)
        for (o in preHandledCollection) {
            handle(o, transformer, transformedCollection, params, relatives)
        }
        afterCollectionHandled(transformedCollection, params)
    }

    /**
     * Objects of [oCollection] that [handleMany] stores with these [params]: unless overwriting, it skips the stored
     * objects with local changes.
     */
    suspend fun handleable(oCollection: Collection<O>, params: IdentifiableDataHandlerParams): Collection<O> {
        return beforeCollectionHandled(oCollection, params)
    }

    private fun relationshipTransformer(): suspend (O) -> O {
        return { o: O ->
            val currentState = store.getSyncState(o.uid())
            if (currentState == State.RELATIONSHIP || currentState == null) {
                addRelationshipState(o)
            } else {
                o
            }
        }
    }

    @JvmSuppressWildcards
    protected suspend fun handleRelationships(
        relationships: Collection<Relationship>,
        parent: ObjectWithUidInterface,
        relatives: RelationshipItemRelatives?,
    ) {
        val ownedRelationships = relationshipVersionManager.getOwnedRelationships(relationships, parent.uid())

        if (relatives != null) {
            relationshipVersionManager.saveRelativesIfNotExist(
                ownedRelationships,
                parent.uid(),
                relatives,
            )
        }
        relationshipHandler.handleMany(
            ownedRelationships,
        ) { relationship: Relationship ->
            relationship.toBuilder()
                .syncState(State.SYNCED)
                .deleted(false)
                .build()
        }
    }

    private suspend fun deleteLinkedRelationships(o: O) {
        relationshipHandler.deleteLinkedRelationships(o.uid())
    }

    protected abstract fun addRelationshipState(o: O): O
    protected abstract fun addSyncedState(o: O): O
    protected suspend fun deleteOrPersist(o: O): HandleAction {
        val modelUid = o.uid()
        return if ((CollectionsHelper.isDeleted(o) || deleteIfCondition(o)) && modelUid != null) {
            deleteLinkedRelationships(o)
            store.deleteIfExists(modelUid)
            HandleAction.Delete
        } else {
            store.updateOrInsert(o)
        }
    }

    protected open suspend fun deleteIfCondition(o: O): Boolean {
        return false
    }

    protected open suspend fun beforeObjectHandled(o: O, params: IdentifiableDataHandlerParams): O {
        return o
    }

    protected abstract suspend fun afterObjectHandled(
        o: O,
        action: HandleAction?,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives?,
    )

    protected open suspend fun beforeCollectionHandled(
        oCollection: Collection<O>,
        params: IdentifiableDataHandlerParams,
    ): Collection<O> {
        return when {
            params.overwrite -> {
                oCollection
            }

            params.asRelationship -> {
                filterExistingObjectsByState(
                    oCollection,
                    listOf(State.RELATIONSHIP.name),
                )
            }

            else -> {
                filterExistingObjectsByState(
                    oCollection,
                    listOf(
                        State.SYNCED.name,
                        State.RELATIONSHIP.name,
                        State.SYNCED_VIA_SMS.name,
                        State.PARTIAL.name,
                    ),
                )
            }
        }
    }

    protected open suspend fun afterCollectionHandled(
        oCollection: Collection<O>?,
        params: IdentifiableDataHandlerParams,
    ) {
        /* Method is not abstract since empty action is the default action and we don't want it to
         * be unnecessarily written in every child.
         */
    }

    private suspend fun filterExistingObjectsByState(os: Collection<O>, allowedStates: List<String>): Collection<O> {
        val storedObjectUids = storedObjectUids(os)
        val allowedObjectUids = objectWithStatesUids(storedObjectUids, allowedStates)

        return os.filter { o ->
            !storedObjectUids.contains(o.uid()) ||
                allowedObjectUids.contains(o.uid()) ||
                CollectionsHelper.isDeleted(o)
        }
    }

    private suspend fun storedObjectUids(os: Collection<O>): List<String> {
        val objectUids = getUidsList(os)
        val storedObjectUidsWhereClause = WhereClauseBuilder()
            .appendInKeyStringValues(IdentifiableColumns.UID, objectUids).build()
        return store.selectUidsWhere(storedObjectUidsWhereClause)
    }

    private suspend fun objectWithStatesUids(storedObjectUids: List<String>, states: List<String>): List<String> {
        if (storedObjectUids.isNotEmpty()) {
            val syncedObjectUidsWhereClause2 = WhereClauseBuilder()
                .appendInKeyStringValues(IdentifiableColumns.UID, storedObjectUids)
                .appendInKeyStringValues(DataColumns.SYNC_STATE, states)
                .appendInKeyStringValues(DataColumns.AGGREGATED_SYNC_STATE, states)
                .build()
            return store.selectUidsWhere(syncedObjectUidsWhereClause2)
        }
        return ArrayList()
    }
}
