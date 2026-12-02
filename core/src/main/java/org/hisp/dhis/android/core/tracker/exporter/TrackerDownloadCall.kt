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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import org.hisp.dhis.android.core.arch.api.executors.internal.CoroutineAPICallExecutor
import org.hisp.dhis.android.core.arch.api.paging.internal.ApiPagingEngine
import org.hisp.dhis.android.core.arch.api.paging.internal.Paging
import org.hisp.dhis.android.core.arch.api.payload.internal.Payload
import org.hisp.dhis.android.core.arch.call.D2ProgressSyncStatus
import org.hisp.dhis.android.core.arch.db.access.DatabaseAdapter
import org.hisp.dhis.android.core.arch.handlers.internal.IdentifiableDataHandlerParams
import org.hisp.dhis.android.core.arch.helpers.Result
import org.hisp.dhis.android.core.fileresource.internal.FileResourceDownloadCall
import org.hisp.dhis.android.core.fileresource.internal.FileResourceDownloadParams
import org.hisp.dhis.android.core.maintenance.D2Error
import org.hisp.dhis.android.core.organisationunit.internal.OrganisationUnitNetworkHandler
import org.hisp.dhis.android.core.organisationunit.internal.OrganisationUnitStore
import org.hisp.dhis.android.core.program.internal.ProgramDataDownloadParams
import org.hisp.dhis.android.core.relationship.internal.RelationshipDownloadAndPersistCallFactory
import org.hisp.dhis.android.core.relationship.internal.RelationshipItemRelatives
import org.hisp.dhis.android.core.systeminfo.internal.SystemInfoModuleDownloader
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstance
import org.hisp.dhis.android.core.user.internal.UserOrganisationUnitLinkStore
import org.hisp.dhis.android.persistence.enrollment.EnrollmentTableInfo
import org.hisp.dhis.android.persistence.event.EventTableInfo
import org.hisp.dhis.android.persistence.organisationunit.OrganisationUnitTableInfo
import org.hisp.dhis.android.persistence.trackedentity.TrackedEntityInstanceTableInfo
import java.util.Date
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Suppress("TooManyFunctions")
internal abstract class TrackerDownloadCall<T, Q : BaseTrackerQueryBundle>(
    private val userOrganisationUnitLinkStore: UserOrganisationUnitLinkStore,
    private val systemInfoModuleDownloader: SystemInfoModuleDownloader,
    private val relationshipDownloadAndPersistCallFactory: RelationshipDownloadAndPersistCallFactory,
    private val coroutineAPICallExecutor: CoroutineAPICallExecutor,
    private val organisationUnitStore: OrganisationUnitStore,
    private val organisationUnitNetworkHandler: OrganisationUnitNetworkHandler,
    private val databaseAdapter: DatabaseAdapter,
    private val fileResourceDownloadCall: FileResourceDownloadCall,
) {
    fun download(params: ProgramDataDownloadParams): Flow<TrackerD2Progress> = channelFlow {
        val progressManager = TrackerD2ProgressManager(null)
        if (userOrganisationUnitLinkStore.count() == 0) {
            progressManager.setTotalCalls(1)
            send(progressManager.increaseProgress(TrackedEntityInstance::class.java, true))
        } else {
            val relatives = RelationshipItemRelatives()

            coroutineAPICallExecutor.wrapTransactionallyRoom(cleanForeignKeyErrors = true) {
                downloadInternal(params, progressManager, relatives).collect { v -> send(v) }
                downloadRelationships(progressManager, relatives).collect { v -> send(v) }
                downloadMissingOrgUnits(progressManager).collect { v -> send(v) }
                send(progressManager.complete())
            }
        }
    }

    private fun downloadInternal(
        params: ProgramDataDownloadParams,
        progressManager: TrackerD2ProgressManager,
        relatives: RelationshipItemRelatives,
    ): Flow<TrackerD2Progress> = flow {
        val bundles: List<Q> = getBundles(params)
        val programs = bundles.flatMap { it.commonParams.programs }
        val syncDate = if (bundles.any { it.commonParams.uids.isEmpty() }) {
            systemInfoModuleDownloader.downloadAndReturn()?.serverDate
        } else {
            null
        }

        progressManager.setTotalCalls(programs.size + 2)
        progressManager.setPrograms(programs)
        emit(progressManager.getProgress())

        for (bundle in bundles) {
            if (bundle.commonParams.uids.isNotEmpty()) {
                val result = queryByUids(bundle, params.overwrite, params.downloadFileResources, relatives)

                result.d2Error?.let {
                    throw it
                }
            } else {
                val orgunitPrograms = bundle.orgUnits
                    .associateWith {
                        bundle.commonParams.programs
                            .map { ItemsByProgramCount(it, 0) }
                            .toMutableList()
                    }.toMutableMap()

                val bundleResult = BundleResult(0, orgunitPrograms, bundle.orgUnits.toMutableList())

                var iterationCount = 0
                var successfulSync = true

                do {
                    val result = iterateBundle(bundle, params, bundleResult, relatives, progressManager)
                    successfulSync = successfulSync && result.successfulSync
                    iterationCount++
                } while (
                    result.downloadedCount > 0 &&
                    iterationNotFinished(bundle, params, bundleResult, iterationCount)
                )

                if (successfulSync && syncDate != null) {
                    updateLastUpdated(bundle, syncDate)
                }
            }
            emit(progressManager.getProgress())
        }

        if (progressManager.getProgress().programs().any { !it.value.isComplete }) {
            emit(progressManager.completePrograms())
        }
    }

    private fun iterationNotFinished(
        bundle: Q,
        params: ProgramDataDownloadParams,
        bundleResult: BundleResult,
        iterationCount: Int,
    ): Boolean {
        return params.limitByProgram != true &&
            bundleResult.bundleCount < bundle.commonParams.limit &&
            bundleResult.bundleOrgUnitsToDownload.isNotEmpty() &&
            iterationCount < max(bundle.commonParams.limit * BUNDLE_SECURITY_FACTOR, BUNDLE_ITERATION_LIMIT)
    }

    @Suppress("LongParameterList")
    private suspend fun iterateBundle(
        bundle: Q,
        params: ProgramDataDownloadParams,
        bundleResult: BundleResult,
        relatives: RelationshipItemRelatives,
        progressManager: TrackerD2ProgressManager,
    ): IterationResult {
        val iterationResult = IterationResult()
        val limitPerCombo = getBundleLimit(bundle, params, bundleResult)

        for ((downloadOrgunit, orgunitPrograms) in bundleResult.bundleOrgUnitPrograms.entries) {
            val pendingTeis = bundle.commonParams.limit - bundleResult.bundleCount
            val bundleLimit = min(limitPerCombo, pendingTeis)

            if (bundleLimit <= 0 || orgunitPrograms.isEmpty()) {
                bundleResult.bundleOrgUnitsToDownload -= downloadOrgunit
                continue
            }

            val result = iterateBundleOrgunit(
                downloadOrgunit,
                bundle,
                params,
                bundleResult,
                bundleLimit,
                relatives,
                progressManager,
            )
            iterationResult.successfulSync = iterationResult.successfulSync && result.successfulSync
            iterationResult.downloadedCount += result.downloadedCount
        }

        return iterationResult
    }

    @Suppress("LongParameterList", "NestedBlockDepth")
    private suspend fun iterateBundleOrgunit(
        downloadOrgunit: DownloadOrgunit,
        bundle: Q,
        params: ProgramDataDownloadParams,
        bundleResult: BundleResult,
        limit: Int,
        relatives: RelationshipItemRelatives,
        progressManager: TrackerD2ProgressManager,
    ): IterationResult {
        val iterationResult = IterationResult()

        bundleResult.bundleOrgUnitPrograms[downloadOrgunit]?.let { bundlePrograms ->
            var remainingPrograms = bundlePrograms
            for (bundleProgram in bundlePrograms) {
                if (bundleResult.bundleCount < bundle.commonParams.limit) {
                    val trackerQuery = getQuery(bundle, bundleProgram.program, downloadOrgunit, limit)

                    val result = if (trackerQuery != null) {
                        getItemsForOrgUnitProgramCombination(
                            trackerQuery,
                            limit,
                            bundleProgram.itemCount,
                            params.overwrite,
                            params.downloadFileResources,
                            relatives,
                        )
                    } else {
                        ItemsWithPagingResult(0, true, null, true)
                    }

                    bundleResult.bundleCount += result.count
                    bundleProgram.itemCount += result.count
                    iterationResult.downloadedCount += result.count
                    iterationResult.successfulSync = iterationResult.successfulSync && result.successfulSync

                    val syncStatus =
                        if (result.successfulSync) {
                            D2ProgressSyncStatus.SUCCESS
                        } else {
                            D2ProgressSyncStatus.ERROR
                        }

                    progressManager.updateProgramSyncStatus(bundleProgram.program, syncStatus)

                    if (result.exhaustedProgram || !result.successfulSync) {
                        remainingPrograms = remainingPrograms
                            .filter { it.program != bundleProgram.program }
                            .toMutableList()
                        bundleResult.bundleOrgUnitPrograms[downloadOrgunit] = remainingPrograms

                        val hasOtherOrgunits = bundleResult.bundleOrgUnitPrograms.values.any { list ->
                            list.any { it.program == bundleProgram.program }
                        }

                        if (!hasOtherOrgunits) {
                            progressManager.increaseProgress(TrackedEntityInstance::class.java, false)
                            progressManager.completeProgram(bundleProgram.program)
                        }
                    }
                }
            }
        }
        return iterationResult
    }

    private fun getBundleLimit(
        bundle: Q,
        params: ProgramDataDownloadParams,
        bundleResult: BundleResult,
    ): Int {
        return when {
            params.uids.isNotEmpty() -> params.uids.size
            params.limitByProgram != true -> {
                val numOfCombinations = bundleResult.bundleOrgUnitPrograms.values.sumOf { it.size }
                val pendingTeis = bundle.commonParams.limit - bundleResult.bundleCount

                if (numOfCombinations == 0 || pendingTeis == 0) {
                    0
                } else {
                    ceil(pendingTeis.toDouble() / numOfCombinations.toDouble()).roundToInt()
                }
            }

            else -> bundle.commonParams.limit - bundleResult.bundleCount
        }
    }

    @Suppress("LongParameterList")
    private suspend fun getItemsForOrgUnitProgramCombination(
        trackerQueryBuilder: TrackerAPIQuery,
        combinationLimit: Int,
        downloadedCount: Int,
        overwrite: Boolean,
        downloadFileResources: Boolean,
        relatives: RelationshipItemRelatives,
    ): ItemsWithPagingResult {
        return try {
            getItemsWithPaging(
                trackerQueryBuilder,
                combinationLimit,
                downloadedCount,
                overwrite,
                downloadFileResources,
                relatives,
            )
        } catch (ignored: D2Error) {
            // TODO Build result
            ItemsWithPagingResult(0, false, null, false)
        }
    }

    @Throws(D2Error::class)
    @Suppress("LongParameterList")
    private suspend fun getItemsWithPaging(
        query: TrackerAPIQuery,
        combinationLimit: Int,
        downloadedCount: Int,
        overwrite: Boolean,
        downloadFileResources: Boolean,
        relatives: RelationshipItemRelatives,
    ): ItemsWithPagingResult {
        val callPages = initialCallPages(query, combinationLimit, downloadedCount)
        var downloaded = 0
        while (callPages.isNotEmpty()) {
            val callPage = callPages.removeFirst()
            val items = getItems(callPage.query)
            downloaded += persistPage(callPage, items, overwrite, downloadFileResources, relatives)
            if (items.size < callPage.query.pageSize) {
                return ItemsWithPagingResult(downloaded, true, null, exhaustedProgram = true)
            }
            if (query.uids.isEmpty()) {
                val offset = downloadedCount + downloaded
                resizedCallPages(query, callPage.query, items, offset, combinationLimit - downloaded)?.let {
                    callPages.clear()
                    callPages.addAll(it)
                }
            }
        }
        return ItemsWithPagingResult(downloaded, true, null, exhaustedProgram = downloaded < combinationLimit)
    }

    /**
     * Pages to download: one per chunk of the query uids, or the pages of the [combinationLimit] items after the
     * [downloadedCount] ones.
     */
    private fun initialCallPages(
        query: TrackerAPIQuery,
        combinationLimit: Int,
        downloadedCount: Int,
    ): ArrayDeque<TrackerDownloadCallPage<T>> {
        return if (query.uids.isNotEmpty()) {
            ArrayDeque(
                query.uids.drop(downloadedCount).chunked(query.pageSize).map { uidChunk ->
                    TrackerDownloadCallPage<T>(query.copy(uids = uidChunk, pageSize = uidChunk.size, page = 1))
                },
            )
        } else {
            ArrayDeque(getCallPages(query, query.pageSize, combinationLimit, downloadedCount))
        }
    }

    /**
     * Stores the items of the [callPage] and their file resources, and returns how many it stores.
     */
    private suspend fun persistPage(
        callPage: TrackerDownloadCallPage<T>,
        items: List<T>,
        overwrite: Boolean,
        downloadFileResources: Boolean,
        relatives: RelationshipItemRelatives,
    ): Int {
        val itemsToPersist = callPage.itemsToPersist(items)
        val program = callPage.query.commonParams.program
        val persistParams = IdentifiableDataHandlerParams(
            hasAllAttributes = true,
            overwrite = overwrite,
            asRelationship = false,
            program = program,
        )
        persistItems(itemsToPersist, persistParams, relatives, callPage.query)
        downloadFileResourcesIfEnabled(enabled = downloadFileResources, items = itemsToPersist, program = program)
        return itemsToPersist.size
    }

    /**
     * Pages of the [remaining] items after [offset] with the size preferred after the [items] of [lastQuery], or null
     * if that size does not change.
     */
    private fun resizedCallPages(
        query: TrackerAPIQuery,
        lastQuery: TrackerAPIQuery,
        items: List<T>,
        offset: Int,
        remaining: Int,
    ): List<TrackerDownloadCallPage<T>>? {
        val pageSize = alignedPageSize(nextPageSize(lastQuery, items), lastQuery.pageSize, offset)
        return if (pageSize != lastQuery.pageSize && remaining > 0) {
            getCallPages(query, pageSize, remaining, offset)
        } else {
            null
        }
    }

    /**
     * Downloads the file resources linked to the items that have just been persisted, within the same download
     * iteration. Downloading them here, and not once the whole data download has finished, is what makes the program
     * of each item known: the tracker API needs it to resolve the files of attributes assigned to a program.
     */
    protected suspend fun downloadFileResourcesIfEnabled(
        enabled: Boolean,
        items: List<T>,
        program: String?,
    ) {
        if (enabled && items.isNotEmpty()) {
            fileResourceDownloadCall.downloadTrackerFileResources(
                getFileResourceDownloadParams(items, program),
            )
        }
    }

    private fun getCallPages(
        query: TrackerAPIQuery,
        pageSize: Int,
        itemsCount: Int,
        skippedCount: Int,
    ): List<TrackerDownloadCallPage<T>> {
        return ApiPagingEngine.getPaginationList(pageSize, itemsCount, skippedCount).map { paging ->
            val pageQuery = query.copy(
                pageSize = paging.pageSize,
                page = paging.page,
            )

            TrackerDownloadCallPage(pageQuery) { list -> getItemsToPersist(paging, list) }
        }
    }

    /**
     * Doubles or halves [current] towards [desired], keeping a size that divides [offset]: the next page then starts
     * right after the downloaded items.
     */
    private fun alignedPageSize(desired: Int, current: Int, offset: Int): Int {
        var size = current
        while (size < desired && offset % (size * 2) == 0) {
            size *= 2
        }
        while (size > desired && size % 2 == 0 && offset % (size / 2) == 0) {
            size /= 2
        }
        return size
    }

    private fun getItemsToPersist(paging: Paging, pageItems: List<T>): List<T> {
        return if (paging.isFullPage && pageItems.size > paging.previousItemsToSkipCount) {
            pageItems
                .drop(paging.previousItemsToSkipCount)
                .dropLast(paging.posteriorItemsToSkipCount)
        } else {
            pageItems
        }
    }

    private fun downloadRelationships(
        progressManager: TrackerD2ProgressManager,
        relatives: RelationshipItemRelatives,
    ): Flow<TrackerD2Progress> = flow {
        relationshipDownloadAndPersistCallFactory.downloadAndPersist(relatives)
        emit(progressManager.increaseProgress(TrackedEntityInstance::class.java, false))
    }

    private fun downloadMissingOrgUnits(progressManager: TrackerD2ProgressManager): Flow<TrackerD2Progress> = flow {
        val missingUids = getMissingOrganisationUnitUids()
        if (missingUids.isNotEmpty()) {
            val payload = organisationUnitNetworkHandler.getOrganisationUnitsByUid(missingUids)
            organisationUnitStore.updateOrInsert(payload.items)
        }
        emit(progressManager.increaseProgress(TrackedEntityInstance::class.java, false))
    }

    @Suppress("TooGenericExceptionCaught")
    protected suspend fun getItems(query: TrackerAPIQuery): List<T> {
        return try {
            getPayloadResult(query).getOrThrow().items
        } catch (e: RuntimeException) {
            if (e.cause is D2Error) {
                throw e.cause as D2Error
            } else {
                throw e
            }
        }
    }

    protected class ItemsWithPagingResult(
        var count: Int,
        var successfulSync: Boolean,
        var d2Error: D2Error?,
        var exhaustedProgram: Boolean,
    )

    protected class ItemsByProgramCount(val program: String, var itemCount: Int)

    protected class BundleResult(
        var bundleCount: Int,
        var bundleOrgUnitPrograms: MutableMap<DownloadOrgunit, MutableList<ItemsByProgramCount>>,
        var bundleOrgUnitsToDownload: MutableList<DownloadOrgunit?>,
    )

    protected class IterationResult(
        var successfulSync: Boolean = true,
        var downloadedCount: Int = 0,
    )

    companion object {
        const val BUNDLE_ITERATION_LIMIT = 1000
        const val BUNDLE_SECURITY_FACTOR = 2
    }

    protected abstract suspend fun getBundles(params: ProgramDataDownloadParams): List<Q>

    protected abstract suspend fun getPayloadResult(query: TrackerAPIQuery): Result<Payload<T>, D2Error>

    protected abstract suspend fun persistItems(
        items: List<T>,
        params: IdentifiableDataHandlerParams,
        relatives: RelationshipItemRelatives,
        query: TrackerAPIQuery?,
    )

    /**
     * Preferred size of the page after [items], downloaded with [query]. By default the pages keep the query size.
     */
    protected open fun nextPageSize(query: TrackerAPIQuery, items: List<T>): Int = query.pageSize

    protected abstract suspend fun updateLastUpdated(bundle: Q, syncDate: Date)

    protected abstract suspend fun queryByUids(
        bundle: Q,
        overwrite: Boolean,
        downloadFileResources: Boolean,
        relatives: RelationshipItemRelatives,
    ): ItemsWithPagingResult

    /**
     * Builds the params to download the file resources of [items], scoped to them and to the [program] they have been
     * downloaded for.
     */
    protected abstract fun getFileResourceDownloadParams(
        items: List<T>,
        program: String?,
    ): FileResourceDownloadParams

    protected abstract suspend fun getQuery(
        bundle: Q,
        program: String?,
        orgunit: DownloadOrgunit?,
        limit: Int,
    ): TrackerAPIQuery?

    private suspend fun getMissingOrganisationUnitUids(): Set<String> {
        val query = """
            SELECT DISTINCT ${TrackedEntityInstanceTableInfo.Columns.ORGANISATION_UNIT} 
            FROM ${TrackedEntityInstanceTableInfo.TABLE_NAME}
            UNION SELECT DISTINCT ${EnrollmentTableInfo.Columns.ORGANISATION_UNIT} 
            FROM ${EnrollmentTableInfo.TABLE_NAME}
            UNION SELECT DISTINCT ${EventTableInfo.Columns.ORGANISATION_UNIT} 
            FROM ${EventTableInfo.TABLE_NAME}
            EXCEPT SELECT ${OrganisationUnitTableInfo.Columns.UID} 
            FROM ${OrganisationUnitTableInfo.TABLE_NAME}
        """.trimIndent()
        val dao = databaseAdapter.getCurrentDatabase().d2Dao()
        return dao.stringListRawQuery(RoomRawQuery(query)).toSet()
    }
}
