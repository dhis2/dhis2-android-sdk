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

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.hisp.dhis.android.core.arch.helpers.DateUtils
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.text.ParseException
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Compares the positional fast path with `SimpleDateFormat`, the implementation it replaces.
 */
@RunWith(JUnit4::class)
class SafeDateFormatShould {

    private val originalZone: TimeZone = TimeZone.getDefault()

    @After
    fun tearDown() {
        TimeZone.setDefault(originalZone)
    }

    @Test
    fun parse_and_format_like_simple_date_format_around_every_transition() {
        val mismatches = ZONES.flatMap { zone ->
            inZone(zone) {
                transitionsOf(zone).flatMap { transition ->
                    DATE_TIME_PATTERNS.flatMap { pattern ->
                        wallTimesAround(transition, zone, pattern).map { compareParse(pattern, zone, it) } +
                            instantsAround(transition).map { compareFormat(pattern, zone, it) }
                    }
                }
            }
        }.filterNotNull()

        assertWithMessage(mismatches.take(MAX_REPORTED).joinToString("\n")).that(mismatches).isEmpty()
    }

    @Test
    fun parse_and_format_dates_like_simple_date_format_every_day() {
        val mismatches = ZONES.flatMap { zone ->
            inZone(zone) {
                generateSequence(LocalDate(2019, 12, 31)) { it.plusDay() }
                    .takeWhile { it <= LocalDate(2027, 1, 1) }
                    .flatMap { day ->
                        val text = day.toString()
                        val reference = reference(DATE, zone)
                        sequenceOf(
                            compareParse(DATE, zone, text),
                            compareFormat(DATE, zone, reference.parse(text)!!),
                            compareFormat(DATE, zone, Date(reference.parse(text)!!.time + HALF_DAY_MILLIS)),
                        )
                    }
                    .toList()
            }
        }.filterNotNull()

        assertWithMessage(mismatches.take(MAX_REPORTED).joinToString("\n")).that(mismatches).isEmpty()
    }

    @Test
    fun parse_and_format_edge_dates_like_simple_date_format_in_every_zone() {
        val mismatches = ZoneId.getAvailableZoneIds().sorted().flatMap { zone ->
            inZone(zone) {
                EDGE_DATE_TIMES.flatMap { text ->
                    val date = reference(DATE_TIME, zone).parse(text)!!
                    if (isJdkZoneInfoDefect(zone, date)) {
                        emptyList()
                    } else {
                        listOf(compareParse(DATE_TIME, zone, text), compareFormat(DATE_TIME, zone, date))
                    }
                }
            }
        }.filterNotNull()

        assertWithMessage(mismatches.take(MAX_REPORTED).joinToString("\n")).that(mismatches).isEmpty()
    }

    @Test
    fun leave_other_strings_to_simple_date_format() {
        val mismatches = ZONES.flatMap { zone ->
            inZone(zone) {
                FALLBACK_DATE_TIMES.map { compareParse(DATE_TIME, zone, it) } +
                    FALLBACK_DATES.map { compareParse(DATE, zone, it) }
            }
        }.filterNotNull()

        assertWithMessage(mismatches.joinToString("\n")).that(mismatches).isEmpty()
    }

    @Test
    fun throw_parse_exception_for_unparseable_strings() {
        assertThrows(ParseException::class.java) { DateUtils.DATE_FORMAT.parse("not a date") }
        assertThrows(ParseException::class.java) { DateUtils.DATE_FORMAT.parseInstant("") }
        assertThrows(ParseException::class.java) { DateUtils.DATE_FORMAT.parseLocalDateTime("2024") }
    }

