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
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toInstant
import org.hisp.dhis.android.core.arch.helpers.DateUtils.KTX_DATE_FORMAT
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import kotlin.time.Instant

@RunWith(JUnit4::class)
class FixedDateFormatShould {

    @Test
    fun parse_date_times_by_position() {
        assertThat(FixedDateFormat.parseDateTime("2024-03-12T14:35:27.123"))
            .isEqualTo(LocalDateTime(2024, 3, 12, 14, 35, 27, 123_000_000))
        assertThat(FixedDateFormat.parseDateTime("2024-03-12 14:35:27.009", ' '))
            .isEqualTo(LocalDateTime(2024, 3, 12, 14, 35, 27, 9_000_000))
        assertThat(FixedDateFormat.parseDateTime("0001-01-01T00:00:00.000")).isEqualTo(LocalDateTime(1, 1, 1, 0, 0))
        assertThat(FixedDateFormat.parseDateTime("9999-12-31T23:59:59.999"))
            .isEqualTo(LocalDateTime(9999, 12, 31, 23, 59, 59, 999_000_000))
        assertThat(FixedDateFormat.parseDate("2024-02-29")).isEqualTo(LocalDate(2024, 2, 29))
    }

    @Test
    fun return_null_for_other_shapes_or_invalid_fields() {
        listOf(
            "2024-03-12T14:35:27.12",
            "2024-03-12T14:35:27.1234",
            "2024-03-12 14:35:27.123",
            "2024-03-12T14:35:27,123",
            "2024/03/12T14:35:27.123",
            "2024-3-12T14:35:27.1234",
            "2024-03-12T14:35:27.12a",
            "-024-03-12T14:35:27.123",
            "2024-00-12T14:35:27.123",
            "2024-13-12T14:35:27.123",
            "2023-02-29T14:35:27.123",
            "2024-04-31T14:35:27.123",
            "2024-03-12T24:00:00.000",
            "2024-03-12T14:60:27.123",
            "2024-03-12T14:35:60.123",
            "2024-03-12T14:35:27.123Z",
            "",
        ).forEach { assertThat(FixedDateFormat.parseDateTime(it)).isNull() }

        listOf("2024-03-12T00:00:00.000", "2024-3-12", "2024-02-30", "2100-02-29", "20240312", "2024-03-1a")
            .forEach { assertThat(FixedDateFormat.parseDate(it)).isNull() }
    }

    @Test
    fun parse_date_times_honouring_their_offset() {
        val expected = Instant.parse("2024-03-12T14:35:27.123Z")

        assertThat(FixedDateFormat.parseOffsetDateTime("2024-03-12T14:35:27.123Z")).isEqualTo(expected)
        assertThat(FixedDateFormat.parseOffsetDateTime("2024-03-12T14:35:27.123+0000")).isEqualTo(expected)
        assertThat(FixedDateFormat.parseOffsetDateTime("2024-03-12T15:35:27.123+0100")).isEqualTo(expected)
        assertThat(FixedDateFormat.parseOffsetDateTime("2024-03-12T09:35:27.123-0500")).isEqualTo(expected)
        assertThat(FixedDateFormat.parseOffsetDateTime("2024-03-12T20:05:27.123+05:30")).isEqualTo(expected)
        assertThat(FixedDateFormat.parseOffsetDateTime("2024-03-13T08:35:27.123+18:00")).isEqualTo(expected)
        assertThat(FixedDateFormat.parseOffsetDateTime("2011-01-11T00:00:00.000+0000"))
            .isEqualTo(Instant.parse("2011-01-11T00:00:00Z"))
    }

    @Test
    fun return_null_for_date_times_without_a_valid_offset() {
        listOf(
            "2024-03-12T14:35:27.123",
            "2024-03-12T14:35:27.123z",
            "2024-03-12T14:35:27.123ZZ",
            "2024-03-12T14:35:27.123+01",
            "2024-03-12T14:35:27.123+010",
            "2024-03-12T14:35:27.123 0100",
            "2024-03-12T14:35:27.123+01:0",
            "2024-03-12T14:35:27.123+01-00",
            "2024-03-12T14:35:27.123+1900",
            "2024-03-12T14:35:27.123+1801",
            "2024-03-12T14:35:27.123+0160",
            "2024-03-12T14:35:27+0100",
            "2024-13-12T14:35:27.123+0100",
        ).forEach { assertThat(FixedDateFormat.parseOffsetDateTime(it)).isNull() }
    }

    @Test
    fun format_with_zero_padding() {
        assertThat(FixedDateFormat.formatDateTime(LocalDateTime(2024, 3, 2, 4, 5, 6, 7_000_000)))
            .isEqualTo("2024-03-02T04:05:06.007")
        assertThat(FixedDateFormat.formatDateTime(LocalDateTime(987, 10, 12, 14, 35, 27, 120_999_999), ' '))
            .isEqualTo("0987-10-12 14:35:27.120")
        assertThat(FixedDateFormat.formatDate(LocalDate(5, 1, 31))).isEqualTo("0005-01-31")
    }

    @Test
    fun format_like_the_kotlinx_date_time_format() {
        listOf(
            LocalDateTime(2024, 3, 12, 14, 35, 27, 123_456_789),
            LocalDateTime(0, 1, 1, 0, 0),
            LocalDateTime(9999, 12, 31, 23, 59, 59, 999_999_999),
            LocalDateTime(10000, 1, 1, 0, 0),
            LocalDateTime(-1, 12, 31, 23, 59),
            LocalDateTime(-12345, 6, 15, 12, 0),
        ).forEach { assertThat(FixedDateFormat.formatDateTime(it)).isEqualTo(it.format(KTX_DATE_FORMAT)) }
    }

    @Test
    fun resolve_repeated_wall_times_to_the_later_instant() {
        val zone = TimeZone.of("Europe/Madrid")
        val repeated = LocalDateTime(2024, 10, 27, 2, 30)

        assertThat(repeated.toInstantPreferringLaterOffset(zone)).isEqualTo(Instant.parse("2024-10-27T01:30:00Z"))
        assertThat(repeated.toInstant(zone)).isEqualTo(Instant.parse("2024-10-27T00:30:00Z"))
    }

    @Test
    fun resolve_other_wall_times_like_kotlinx() {
        val zone = TimeZone.of("Europe/Madrid")
        listOf(
            LocalDateTime(2024, 3, 31, 2, 30),
            LocalDateTime(2024, 10, 26, 2, 30),
            LocalDateTime(2024, 10, 27, 1, 59, 59, 999_000_000),
            LocalDateTime(2024, 10, 27, 3, 0),
            LocalDateTime(2024, 7, 1, 12, 0),
        ).forEach { assertThat(it.toInstantPreferringLaterOffset(zone)).isEqualTo(it.toInstant(zone)) }
    }
}
