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

package org.hisp.dhis.android.core.arch.dateformat.internal

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toLocalDateTime
import org.hisp.dhis.android.core.arch.dateformat.internal.FixedDateFormat.DATE_TIME_SEPARATOR
import org.hisp.dhis.android.core.arch.dateformat.internal.FixedDateFormat.SPACE_SEPARATOR
import org.hisp.dhis.android.core.arch.helpers.DateUtils.toJavaDate
import org.hisp.dhis.android.core.arch.helpers.DateUtils.toKtxInstant
import java.text.DateFormat
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Instant

/**
 * Parses and formats dates in the device time zone, read on each call.
 *
 * The fixed formats of the SDK (`yyyy-MM-dd'T'HH:mm:ss.SSS`, `yyyy-MM-dd HH:mm:ss.SSS` and `yyyy-MM-dd`) are read
 * and written by position, with the same result as `SimpleDateFormat`, which stays as the fallback for any other
 * string or pattern.
 */
class SafeDateFormat(private val pattern: String) {

    private val shape: FixedShape? = FixedShape.entries.firstOrNull { it.pattern == pattern }

    private val dateFormat: ThreadLocal<DateFormat> = object : ThreadLocal<DateFormat>() {
        override fun initialValue(): DateFormat = SimpleDateFormat(pattern, Locale.US)
    }

    private val threadFormat: DateFormat
        get() = requireNotNull(dateFormat.get()).apply { timeZone = java.util.TimeZone.getDefault() }

    @Throws(ParseException::class)
    fun parse(pattern: String): Date = parseInstant(pattern).toJavaDate()

    fun format(date: Date): String = format(date.toKtxInstant())

    fun raw(): DateFormat = threadFormat

    /**
     * In a wall time repeated by a backward transition, the later instant is returned, as `SimpleDateFormat` does.
     */
    @Throws(ParseException::class)
    internal fun parseInstant(text: String): Instant {
        val dateTime = shape?.parse(text)?.takeIf { it.year in FAST_PATH_YEARS }
        return dateTime?.toInstantPreferringLaterOffset(TimeZone.currentSystemDefault())
            ?: fallbackParse(text).toKtxInstant()
    }

    /**
     * Reads the fields of the text with no time zone, so the text formats back unchanged.
     */
    @Throws(ParseException::class)
    internal fun parseLocalDateTime(text: String): LocalDateTime {
        return shape?.parse(text)
            ?: fallbackParse(text).toKtxInstant().toLocalDateTime(TimeZone.currentSystemDefault())
    }

    @Throws(ParseException::class)
    internal fun parseLocalDate(text: String): LocalDate = parseLocalDateTime(text).date

    internal fun format(instant: Instant): String {
        val dateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
        return if (shape != null && dateTime.year in FAST_PATH_YEARS) {
            shape.format(dateTime)
        } else {
            threadFormat.format(instant.toJavaDate())
        }
    }

    internal fun format(dateTime: LocalDateTime): String {
        return shape?.format(dateTime)
            ?: format(dateTime.toInstantPreferringLaterOffset(TimeZone.currentSystemDefault()))
    }

    internal fun format(date: LocalDate): String = format(date.atTime(0, 0))

    private fun fallbackParse(text: String): Date = checkNotNull(threadFormat.parse(text))

    private enum class FixedShape(val pattern: String) {
        DATE_TIME("yyyy-MM-dd'T'HH:mm:ss.SSS"),
        SPACE_DATE_TIME("yyyy-MM-dd HH:mm:ss.SSS"),
        DATE("yyyy-MM-dd"),
        ;

        fun parse(text: String): LocalDateTime? = when (this) {
            DATE_TIME -> FixedDateFormat.parseDateTime(text, DATE_TIME_SEPARATOR)
            SPACE_DATE_TIME -> FixedDateFormat.parseDateTime(text, SPACE_SEPARATOR)
            DATE -> FixedDateFormat.parseDate(text)?.atTime(0, 0)
        }

        fun format(dateTime: LocalDateTime): String = when (this) {
            DATE_TIME -> FixedDateFormat.formatDateTime(dateTime, DATE_TIME_SEPARATOR)
            SPACE_DATE_TIME -> FixedDateFormat.formatDateTime(dateTime, SPACE_SEPARATOR)
            DATE -> FixedDateFormat.formatDate(dateTime.date)
        }
    }
}

/**
 * Years in which `SimpleDateFormat` gives the same result as kotlinx. `java.util.TimeZone` has no transitions before
 * 1900 on the JVM and before 1901-12-13 on Android, and `SimpleDateFormat` uses the Julian calendar before 1583.
 */
@Suppress("MagicNumber")
internal val FAST_PATH_YEARS = 1902..9999
