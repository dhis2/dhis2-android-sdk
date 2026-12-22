/*
 *  Copyright (c) 2004-2026, University of Oslo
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

package org.hisp.dhis.android.core.arch.javadate.internal

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.hisp.dhis.android.core.arch.dateformat.internal.FAST_PATH_YEARS
import org.hisp.dhis.android.core.arch.dateformat.internal.toInstantPreferringLaterOffset
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import kotlin.time.Instant

/*
 * Conversions between java.util.Date and the multiplatform date types, for the deprecated Date accessors only.
 * Local dates and date-times use the device time zone and give the same Date that SafeDateFormat gives for their text.
 */

internal const val JAVA_DATE_DEPRECATION =
    "java.util.Date accessors are deprecated by the KMP date migration (ANDROAPP-7940)."

/**
 * `ReplaceWith` expression, with public API only, for the `LocalDate` of a `Date` parameter named `date` in the device
 * time zone. It needs the imports `kotlin.time.Instant`, `kotlinx.datetime.TimeZone` and
 * `kotlinx.datetime.toLocalDateTime`.
 */
internal const val DATE_PARAM_AS_LOCAL_DATE =
    "Instant.fromEpochMilliseconds(date.time).toLocalDateTime(TimeZone.currentSystemDefault()).date"

private const val NANOS_PER_MILLI = 1_000_000

internal fun Instant.toJavaDate(): Date = Date(toEpochMilliseconds())

internal fun Date.toKotlinInstant(): Instant = Instant.fromEpochMilliseconds(time)

/**
 * A wall time repeated by a backward transition resolves to the later instant, and one in a gap moves forward by
 * the length of the gap, as `SimpleDateFormat` does.
 */
internal fun LocalDateTime.toJavaDate(): Date {
    return if (year in FAST_PATH_YEARS) {
        toInstantPreferringLaterOffset(TimeZone.currentSystemDefault()).toJavaDate()
    } else {
        deviceCalendar().apply {
            set(year, month.number - 1, day, hour, minute, second)
            set(Calendar.MILLISECOND, nanosecond / NANOS_PER_MILLI)
        }.time
    }
}

internal fun Date.toKotlinLocalDateTime(): LocalDateTime {
    val dateTime = toKotlinInstant().toLocalDateTime(TimeZone.currentSystemDefault())
    return if (dateTime.year in FAST_PATH_YEARS) {
        dateTime
    } else {
        deviceCalendar().apply { time = this@toKotlinLocalDateTime }.toLocalDateTime()
    }
}

/**
 * The start of the day, read as the date-time at midnight.
 */
internal fun LocalDate.toJavaDate(): Date = atTime(0, 0).toJavaDate()

internal fun Date.toKotlinLocalDate(): LocalDate = toKotlinLocalDateTime().date

/**
 * The last millisecond of the day, the end of a period before the migration.
 */
internal fun LocalDate.toJavaEndOfDayDate(): Date = Date(plus(1, DateTimeUnit.DAY).toJavaDate().time - 1)

/**
 * The lenient Gregorian calendar of `SimpleDateFormat`, for the years where it differs from kotlinx.
 */
private fun deviceCalendar(): Calendar {
    return GregorianCalendar(java.util.TimeZone.getDefault(), Locale.US).apply { clear() }
}

private fun Calendar.toLocalDateTime(): LocalDateTime {
    val yearOfEra = get(Calendar.YEAR)
    return LocalDateTime(
        if (get(Calendar.ERA) == GregorianCalendar.BC) 1 - yearOfEra else yearOfEra,
        get(Calendar.MONTH) + 1,
        get(Calendar.DAY_OF_MONTH),
        get(Calendar.HOUR_OF_DAY),
        get(Calendar.MINUTE),
        get(Calendar.SECOND),
        get(Calendar.MILLISECOND) * NANOS_PER_MILLI,
    )
}
