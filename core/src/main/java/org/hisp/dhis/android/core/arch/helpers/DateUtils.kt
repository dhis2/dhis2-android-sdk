/*
 *  Copyright (c) 2004-2024, University of Oslo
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
package org.hisp.dhis.android.core.arch.helpers

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.format.char
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.hisp.dhis.android.core.arch.dateformat.internal.SafeDateFormat
import org.hisp.dhis.android.core.arch.javadate.internal.DATE_PARAM_AS_LOCAL_DATE
import org.hisp.dhis.android.core.arch.javadate.internal.JAVA_DATE_DEPRECATION
import org.hisp.dhis.android.core.arch.javadate.internal.toJavaDate
import org.hisp.dhis.android.core.arch.javadate.internal.toJavaEndOfDayDate
import org.hisp.dhis.android.core.period.Period
import org.hisp.dhis.android.core.period.PeriodType
import java.util.Date
import kotlin.time.Instant

@Suppress("TooManyFunctions")
object DateUtils {

    private const val MILLISECOND_DIGITS = 3

    @JvmField
    val DATE_FORMAT = SafeDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS")

    @JvmField
    val KTX_DATE_FORMAT = LocalDateTime.Format {
        year()
        char('-')
        monthNumber()
        char('-')
        day()
        char('T')
        hour()
        char(':')
        minute()
        char(':')
        second()
        char('.')
        secondFraction(MILLISECOND_DIGITS)
    }

    private val COMPACT_DATE_TIME_FORMAT = LocalDateTime.Format {
        year()
        monthNumber()
        day()
        char('-')
        hour()
        minute()
        second()
    }

    @JvmField
    val SPACE_DATE_FORMAT = SafeDateFormat("yyyy-MM-dd HH:mm:ss.SSS")

    @JvmField
    val SIMPLE_DATE_FORMAT = SafeDateFormat("yyyy-MM-dd")

    @JvmStatic
    @Deprecated(
        "Use dateWithOffset(LocalDate, Int, PeriodType). " + JAVA_DATE_DEPRECATION,
        ReplaceWith(
            "DateUtils.dateWithOffset(" + DATE_PARAM_AS_LOCAL_DATE + ", periods, periodType)",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun dateWithOffset(date: Date, periods: Int, periodType: PeriodType): Date {
        val (amount, unit) = offsetOf(periods, periodType)
        return date.toKtxInstant().plus(amount, unit, TimeZone.currentSystemDefault()).toJavaDate()
    }

    @Deprecated(
        "Use dateWithOffset(LocalDate, Int, PeriodType): it is calendar arithmetic. " + JAVA_DATE_DEPRECATION,
        ReplaceWith(
            "DateUtils.dateWithOffset(instant.toLocalDateTime(TimeZone.currentSystemDefault()).date, periods, " +
                "periodType)",
            "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun dateWithOffset(instant: Instant, periods: Int, periodType: PeriodType): Instant {
        val (amount, unit) = offsetOf(periods, periodType)
        return instant.plus(amount, unit, TimeZone.currentSystemDefault())
    }

    @JvmStatic
    fun dateWithOffset(date: LocalDate, periods: Int, periodType: PeriodType): LocalDate {
        val (amount, unit) = offsetOf(periods, periodType)
        return date.plus(amount, unit)
    }

    @Suppress("MagicNumber")
    private fun offsetOf(periods: Int, periodType: PeriodType): Pair<Int, DateTimeUnit.DateBased> {
        return when (periodType) {
            PeriodType.Daily -> periods to DateTimeUnit.DAY
            PeriodType.Weekly,
            PeriodType.WeeklyWednesday,
            PeriodType.WeeklyThursday,
            PeriodType.WeeklyFriday,
            PeriodType.WeeklySaturday,
            PeriodType.WeeklySunday,
            -> periods to DateTimeUnit.WEEK

            PeriodType.BiWeekly -> periods * 2 to DateTimeUnit.WEEK
            PeriodType.Monthly -> periods to DateTimeUnit.MONTH
            PeriodType.BiMonthly -> periods * 2 to DateTimeUnit.MONTH
            PeriodType.Quarterly,
            PeriodType.QuarterlyNov,
            -> periods * 3 to DateTimeUnit.MONTH

            PeriodType.SixMonthly,
            PeriodType.SixMonthlyApril,
            PeriodType.SixMonthlyNov,
            -> periods * 6 to DateTimeUnit.MONTH

            PeriodType.Yearly,
            PeriodType.FinancialFeb,
            PeriodType.FinancialApril,
            PeriodType.FinancialJuly,
            PeriodType.FinancialAug,
            PeriodType.FinancialSep,
            PeriodType.FinancialOct,
            PeriodType.FinancialNov,
            -> periods to DateTimeUnit.YEAR
        }
    }

    @JvmStatic
    @Deprecated(
        "Use the startDate property (LocalDate) of the periods. " + JAVA_DATE_DEPRECATION,
        ReplaceWith("periods.mapNotNull { it.startDate }.minOrNull()"),
    )
    fun getStartDate(periods: List<Period>): Date? {
        return periods.mapNotNull { it.startDate }.minOrNull()?.toJavaDate()
    }

    /**
     * The last millisecond of the latest end day.
     */
    @JvmStatic
    @Deprecated(
        "Use the endDate property (LocalDate) of the periods. " + JAVA_DATE_DEPRECATION,
        ReplaceWith("periods.mapNotNull { it.endDate }.maxOrNull()"),
    )
    fun getEndDate(periods: List<Period>): Date? {
        return periods.mapNotNull { it.endDate }.maxOrNull()?.toJavaEndOfDayDate()
    }

    @JvmStatic
    @Deprecated(
        "Use addMonths(LocalDate, Int). " + JAVA_DATE_DEPRECATION,
        ReplaceWith(
            "DateUtils.addMonths(" + DATE_PARAM_AS_LOCAL_DATE + ", amount)",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun addMonths(date: Date, amount: Int): Date {
        return date.toKtxInstant().plus(amount, DateTimeUnit.MONTH, TimeZone.currentSystemDefault()).toJavaDate()
    }

    @Deprecated(
        "Use addMonths(LocalDate, Int): it is calendar arithmetic. " + JAVA_DATE_DEPRECATION,
        ReplaceWith(
            "DateUtils.addMonths(instant.toLocalDateTime(TimeZone.currentSystemDefault()).date, amount)",
            "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun addMonths(instant: Instant, amount: Int): Instant {
        return instant.plus(amount, DateTimeUnit.MONTH, TimeZone.currentSystemDefault())
    }

    @JvmStatic
    fun addMonths(date: LocalDate, amount: Int): LocalDate {
        return date.plus(amount, DateTimeUnit.MONTH)
    }

    internal fun Int.zeroPrefixed(length: Int = 2): String = this.toString().padStart(length, '0')

    /**
     * `yyyyMMdd-HHmmss` in the device time zone.
     */
    internal fun formatCompactDateTime(instant: Instant): String {
        return COMPACT_DATE_TIME_FORMAT.format(instant.toLocalDateTime(TimeZone.currentSystemDefault()))
    }

    /**
     * The last millisecond of the day, the stored end of a period.
     */
    @Suppress("MagicNumber")
    internal fun LocalDate.atEndOfDay(): LocalDateTime = atTime(23, 59, 59, 999_000_000)

    internal fun LocalDate.atStartOfDayInSystem(): Instant {
        return this.atStartOfDayIn(TimeZone.currentSystemDefault())
    }

    internal fun Date.toKtxInstant(): Instant {
        return Instant.fromEpochMilliseconds(this.time)
    }

    internal fun Instant.toJavaDate(): Date {
        return Date(this.toEpochMilliseconds())
    }
}
