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

package org.hisp.dhis.android.network.common.dto

import com.google.common.truth.Truth.assertThat
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.hisp.dhis.android.core.arch.helpers.DateTimezoneConverter
import org.hisp.dhis.android.core.systeminfo.internal.ServerTimezoneManager
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import java.util.TimeZone
import kotlin.time.Instant
import kotlinx.datetime.TimeZone as KtxTimeZone

@RunWith(JUnit4::class)
class DateDTOsShould {

    private val originalZone: TimeZone = TimeZone.getDefault()

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))
        DateTimezoneConverter.serverTimezoneManager = mock<ServerTimezoneManager> {
            on { getServerTimeZone() } doReturn KtxTimeZone.of("America/New_York")
        }
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalZone)
        DateTimezoneConverter.serverTimezoneManager = mock<ServerTimezoneManager> {
            on { getServerTimeZone() } doReturn KtxTimeZone.currentSystemDefault()
        }
    }

    @Test
    fun map_date_strings_in_the_device_time_zone_or_with_no_zone() {
        val dto = DateStringDTO("2024-03-31T02:30:00.000")
        val instant = Instant.parse("2024-03-31T01:30:00Z")

        assertThat(dto.toInstant()).isEqualTo(instant)
        assertThat(dto.toLocalDateTime()).isEqualTo(LocalDateTime(2024, 3, 31, 2, 30))
        assertThat(dto.toLocalDateTime()!!.toDateStringDto()).isEqualTo(dto)
        assertThat(instant.toDateStringDto()).isEqualTo(DateStringDTO("2024-03-31T03:30:00.000"))
        assertThat(DateStringDTO(null).toInstant()).isNull()
        assertThat(DateStringDTO(null).toLocalDateTime()).isNull()
    }

    @Test
    fun map_simple_date_strings_with_no_time_zone() {
        val dto = SimpleDateStringDTO("2024-03-31")

        assertThat(dto.toLocalDate()).isEqualTo(LocalDate(2024, 3, 31))
        assertThat(LocalDate(2024, 3, 31).toSimpleDateDto()).isEqualTo(dto)
        assertThat(SimpleDateStringDTO(null).toLocalDate()).isNull()
    }

    @Test
    fun map_zoned_date_strings_in_the_server_time_zone() {
        val dto = ZonedDateDTO("2024-03-12T09:35:27.123")
        val instant = Instant.parse("2024-03-12T13:35:27.123Z")

        assertThat(dto.toInstant()).isEqualTo(instant)
        assertThat(instant.toZonedDateDto()).isEqualTo(dto)
        assertThat(dto.toDomain()!!.time).isEqualTo(instant.toEpochMilliseconds())
        assertThat(ZonedDateDTO(null).toInstant()).isNull()
    }
}
