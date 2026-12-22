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
package org.hisp.dhis.android.core.period.internal

import io.reactivex.Single
import kotlinx.coroutines.rx2.rxSingle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import org.hisp.dhis.android.core.arch.helpers.internal.runBlockingOnIO
import org.hisp.dhis.android.core.arch.javadate.internal.DATE_PARAM_AS_LOCAL_DATE
import org.hisp.dhis.android.core.arch.javadate.internal.JAVA_DATE_DEPRECATION
import org.hisp.dhis.android.core.arch.javadate.internal.toKotlinLocalDate
import org.hisp.dhis.android.core.period.Period
import org.hisp.dhis.android.core.period.PeriodType
import org.hisp.dhis.android.core.period.PeriodType.Companion.periodTypeFromPeriodId
import org.koin.core.annotation.Singleton
import java.util.Date

@Singleton
@Suppress("TooManyFunctions")
class PeriodHelper internal constructor(
    private val periodStore: PeriodStore,
    private val periodForDataSetManager: PeriodForDataSetManager,
    private val parentPeriodGenerator: ParentPeriodGenerator,
    private val periodParser: PeriodParser,
) {
    /**
     * Get a period object specifying a periodType and a date in the period.
     * If the period does not exist in the database, it is inserted.
     *
     * @param periodType Period type
     * @param date       Date contained in the period
     * @return Period
     */
    @Deprecated(
        "Use {@link #getPeriodForPeriodTypeAndDate(PeriodType, Date)} instead.",
        ReplaceWith(
            "blockingGetPeriodForPeriodTypeAndDate(periodType, " + DATE_PARAM_AS_LOCAL_DATE + ")",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun getPeriod(periodType: PeriodType, date: Date): Period {
        return blockingGetPeriodForPeriodTypeAndDate(periodType, date.toKotlinLocalDate(), 0)
    }

    /**
     * Get a period object specifying a periodType and a date in the period.
     * If the period does not exist in the database, it is inserted.
     *
     * @param periodType Period type
     * @param date       Date contained in the period
     * @return `Single` with the generated period.
     */
    @Deprecated(
        message = "Use rxGetPeriodForPeriodTypeAndDate instead",
        ReplaceWith(
            "rxGetPeriodForPeriodTypeAndDate(periodType, " + DATE_PARAM_AS_LOCAL_DATE + ")",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun getPeriodForPeriodTypeAndDate(periodType: PeriodType, date: Date): Single<Period> {
        return rxGetPeriodForPeriodTypeAndDate(periodType, date.toKotlinLocalDate())
    }

    @Deprecated(
        "Use rxGetPeriodForPeriodTypeAndDate(PeriodType, LocalDate). " + JAVA_DATE_DEPRECATION,
        ReplaceWith(
            "rxGetPeriodForPeriodTypeAndDate(periodType, " + DATE_PARAM_AS_LOCAL_DATE + ")",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun rxGetPeriodForPeriodTypeAndDate(periodType: PeriodType, date: Date): Single<Period> {
        return rxGetPeriodForPeriodTypeAndDate(periodType, date.toKotlinLocalDate())
    }

    fun rxGetPeriodForPeriodTypeAndDate(periodType: PeriodType, date: LocalDate): Single<Period> {
        return rxSingle { suspendGetPeriodForPeriodTypeAndDate(periodType, date) }
    }

    /**
     * Get a period object specifying a periodType and a date in the period.
     * If the period does not exist in the database, it is inserted.
     *
     * @param periodType   Period type
     * @param date         Date contained in the period
     * @param periodOffset Number of periods backwards or forwards relative to 'date'
     * @return `Single` with the generated period.
     */
    @Deprecated(
        message = "Use rxGetPeriodForPeriodTypeAndDate instead",
        ReplaceWith(
            "rxGetPeriodForPeriodTypeAndDate(periodType, " + DATE_PARAM_AS_LOCAL_DATE + ", periodOffset)",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun getPeriodForPeriodTypeAndDate(periodType: PeriodType, date: Date, periodOffset: Int): Single<Period> {
        return rxGetPeriodForPeriodTypeAndDate(periodType, date.toKotlinLocalDate(), periodOffset)
    }

    @Deprecated(
        "Use rxGetPeriodForPeriodTypeAndDate(PeriodType, LocalDate, Int). " + JAVA_DATE_DEPRECATION,
        ReplaceWith(
            "rxGetPeriodForPeriodTypeAndDate(periodType, " + DATE_PARAM_AS_LOCAL_DATE + ", periodOffset)",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun rxGetPeriodForPeriodTypeAndDate(periodType: PeriodType, date: Date, periodOffset: Int): Single<Period> {
        return rxGetPeriodForPeriodTypeAndDate(periodType, date.toKotlinLocalDate(), periodOffset)
    }

    fun rxGetPeriodForPeriodTypeAndDate(periodType: PeriodType, date: LocalDate, periodOffset: Int): Single<Period> {
        return rxSingle { suspendGetPeriodForPeriodTypeAndDate(periodType, date, periodOffset) }
    }

    /**
     * Get a period object specifying a periodType and a date in the period.
     * If the period does not exist in the database, it is inserted.
     *
     * @param periodType   Period type
     * @param date         Date contained in the period
     * @param periodOffset Number of periods backwards or forwards relative to 'date'
     * @return Period
     */
    @JvmOverloads
    @Throws(IllegalStateException::class)
    @Deprecated(
        "Use blockingGetPeriodForPeriodTypeAndDate(PeriodType, LocalDate, Int). " + JAVA_DATE_DEPRECATION,
        ReplaceWith(
            "blockingGetPeriodForPeriodTypeAndDate(periodType, " + DATE_PARAM_AS_LOCAL_DATE + ", periodOffset)",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun blockingGetPeriodForPeriodTypeAndDate(periodType: PeriodType, date: Date, periodOffset: Int = 0): Period {
        return blockingGetPeriodForPeriodTypeAndDate(periodType, date.toKotlinLocalDate(), periodOffset)
    }

    @JvmOverloads
    @Throws(IllegalStateException::class)
    fun blockingGetPeriodForPeriodTypeAndDate(periodType: PeriodType, date: LocalDate, periodOffset: Int = 0): Period {
        return runBlockingOnIO { suspendGetPeriodForPeriodTypeAndDate(periodType, date, periodOffset) }
    }

    @Deprecated(
        "Use suspendGetPeriodForPeriodTypeAndDate(PeriodType, LocalDate, Int). " + JAVA_DATE_DEPRECATION,
        ReplaceWith(
            "suspendGetPeriodForPeriodTypeAndDate(periodType, " + DATE_PARAM_AS_LOCAL_DATE + ", periodOffset)",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    suspend fun suspendGetPeriodForPeriodTypeAndDate(
        periodType: PeriodType,
        date: Date,
        periodOffset: Int = 0,
    ): Period {
        return suspendGetPeriodForPeriodTypeAndDate(periodType, date.toKotlinLocalDate(), periodOffset)
    }

    suspend fun suspendGetPeriodForPeriodTypeAndDate(
        periodType: PeriodType,
        date: LocalDate,
        periodOffset: Int = 0,
    ): Period {
        return parentPeriodGenerator.generatePeriod(periodType, date, periodOffset)?.also { period ->
            periodStore.selectByPeriodId(period.periodId()) ?: periodStore.updateOrInsertWhere(period)
        } ?: error("Generated period is null")
    }

    /**
     * Get a period object specifying a periodId.
     * If the periodId does not exist in the database, it is inserted.
     *
     * @param periodId Period id.
     * @return Period
     * @throws IllegalArgumentException if the periodId does not match any period
     */
    @Throws(IllegalArgumentException::class)
    fun blockingGetPeriodForPeriodId(periodId: String): Period {
        return runBlockingOnIO { suspendGetPeriodForPeriodId(periodId) }
    }

    @Throws(IllegalArgumentException::class)
    suspend fun suspendGetPeriodForPeriodId(periodId: String): Period {
        val periodType = periodTypeFromPeriodId(periodId)
        return suspendGetPeriodForPeriodTypeAndDate(periodType, periodParser.parse(periodId, periodType))
    }

    @Deprecated(message = "Use rxGetPeriodsForDataSet instead", ReplaceWith("rxGetPeriodsForDataSet(dataSetUid)"))
    fun getPeriodsForDataSet(dataSetUid: String): Single<List<Period>> {
        return periodForDataSetManager.getPeriodsForDataSet(dataSetUid)
    }

    fun rxGetPeriodsForDataSet(dataSetUid: String): Single<List<Period>> {
        return periodForDataSetManager.getPeriodsForDataSet(dataSetUid)
    }

    fun blockingGetPeriodsForDataSet(dataSetUid: String): List<Period> {
        return runBlockingOnIO { suspendGetPeriodsForDataSet(dataSetUid) }
    }

    suspend fun suspendGetPeriodsForDataSet(dataSetUid: String): List<Period> {
        return periodForDataSetManager.getPeriodsForDataSetInternal(dataSetUid)
    }

    companion object {
        /**
         * The number of days of the period, both ends included.
         */
        fun getDays(period: Period): Int {
            return period.startDate!!.daysUntil(period.endDate!!) + 1
        }
    }
}
