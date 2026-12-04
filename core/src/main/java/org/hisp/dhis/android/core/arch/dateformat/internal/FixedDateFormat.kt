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

package org.hisp.dhis.android.core.arch.dateformat.internal

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.number
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Positional parser and writer for the fixed formats the SDK stores and exchanges with the server:
 * `yyyy-MM-dd'T'HH:mm:ss.SSS`, the same with a space instead of `T`, `yyyy-MM-dd`, and
 * `yyyy-MM-dd'T'HH:mm:ss.SSS` followed by `Z`, `±hhmm` or `±hh:mm`.
 *
 * The parsers return `null` for any other shape or for an invalid field; each caller picks its fallback.
 */
@Suppress("MagicNumber", "TooManyFunctions")
internal object FixedDateFormat {
    const val DATE_TIME_SEPARATOR = 'T'
    const val SPACE_SEPARATOR = ' '

    private const val DATE_LENGTH = 10
    private const val DATE_TIME_LENGTH = 23
    private const val NANOS_PER_MILLI = 1_000_000
    private const val MAX_OFFSET_HOURS = 18
    private const val INVALID = -1

    fun parseDateTime(text: String, separator: Char = DATE_TIME_SEPARATOR): LocalDateTime? {
        return if (text.length == DATE_TIME_LENGTH) dateTimeAtStart(text, separator) else null
    }

    fun parseDate(text: String): LocalDate? {
        return if (text.length == DATE_LENGTH) dateAtStart(text) else null
    }

    /**
     * Parses a date-time followed by an offset, honouring the offset. A date-time without an offset returns `null`.
     */
    fun parseOffsetDateTime(text: String): Instant? {
        val offset = if (text.length > DATE_TIME_LENGTH) offsetAt(text, DATE_TIME_LENGTH) else null
        return offset?.let { dateTimeAtStart(text, DATE_TIME_SEPARATOR)?.toInstant(it) }
    }

    fun formatDateTime(dateTime: LocalDateTime, separator: Char = DATE_TIME_SEPARATOR): String {
        return StringBuilder(DATE_TIME_LENGTH + 1)
            .appendDate(dateTime.year, dateTime.month.number, dateTime.day)
            .append(separator)
            .appendPadded(dateTime.hour, 2).append(':')
            .appendPadded(dateTime.minute, 2).append(':')
            .appendPadded(dateTime.second, 2).append('.')
            .appendPadded(dateTime.nanosecond / NANOS_PER_MILLI, 3)
            .toString()
    }

    fun formatDate(date: LocalDate): String {
        return StringBuilder(DATE_LENGTH + 1).appendDate(date.year, date.month.number, date.day).toString()
    }

    private fun dateAtStart(text: String): LocalDate? {
        val year = number(text, 0, 4)
        val month = if (text[4] == '-') number(text, 5, 7) else INVALID
        val day = if (text[7] == '-') number(text, 8, 10) else INVALID
        val valid = year != INVALID && month in 1..12 && day in 1..daysInMonth(year, month)
        return if (valid) LocalDate(year, month, day) else null
    }

    private fun dateTimeAtStart(text: String, separator: Char): LocalDateTime? {
        val date = dateAtStart(text)
        val hasTimeShape = text[10] == separator && text[13] == ':' && text[16] == ':' && text[19] == '.'
        if (date == null || !hasTimeShape) return null

        val hour = number(text, 11, 13)
        val minute = number(text, 14, 16)
        val second = number(text, 17, 19)
        val millis = number(text, 20, 23)
        val valid = hour in 0..23 && minute in 0..59 && second in 0..59 && millis != INVALID
        return if (valid) {
            LocalDateTime(date.year, date.month.number, date.day, hour, minute, second, millis * NANOS_PER_MILLI)
        } else {
            null
        }
    }

    private fun offsetAt(text: String, start: Int): UtcOffset? {
        val sign = when (text[start]) {
            '+' -> 1
            '-' -> -1
            else -> 0
        }
        val minutesStart = when (text.length - start) {
            5 -> start + 3
            6 -> if (text[start + 3] == ':') start + 4 else INVALID
            else -> INVALID
        }
        val hours = number(text, start + 1, start + 3)
        val minutes = if (minutesStart == INVALID) INVALID else number(text, minutesStart, minutesStart + 2)
        val inRange = hours in 0..MAX_OFFSET_HOURS && minutes in 0..59 && hours * 60 + minutes <= MAX_OFFSET_HOURS * 60

        return when {
            text.length == start + 1 && text[start] == 'Z' -> UtcOffset.ZERO
            sign != 0 && inRange -> UtcOffset(hours = sign * hours, minutes = sign * minutes)
            else -> null
        }
    }

    private fun number(text: String, start: Int, end: Int): Int {
        var value = 0
        for (i in start until end) {
            val digit = if (i < text.length) text[i] - '0' else INVALID
            if (digit !in 0..9) return INVALID
            value = value * 10 + digit
        }
        return value
    }

    private fun daysInMonth(year: Int, month: Int): Int {
        return when (month) {
            2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
    }

    /**
     * Writes the year as kotlinx `year()` does: four digits in 0..9999, and an explicit sign outside that range.
     */
    private fun StringBuilder.appendDate(year: Int, month: Int, day: Int): StringBuilder {
        when {
            year in 0..9999 -> appendPadded(year, 4)
            year > 9999 -> append('+').append(year)
            else -> append('-').appendPadded(-year, 4)
        }
        return append('-').appendPadded(month, 2).append('-').appendPadded(day, 2)
    }

    private fun StringBuilder.appendPadded(value: Int, length: Int): StringBuilder {
        var digits = 1
        var limit = 10
        while (digits < length && value >= limit) {
            digits++
            limit *= 10
        }
        repeat(length - digits) { append('0') }
        return append(value)
    }
}

/**
 * Like [toInstant], but a wall time repeated by a backward transition resolves to the later instant, as
 * `SimpleDateFormat` does. A wall time in a gap moves forward by the length of the gap in both.
 */
internal fun LocalDateTime.toInstantPreferringLaterOffset(zone: TimeZone): Instant {
    val earlier = toInstant(zone)
    val offsetAfter = zone.offsetAt(earlier + 1.days)
    if (offsetAfter.totalSeconds >= zone.offsetAt(earlier).totalSeconds) return earlier

    val later = toInstant(offsetAfter)
    return if (zone.offsetAt(later) == offsetAfter) later else earlier
}
