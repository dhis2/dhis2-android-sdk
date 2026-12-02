/*
 *  Copyright (c) 2004-2022, University of Oslo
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
package org.hisp.dhis.android.core.datavalue

import com.google.common.truth.Truth.assertThat
import org.hisp.dhis.android.core.common.CoreObjectShould
import org.hisp.dhis.android.network.datavalue.DataValueDTO
import org.hisp.dhis.android.network.datavalue.DataValueSetDTO
import org.junit.After
import org.junit.Test
import java.util.Date
import java.util.TimeZone
import kotlin.time.Instant

internal class DataValueShould : CoreObjectShould<DataValueDTO>(
    "datavalue/data_value.json",
    DataValueDTO.serializer(),
) {

    private val originalZone: TimeZone = TimeZone.getDefault()

    @After
    fun tearDown() {
        TimeZone.setDefault(originalZone)
    }

    @Test
    override fun map_from_json_string() {
        val dataValueDTO = deserialize()
        val dataValue = dataValueDTO.toDomain("lyLU2wR22tC", DataValueSetDTO())

        assertThat(dataValue.dataElement()).isEqualTo("s46m5MS0hxu")
        assertThat(dataValue.period()).isEqualTo("201712")
        assertThat(dataValue.organisationUnit()).isEqualTo("DiszpKrYNg8")
        assertThat(dataValue.categoryOptionCombo()).isEqualTo("Gmbgme7z9BF")
        assertThat(dataValue.attributeOptionCombo()).isEqualTo("bRowv6yZOF2")
        assertThat(dataValue.value()).isEqualTo("12")
        assertThat(dataValue.storedBy()).isEqualTo("bodata1")
        assertThat(dataValue.created()).isEqualTo(UTC_MIDNIGHT)
        assertThat(dataValue.lastUpdated()).isEqualTo(UTC_MIDNIGHT)
        assertThat(dataValue.comment()).isEqualTo("")
        assertThat(dataValue.followUp()).isFalse()
        assertThat(dataValue.deleted()).isFalse()
        assertThat(dataValue.sourceDataSet()).isEqualTo("lyLU2wR22tC")
    }

    @Test
    fun honour_the_offset_of_the_dates_in_any_device_time_zone() {
        listOf("Europe/Madrid", "America/New_York", "Asia/Kolkata").forEach { zone ->
            TimeZone.setDefault(TimeZone.getTimeZone(zone))

            val dataValue = deserialize().toDomain("lyLU2wR22tC", DataValueSetDTO())

            assertThat(dataValue.created()).isEqualTo(UTC_MIDNIGHT)
            assertThat(dataValue.lastUpdated()).isEqualTo(UTC_MIDNIGHT)
        }
    }

    private companion object {
        val UTC_MIDNIGHT = Date(Instant.parse("2011-01-11T00:00:00Z").toEpochMilliseconds())
    }
}
