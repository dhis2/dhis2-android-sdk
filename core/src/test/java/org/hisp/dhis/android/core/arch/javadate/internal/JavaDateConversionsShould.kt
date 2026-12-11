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

import com.google.common.truth.Truth.assertThat
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.hisp.dhis.android.core.arch.dateformat.internal.FixedDateFormat
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.time.Instant

@RunWith(JUnit4::class)
class JavaDateConversionsShould {

    private val originalZone: TimeZone = TimeZone.getDefault()

    @After
    fun tearDown() {
        TimeZone.setDefault(originalZone)
    }

    @Test
    fun keep_the_epoch_milliseconds_of_instants() {
        val instant = Instant.fromEpochMilliseconds(1_710_250_527_123)

        assertThat(instant.toJavaDate()).isEqualTo(Date(1_710_250_527_123))
        assertThat(Date(1_710_250_527_123).toKotlinInstant()).isEqualTo(instant)
    }

    @Test
    fun resolve_gaps_and_overlaps_as_simple_date_format() {
        inZone("Europe/Madrid") {
            assertThat(LocalDateTime(2024, 3, 31, 2, 30).toJavaDate())
                .isEqualTo(utc("2024-03-31T01:30:00Z"))
            assertThat(LocalDateTime(2024, 10, 27, 2, 30).toJavaDate())
                .isEqualTo(utc("2024-10-27T01:30:00Z"))
            assertThat(utc("2024-03-31T01:30:00Z").toKotlinLocalDateTime())
                .isEqualTo(LocalDateTime(2024, 3, 31, 3, 30))
        }
        inZone("Australia/Adelaide") {
            assertThat(LocalDateTime(2024, 4, 7, 2, 30).toJavaDate())
                .isEqualTo(utc("2024-04-06T17:00:00Z"))
            assertThat(LocalDateTime(2024, 10, 6, 2, 30).toJavaDate())
                .isEqualTo(utc("2024-10-05T17:00:00Z"))
        }
    }

    @Test
    fun convert_local_date_times_as_simple_date_format_in_dst_and_half_hour_zones() {
        ZONES.forEach { zone ->
            inZone(zone) {
                DATE_TIMES.forEach { text ->
                    val reference = referenceFormat()
                    val date = reference.parse(text)!!

                    assertThat(parse(text).toJavaDate()).isEqualTo(date)
                    assertThat(format(date.toKotlinLocalDateTime())).isEqualTo(reference.format(date))
                }
            }
        }
    }

    @Test
    fun convert_local_dates_as_the_start_of_the_day() {
        inZone("Asia/Kolkata") {
            assertThat(LocalDate(2024, 3, 12).toJavaDate()).isEqualTo(utc("2024-03-11T18:30:00Z"))
            assertThat(utc("2024-03-12T18:29:59.999Z").toKotlinLocalDate()).isEqualTo(LocalDate(2024, 3, 12))
        }
        inZone("America/Santiago") {
            assertThat(LocalDate(2024, 9, 8).toJavaDate()).isEqualTo(utc("2024-09-08T04:00:00Z"))
            assertThat(LocalDate(2024, 9, 8).toJavaDate()).isEqualTo(referenceFormat().parse("2024-09-08T00:00:00.000"))
        }
    }

    @Test
    fun convert_years_before_1902_as_simple_date_format() {
        ZONES.forEach { zone ->
            inZone(zone) {
                OLD_DATE_TIMES.forEach { text ->
                    val reference = referenceFormat()
                    val date = reference.parse(text)!!

                    assertThat(parse(text).toJavaDate()).isEqualTo(date)
                    assertThat(format(date.toKotlinLocalDateTime())).isEqualTo(text)
                }
            }
        }
    }

    @Test
    fun keep_years_before_the_common_era() {
        inZone("Europe/Madrid") {
            val dateTime = LocalDateTime(-1, 6, 15, 10, 0)

            assertThat(dateTime.toJavaDate().toKotlinLocalDateTime()).isEqualTo(dateTime)
        }
    }

    private fun inZone(zone: String, block: () -> Unit) {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        block()
    }

    private fun referenceFormat() = SimpleDateFormat(PATTERN, Locale.US)

    private fun parse(text: String): LocalDateTime = FixedDateFormat.parseDateTime(text)!!

    private fun format(dateTime: LocalDateTime): String = FixedDateFormat.formatDateTime(dateTime)

    private fun utc(text: String): Date = Date(Instant.parse(text).toEpochMilliseconds())

    private companion object {
        const val PATTERN = "yyyy-MM-dd'T'HH:mm:ss.SSS"

        val ZONES = listOf(
            "UTC",
            "Europe/Madrid",
            "America/Santiago",
            "America/St_Johns",
            "Asia/Kolkata",
            "Asia/Kathmandu",
            "Australia/Adelaide",
        )

        val DATE_TIMES = listOf(
            "2024-03-12T14:35:27.123",
            "2024-01-01T00:00:00.000",
            "2024-03-10T02:30:00.000",
            "2024-03-31T02:30:00.000",
            "2024-04-07T00:30:00.000",
            "2024-04-07T02:30:00.000",
            "2024-09-08T00:30:00.000",
            "2024-10-06T02:30:00.000",
            "2024-10-27T02:30:00.000",
            "2024-11-03T01:30:00.000",
        )

        val OLD_DATE_TIMES = listOf(
            "0201-05-12T10:00:00.000",
            "1500-02-28T23:59:59.999",
            "1850-01-01T00:00:00.000",
            "1901-12-13T20:45:52.000",
        )
    }
}
