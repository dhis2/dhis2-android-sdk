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
package org.hisp.dhis.android.core.trackedentity.internal

import io.reactivex.Observable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.rx2.asObservable
import org.hisp.dhis.android.core.arch.call.internal.collectAndWrapException
import org.hisp.dhis.android.core.arch.repositories.collection.BaseRepository
import org.hisp.dhis.android.core.arch.repositories.filters.internal.ListFilterConnector
import org.hisp.dhis.android.core.arch.repositories.filters.internal.ScopedFilterConnectorFactory
import org.hisp.dhis.android.core.program.internal.ProgramDataDownloadParams
import org.hisp.dhis.android.core.programstageworkinglist.ProgramStageWorkingList
import org.hisp.dhis.android.core.programstageworkinglist.ProgramStageWorkingListCollectionRepository
import org.hisp.dhis.android.core.settings.DownloadPeriod
import org.hisp.dhis.android.core.settings.EnrollmentScope
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstanceFilter
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstanceFilterCollectionRepository
import org.hisp.dhis.android.core.tracker.exporter.TrackerD2Progress
import org.koin.core.annotation.Singleton

@Singleton
@Suppress("TooManyFunctions")
class TrackedEntityInstanceDownloader internal constructor(
    private val call: TrackedEntityInstanceDownloadCall,
    private val params: ProgramDataDownloadParams,
    val programStageWorkingListObjectRepository: ProgramStageWorkingListCollectionRepository,
    val trackedEntityInstanceFilterCollectionRepository: TrackedEntityInstanceFilterCollectionRepository,
) : BaseRepository {

    private val connectorFactory:
        ScopedFilterConnectorFactory<TrackedEntityInstanceDownloader, ProgramDataDownloadParams> =
        ScopedFilterConnectorFactory { params ->
            TrackedEntityInstanceDownloader(
                call,
                params,
                programStageWorkingListObjectRepository,
                trackedEntityInstanceFilterCollectionRepository,
            )
        }

    /**
     * Downloads and persists TrackedEntityInstances from the server. Only instances in capture scope are downloaded.
     * This method keeps track of the latest successful download in order to void downloading unmodified data.
     *
     * It makes use of paging with a best effort strategy: in case a page fails to be downloaded or persisted, it is
     * skipped and the rest of pages are persisted.
     *
     * @return -
     */
    fun flowDownload(): Flow<TrackerD2Progress> = flow {
        emitAll(call.download(resolveFilterUids(params)))
    }

    private suspend fun resolveFilterUids(params: ProgramDataDownloadParams): ProgramDataDownloadParams {
        val workingLists = params.programStageWorkingListUids?.let { filterUids ->
            programStageWorkingListObjectRepository
                .byUid().`in`(filterUids)
                .withAttributeValueFilters()
                .withDataFilters()
                .suspendGet()
        }
        val teiFilters = params.trackedEntityInstanceFilterUids?.let { filterUids ->
            trackedEntityInstanceFilterCollectionRepository
                .byUid().`in`(filterUids)
                .withTrackedEntityInstanceEventFilters()
                .withAttributeValueFilters()
                .suspendGet()
        }
        return params.copy(
            programStageWorkingLists = workingLists?.takeIf { it.isNotEmpty() } ?: params.programStageWorkingLists,
            trackedEntityInstanceFilters = teiFilters?.takeIf { it.isNotEmpty() }
                ?: params.trackedEntityInstanceFilters,
            programStageWorkingListUids = null,
            trackedEntityInstanceFilterUids = null,
        )
    }

    @Deprecated(message = "Use rxDownload instead", ReplaceWith("rxDownload()"))
    fun download(): Observable<TrackerD2Progress> {
        return flowDownload().asObservable()
    }

    fun rxDownload(): Observable<TrackerD2Progress> {
        return flowDownload().asObservable()
    }

    fun blockingDownload() {
        flowDownload().collectAndWrapException()
    }

    fun byUid(): ListFilterConnector<TrackedEntityInstanceDownloader, String> =
        connectorFactory.listConnector { uids -> params.copy(uids = uids) }

    fun byProgramUid(programUid: String): TrackedEntityInstanceDownloader =
        connectorFactory.eqConnector<String> { programUid ->
            params.copy(program = programUid)
        }.eq(programUid)

    fun limitByOrgunit(limitByOrgunit: Boolean): TrackedEntityInstanceDownloader =
        connectorFactory.eqConnector<Boolean> { limitByOrgunit ->
            params.copy(limitByOrgunit = limitByOrgunit)
        }.eq(limitByOrgunit)

    fun limitByProgram(limitByProgram: Boolean): TrackedEntityInstanceDownloader =
        connectorFactory.eqConnector<Boolean> { limitByProgram ->
            params.copy(limitByProgram = limitByProgram)
        }.eq(limitByProgram)

    fun limit(limit: Int): TrackedEntityInstanceDownloader =
        connectorFactory.eqConnector<Int> { limit ->
            params.copy(limit = limit)
        }.eq(limit)

    /**
     * Downloads with their data values only the [limit] most recent events of each repeatable program stage, instead
     * of the number in the program settings. The rest are stored as partial events, unless they already have data: with
     * 0, all of them.
     *
     * @throws IllegalArgumentException if [limit] is negative
     */
    fun limitRepeatableEvents(limit: Int): TrackedEntityInstanceDownloader {
        require(limit >= 0) { "The limit of repeatable events cannot be negative: $limit" }
        return connectorFactory.eqConnector<Int> { limit ->
            params.copy(repeatableEventsDownload = limit)
        }.eq(limit)
    }

    /**
     * Like [limitRepeatableEvents], but for the events within the [period] instead of the one in the program settings.
     * [DownloadPeriod.ANY] removes the period limit.
     */
    fun limitRepeatableEventsToPeriod(period: DownloadPeriod): TrackedEntityInstanceDownloader =
        connectorFactory.eqConnector<DownloadPeriod> { period ->
            params.copy(repeatableEventDateDownload = period)
        }.eq(period)

    fun byProgramStatus(status: EnrollmentScope): TrackedEntityInstanceDownloader =
        connectorFactory.eqConnector<EnrollmentScope> { status ->
            params.copy(programStatus = status)
        }.eq(status)

    /**
     * If true, it overwrites existing TEIs in the device with the TEIs returned from the server. It does not modify
     * TEIs that are not returned from the server.
     *
     * @param overwrite True to overwrite
     * @return the new repository
     */
    fun overwrite(overwrite: Boolean): TrackedEntityInstanceDownloader =
        connectorFactory.eqConnector<Boolean> { overwrite ->
            params.copy(overwrite = overwrite ?: false)
        }.eq(overwrite)

    fun byFilterUid(): ListFilterConnector<TrackedEntityInstanceDownloader, String> {
        return connectorFactory.listConnector { filterUids ->
            params.copy(
                programStageWorkingListUids = filterUids,
                trackedEntityInstanceFilterUids = filterUids,
            )
        }
    }

    fun byTrackedEntityInstanceFilter(): ListFilterConnector<
        TrackedEntityInstanceDownloader,
        TrackedEntityInstanceFilter,
        > =
        connectorFactory.listConnector { teiFilters ->
            params.copy(trackedEntityInstanceFilters = teiFilters, trackedEntityInstanceFilterUids = null)
        }

    fun byProgramStageWorkingList(): ListFilterConnector<TrackedEntityInstanceDownloader, ProgramStageWorkingList> =
        connectorFactory.listConnector { programStageWorkingLists ->
            params.copy(programStageWorkingLists = programStageWorkingLists, programStageWorkingListUids = null)
        }

    /**
     * If true, the file resources (files and images) linked to the downloaded tracked entity instances are downloaded
     * as part of this call, right after each batch of instances is persisted. Only the files that have not been
     * previously downloaded are requested, and a file that fails to be downloaded is ignored.
     *
     * This is the recommended way of downloading tracker file resources. Downloading them here, instead of in a
     * separate call once the data download has finished, is what allows the SDK to know the program each tracked
     * entity was downloaded for, which the server requires to resolve the files of attributes assigned to a program.
     *
     * The maximum file size is taken from the synchronization settings.
     *
     * @param downloadFileResources True to download the file resources
     * @return the new repository
     */
    fun downloadFileResources(downloadFileResources: Boolean): TrackedEntityInstanceDownloader =
        connectorFactory.eqConnector<Boolean> { value ->
            params.copy(downloadFileResources = value ?: false)
        }.eq(downloadFileResources)
}