    @Test
    fun read_the_device_time_zone_on_each_call() {
        val text = "2024-01-15T10:30:00.000"
        val fallbackText = "2024-01-15T10:30:00.000Z"

        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))
        val inMadrid = DateUtils.DATE_FORMAT.parse(text)
        val fallbackInMadrid = DateUtils.DATE_FORMAT.parse(fallbackText)

        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        assertThat(DateUtils.DATE_FORMAT.parse(text).time - inMadrid.time).isEqualTo(6 * HOUR_MILLIS)
        assertThat(DateUtils.DATE_FORMAT.parse(fallbackText).time - fallbackInMadrid.time).isEqualTo(6 * HOUR_MILLIS)
        assertThat(DateUtils.DATE_FORMAT.format(inMadrid)).isEqualTo("2024-01-15T04:30:00.000")
        assertThat(DateUtils.DATE_FORMAT.raw().timeZone.id).isEqualTo("America/New_York")
    }

    @Test
    fun keep_the_text_of_local_date_times_in_a_gap_or_an_overlap() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))

        listOf("2024-03-31T02:30:00.000", "2024-10-27T02:30:00.000").forEach { text ->
            val dateTime = DateUtils.DATE_FORMAT.parseLocalDateTime(text)

            assertThat(DateUtils.DATE_FORMAT.format(dateTime)).isEqualTo(text)
        }
        assertThat(DateUtils.DATE_FORMAT.format(DateUtils.DATE_FORMAT.parse("2024-03-31T02:30:00.000")))
            .isEqualTo("2024-03-31T03:30:00.000")
    }

    @Test
    fun parse_and_format_kotlinx_types() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))

        val instant = DateUtils.DATE_FORMAT.parseInstant("2024-03-12T14:35:27.123")
        assertThat(instant).isEqualTo(kotlin.time.Instant.parse("2024-03-12T09:05:27.123Z"))
        assertThat(DateUtils.DATE_FORMAT.format(instant)).isEqualTo("2024-03-12T14:35:27.123")
        assertThat(DateUtils.SPACE_DATE_FORMAT.format(instant)).isEqualTo("2024-03-12 14:35:27.123")
        assertThat(DateUtils.SIMPLE_DATE_FORMAT.format(instant)).isEqualTo("2024-03-12")

        assertThat(DateUtils.DATE_FORMAT.parseLocalDateTime("2024-03-12T14:35:27.123"))
            .isEqualTo(LocalDateTime(2024, 3, 12, 14, 35, 27, 123_000_000))
        assertThat(DateUtils.DATE_FORMAT.parseLocalDate("2024-03-12T14:35:27.123")).isEqualTo(LocalDate(2024, 3, 12))
        assertThat(DateUtils.SIMPLE_DATE_FORMAT.parseLocalDate("2024-03-12")).isEqualTo(LocalDate(2024, 3, 12))
        assertThat(DateUtils.SIMPLE_DATE_FORMAT.parseLocalDate("2024-03-12T14:35:27.123"))
            .isEqualTo(LocalDate(2024, 3, 12))

        assertThat(DateUtils.DATE_FORMAT.format(LocalDate(2024, 3, 12))).isEqualTo("2024-03-12T00:00:00.000")
        assertThat(DateUtils.SIMPLE_DATE_FORMAT.format(LocalDate(2024, 3, 12))).isEqualTo("2024-03-12")
        assertThat(DateUtils.SIMPLE_DATE_FORMAT.format(LocalDateTime(2024, 3, 12, 23, 59))).isEqualTo("2024-03-12")
    }

    @Test
    fun keep_simple_date_format_for_other_patterns() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))
        val format = SafeDateFormat("dd/MM/yyyy HH:mm")
        val instant = kotlin.time.Instant.parse("2024-03-12T13:35:00Z")

        assertThat(format.format(instant)).isEqualTo("12/03/2024 14:35")
        assertThat(format.parseInstant("12/03/2024 14:35")).isEqualTo(instant)
        assertThat(format.parseLocalDateTime("12/03/2024 14:35")).isEqualTo(LocalDateTime(2024, 3, 12, 14, 35))
        assertThat(format.format(LocalDateTime(2024, 3, 12, 14, 35))).isEqualTo("12/03/2024 14:35")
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

    private fun <T> inZone(zone: String, block: () -> List<T>): List<T> {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        return block()
    }

    private fun transitionsOf(zone: String): List<Instant> {
        val rules = ZoneId.of(zone).rules
        val end = Instant.parse("2027-01-01T00:00:00Z")
        return generateSequence(rules.nextTransition(Instant.parse("2020-01-01T00:00:00Z"))) {
            rules.nextTransition(it.instant)
        }.map { it.instant }.takeWhile { it < end }.toList()
    }

    private fun wallTimesAround(transition: Instant, zone: String, pattern: String): List<String> {
        val zoneId = ZoneId.of(zone)
        val before = transition.minusSeconds(1).atZone(zoneId).toLocalDateTime()
        val after = transition.atZone(zoneId).toLocalDateTime()
        val start = minOf(before, after).minusHours(2).truncatedTo(ChronoUnit.MINUTES)
        val end = maxOf(before, after).plusHours(2)
        val formatter = DateTimeFormatter.ofPattern(pattern, Locale.US)
        return generateSequence(start) { it.plusMinutes(1) }.takeWhile { it <= end }.flatMap { minute ->
            sequenceOf(minute, minute.plusSeconds(59).plusNanos(999_000_000))
        }.map { formatter.format(it) }.toList()
    }

    private fun instantsAround(transition: Instant): List<Date> {
        val start = transition.minus(2, ChronoUnit.HOURS)
        return (0..4 * 60).flatMap { minute ->
            val instant = start.plus(minute.toLong(), ChronoUnit.MINUTES)
            listOf(Date.from(instant), Date.from(instant.plusMillis(59_999)))
        }
    }

    /**
     * After 2037, the end of its transition table, the JDK `java.util.TimeZone` gets the offset of some zones wrong
     * (Africa/Windhoek, whose rules use negative DST, stays at +01:00). `java.time` and Android follow the tz
     * database, so these cases are not compared.
     */
    private fun isJdkZoneInfoDefect(zone: String, date: Date): Boolean {
        val instant = date.toInstant()
        val javaUtilOffsetMillis = TimeZone.getTimeZone(zone).getOffset(date.time)
        val tzdbOffsetMillis = ZoneId.of(zone).rules.getOffset(instant).totalSeconds * 1000
        return instant.atZone(ZoneId.of("UTC")).year > 2037 && javaUtilOffsetMillis != tzdbOffsetMillis
    }

    private fun LocalDate.plusDay(): LocalDate = LocalDate.fromEpochDays(toEpochDays() + 1)

    private companion object {
        const val DATE_TIME = "yyyy-MM-dd'T'HH:mm:ss.SSS"
        const val SPACE_DATE_TIME = "yyyy-MM-dd HH:mm:ss.SSS"
        const val DATE = "yyyy-MM-dd"
        const val HOUR_MILLIS = 3_600_000L
        const val HALF_DAY_MILLIS = 12 * HOUR_MILLIS
        const val MAX_REPORTED = 20

        val DATE_TIME_PATTERNS = listOf(DATE_TIME, SPACE_DATE_TIME)

        val ZONES = listOf(
            "Europe/Madrid",
            "America/New_York",
            "America/Santiago",
            "Asia/Kolkata",
            "Pacific/Chatham",
            "Africa/Casablanca",
            "Australia/Lord_Howe",
            "Europe/Dublin",
            "UTC",
        )

        val EDGE_DATE_TIMES = listOf(
            "2020-02-29T12:00:00.000",
            "2024-02-29T23:59:59.999",
            "2000-02-29T00:00:00.000",
            "1900-01-01T00:00:00.000",
            "1900-01-01T12:00:00.000",
            "1900-12-31T23:59:59.999",
            "1901-01-01T00:00:00.000",
            "1900-02-28T23:59:59.999",
            "1900-03-01T00:00:00.000",
            "1969-12-31T23:59:59.999",
            "1970-01-01T00:00:00.000",
            "1950-06-15T08:30:00.000",
            "1901-12-13T20:45:52.000",
            "1901-12-31T23:59:59.999",
            "1902-01-01T00:00:00.000",
            "1905-06-15T12:00:00.000",
            "1918-04-15T12:00:00.000",
            "1940-06-15T12:00:00.000",
            "1899-12-31T23:59:59.999",
            "1850-07-01T12:00:00.000",
            "1600-01-01T00:00:00.000",
            "1583-01-01T00:00:00.000",
            "1582-12-31T23:59:59.999",
            "1582-10-15T00:00:00.000",
            "1582-10-04T00:00:00.000",
            "1000-01-01T00:00:00.000",
            "0001-01-01T00:00:00.000",
            "2038-01-19T03:14:07.999",
            "2100-03-28T02:30:00.000",
            "2100-10-31T02:30:00.000",
            "9999-12-31T23:59:59.999",
        )

        val FALLBACK_DATE_TIMES = listOf(
            "2024-01-15T10:30:00.000Z",
            "2024-01-15T10:30:00.000+0100",
            "2024-01-15T10:30:00.000+01:00",
            "2024-01-15T10:30:00.123456",
            "2024-13-01T00:00:00.000",
            "2024-02-30T00:00:00.000",
            "2023-02-29T00:00:00.000",
            "2024-01-15T24:00:00.000",
            "2024-01-15T10:60:00.000",
            "2024-01-15T10:30:60.000",
            "2024-01-15T10:30:00.1",
            "2024-01-15T10:30:00",
            "2024-01-15",
            "2024-01-15 10:30:00.000",
            "2024-1-15T10:30:00.000",
            "+2024-01-15T10:30:00.000",
            "2024-01-15T10:30:00.-00",
            " 2024-01-15T10:30:0.000",
            "abcd-ef-ghTij:kl:mn.opq",
            "",
        )

        val FALLBACK_DATES = listOf(
            "2024-01-15T10:30:00.000",
            "2024-02-30",
            "2024-13-01",
            "2024-1-15",
            "20240115",
            "",
        )
    }
}
