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

package org.hisp.dhis.android.core.util

import com.google.common.truth.Truth.assertThat
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.util.Date
import java.util.TimeZone
import kotlin.time.Instant

@RunWith(JUnit4::class)
class DateExtensionsShould {

    private val originalZone: TimeZone = TimeZone.getDefault()

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalZone)
    }

    @Test
    fun parse_and_format_instants_in_the_device_time_zone() {
        val instant = Instant.parse("2024-03-12T13:35:27.123Z")

        assertThat("2024-03-12T14:35:27.123".toKtxInstant()).isEqualTo(instant)
        assertThat(instant.dateFormat()).isEqualTo("2024-03-12T14:35:27.123")
        assertThat("2024-03-12T14:35:27.123".toJavaDate()).isEqualTo(Date(instant.toEpochMilliseconds()))
    }

    @Test
    fun parse_and_format_local_date_times_with_no_time_zone() {
        val inGap = LocalDateTime(2024, 3, 31, 2, 30)

        assertThat("2024-03-31T02:30:00.000".toKtxLocalDateTime()).isEqualTo(inGap)
        assertThat(inGap.dateFormat()).isEqualTo("2024-03-31T02:30:00.000")
    }

    @Test
    fun parse_and_format_simple_dates() {
        assertThat("2024-03-31".toKtxSimpleDate()).isEqualTo(LocalDate(2024, 3, 31))
        assertThat(LocalDate(2024, 3, 31).simpleDateFormat()).isEqualTo("2024-03-31")
    }

    @Test
    fun honour_the_offset_when_asked() {
        val instant = Instant.parse("2024-03-12T13:35:27.123Z")

        assertThat("2024-03-12T13:35:27.123+0000".toKtxInstantHonouringOffset()).isEqualTo(instant)
        assertThat("2024-03-12T13:35:27.123Z".toKtxInstantHonouringOffset()).isEqualTo(instant)
        assertThat("2024-03-12T08:35:27.123-05:00".toKtxInstantHonouringOffset()).isEqualTo(instant)
        assertThat("2024-03-12T14:35:27.123".toKtxInstantHonouringOffset()).isEqualTo(instant)
        assertThat("2024-03-12T13:35:27.123+0000".toJavaDateHonouringOffset())
            .isEqualTo(Date(instant.toEpochMilliseconds()))
    }

    @Test
    fun ignore_the_offset_in_the_generic_parse_as_today() {
        assertThat("2024-03-12T13:35:27.123+0000".toKtxInstant()).isEqualTo(Instant.parse("2024-03-12T12:35:27.123Z"))
        assertThat("2024-03-12T13:35:27.123Z".toJavaDate()).isEqualTo(
            Date(Instant.parse("2024-03-12T12:35:27.123Z").toEpochMilliseconds()),
        )
    }

    @Test
    fun map_null_to_null() {
        val nullString: String? = null
        val nullInstant: Instant? = null
        val nullDateTime: LocalDateTime? = null
        val nullDate: LocalDate? = null

        assertThat(nullString.toKtxInstant()).isNull()
        assertThat(nullString.toKtxInstantHonouringOffset()).isNull()
        assertThat(nullString.toJavaDateHonouringOffset()).isNull()
        assertThat(nullString.toKtxLocalDateTime()).isNull()
        assertThat(nullString.toKtxSimpleDate()).isNull()
        assertThat(nullInstant.dateFormat()).isNull()
        assertThat(nullDateTime.dateFormat()).isNull()
        assertThat(nullDate.simpleDateFormat()).isNull()
    }
}
