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

import org.hisp.dhis.android.core.arch.call.queries.internal.BaseQuery
import org.hisp.dhis.android.core.arch.helpers.DateUtils
import org.hisp.dhis.android.core.enrollment.EnrollmentStatus
import org.hisp.dhis.android.core.settings.DownloadPeriod
import org.hisp.dhis.android.core.trackedentity.internal.TrackerQueryCommonParams
import java.util.Date

internal data class TrackerAPIQuery(
    val commonParams: TrackerQueryCommonParams,
    val orgUnit: String? = null,
    val uids: Collection<String> = emptyList(),
    val programStatus: EnrollmentStatus? = null,
    val lastUpdatedStr: String? = null,
    val eventsMode: TrackerEventsMode = TrackerEventsMode.FULL,
    /** Whether the events of the collection call are requested with their relationships. */
    val eventRelationships: Boolean = true,
    /** Whether the tracked entities of the collection call are requested with their relationships. */
    val trackedEntityRelationships: Boolean = true,
    /** Whether the enrollments of the collection call are requested with their relationships. */
    val enrollmentRelationships: Boolean = true,
    override val page: Int = 1,
    override val pageSize: Int = DEFAULT_PAGE_SIZE,
    override val paging: Boolean = true,
) : BaseQuery(
    page,
    pageSize,
    paging,
) {
    val eventLimits: TrackerEventLimits?
        get() = commonParams.program?.let { commonParams.eventLimits[it] }

    fun getUidStr(): String? {
        return if (uids.isEmpty()) null else uids.joinToString(";")
    }

    fun getOrgunitStr(): String? {
        return TrackerQueryHelper.getOrgunits(this)?.joinToString(";")
    }

    fun getEventStartDate(): String? {
        return when {
            commonParams.program != null -> commonParams.startDate
            else -> null
        }
    }

    fun getProgramStatus(): String? {
        return when {
            commonParams.program != null -> programStatus?.toString()
            else -> null
        }
    }

    fun getProgramStartDate(): String? {
        return when {
            commonParams.program != null -> commonParams.startDate
            else -> null
        }
    }
}

/**
 * How the events nested in the tracked entities are requested.
 */
internal enum class TrackerEventsMode {
    /** Complete events (legacy exporter, or several programs at once). */
    FULL,

    /** Index of the events (uid, updatedAt, deleted) to diff it against the local database. */
    INDEX,

    /** No events: there is nothing local to diff, so they are downloaded apart by enrollment. */
    NONE,
}

/**
 * Limits of the events of repeatable program stages that are downloaded with their data. The rest are stored as
 * [org.hisp.dhis.android.core.common.State.PARTIAL], unless they are already stored with their data.
 */
internal data class TrackerEventLimits(
    val perProgramStage: Int?,
    val period: DownloadPeriod?,
) {
    val isActive: Boolean
        get() = perProgramStage != null || period?.months != null

    fun occurredAfter(): Date? = period?.months?.let { DateUtils.addMonths(Date(), -it) }

    /**
     * Unlike [hashCode], it does not change between runs: the hash of an enum is its identity.
     */
    fun fingerprint(): String = "$perProgramStage:${period?.name}"
}
