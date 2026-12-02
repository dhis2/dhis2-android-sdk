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

import androidx.test.runner.AndroidJUnit4
import com.google.common.truth.Truth.assertWithMessage
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The equivalence check of `SafeDateFormatShould`, on the Android implementations of `java.util.TimeZone` and
 * `java.time`.
 */
@RunWith(AndroidJUnit4::class)
class SafeDateFormatIntegrationShould {

    private val originalZone: TimeZone = TimeZone.getDefault()

    @After
    fun tearDown() {
        TimeZone.setDefault(originalZone)
    }

    @Test
    fun parse_and_format_like_simple_date_format() {
        val mismatches = ZONES.flatMap { zone ->
            TimeZone.setDefault(TimeZone.getTimeZone(zone))
            val zoneId = ZoneId.of(zone)

            val aroundTransitions = transitionsOf(zoneId).flatMap { transition ->
                val start = transition.minus(2, ChronoUnit.HOURS)
                val instants = (0..4 * 60).flatMap { minute ->
                    val instant = start.plus(minute.toLong(), ChronoUnit.MINUTES)
                    listOf(instant, instant.plusMillis(59_999))
                }
                val firstWallTime = minOf(
                    start.atZone(zoneId).toLocalDateTime(),
                    start.plus(4, ChronoUnit.HOURS).atZone(zoneId).toLocalDateTime().minusHours(4),
                )
                val wallTimes = (0..6 * 60).map { firstWallTime.plusMinutes(it.toLong()) }
                PATTERNS.flatMap { pattern ->
                    val formatter = DateTimeFormatter.ofPattern(pattern, Locale.US)
                    instants.map { compareFormat(pattern, zone, Date.from(it)) } +
                        wallTimes.map { compareParse(pattern, zone, formatter.format(it)) }
                }
            }
            val everyDay = generateSequence(LocalDate.of(2019, 12, 31)) { it.plusDays(1) }
                .takeWhile { it <= LocalDate.of(2027, 1, 1) }
                .map { compareParse(DATE, zone, it.toString()) }
                .toList()
            val edges = EDGE_DATE_TIMES.flatMap { text ->
                listOf(
                    compareParse(DATE_TIME, zone, text),
                    compareFormat(DATE_TIME, zone, reference(DATE_TIME, zone).parse(text)!!),
                )
            }
            val fallbacks = FALLBACK_DATE_TIMES.map { compareParse(DATE_TIME, zone, it) }

            aroundTransitions + everyDay + edges + fallbacks
        }.filterNotNull()

        assertWithMessage(mismatches.take(MAX_REPORTED).joinToString("\n")).that(mismatches).isEmpty()
    }

    private fun compareParse(pattern: String, zone: String, text: String): String? {
        val expected = runCatching { reference(pattern, zone).parse(text)!! }
        val actual = runCatching { SafeDateFormat(pattern).parse(text) }
        val same = expected.getOrNull() == actual.getOrNull() &&
            expected.exceptionOrNull()?.javaClass == actual.exceptionOrNull()?.javaClass
        return if (same) null else "$zone parse '$text' with $pattern: expected $expected, got $actual"
    }

    private fun compareFormat(pattern: String, zone: String, date: Date): String? {
        val expected = reference(pattern, zone).format(date)
        val actual = SafeDateFormat(pattern).format(date)
        return if (expected == actual) {
            null
        } else {
            "$zone format ${date.time} with $pattern: expected $expected, got $actual"
        }
    }

    private fun reference(pattern: String, zone: String) = SimpleDateFormat(pattern, Locale.US).apply {
        timeZone = TimeZone.getTimeZone(zone)
    }

    private fun transitionsOf(zoneId: ZoneId): List<Instant> {
        val end = Instant.parse("2027-01-01T00:00:00Z")
        return generateSequence(zoneId.rules.nextTransition(Instant.parse("2020-01-01T00:00:00Z"))) {
            zoneId.rules.nextTransition(it.instant)
        }.map { it.instant }.takeWhile { it < end }.toList()
    }

    private companion object {
        const val DATE_TIME = "yyyy-MM-dd'T'HH:mm:ss.SSS"
        const val DATE = "yyyy-MM-dd"
        const val MAX_REPORTED = 20

        val PATTERNS = listOf(DATE_TIME, "yyyy-MM-dd HH:mm:ss.SSS", DATE)

        val ZONES = listOf(
            "Europe/Madrid",
            "America/New_York",
            "America/Santiago",
            "Asia/Kolkata",
            "Pacific/Chatham",
            "Africa/Casablanca",
            "Australia/Lord_Howe",
            "Europe/Dublin",
        )

        val EDGE_DATE_TIMES = listOf(
            "2024-02-29T23:59:59.999",
            "2000-02-29T00:00:00.000",
            "1969-12-31T23:59:59.999",
            "1970-01-01T00:00:00.000",
            "1950-06-15T08:30:00.000",
            "1918-04-15T12:00:00.000",
            "1902-01-01T00:00:00.000",
            "1901-12-31T23:59:59.999",
            "1901-01-01T00:00:00.000",
            "1900-01-01T00:00:00.000",
            "1850-07-01T12:00:00.000",
            "1582-10-04T00:00:00.000",
            "2038-01-19T03:14:07.999",
            "2100-03-28T02:30:00.000",
            "9999-12-31T23:59:59.999",
        )

        val FALLBACK_DATE_TIMES = listOf(
            "2024-01-15T10:30:00.000Z",
            "2024-01-15T10:30:00.000+0100",
            "2024-13-01T00:00:00.000",
            "2024-02-30T00:00:00.000",
            "2024-01-15T24:00:00.000",
            "2024-01-15T10:30:00",
            "2024-01-15",
            "",
        )
    }
}
