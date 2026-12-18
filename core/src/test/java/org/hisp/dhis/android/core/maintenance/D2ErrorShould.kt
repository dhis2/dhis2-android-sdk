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

package org.hisp.dhis.android.core.maintenance

import com.google.common.truth.Truth.assertThat
import org.hisp.dhis.android.core.period.clock.internal.ClockProviderFactory
import org.hisp.dhis.android.core.period.clock.internal.reset
import org.hisp.dhis.android.core.period.clock.internal.setFixed
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.util.Date
import kotlin.time.Instant

@RunWith(JUnit4::class)
class D2ErrorShould {

    @After
    fun tearDown() {
        ClockProviderFactory.reset()
    }

    @Test
    fun take_created_from_the_clock_by_default() {
        ClockProviderFactory.setFixed()

        val error = builder().build()

        assertThat(error.created).isEqualTo(ClockProviderFactory.clockProvider.clock.now())
    }

    @Test
    @Suppress("DEPRECATION")
    fun set_the_same_created_with_the_typed_and_the_date_setter() {
        val fromInstant = builder().created(Instant.fromEpochMilliseconds(MILLIS)).build()
        val fromDate = builder().created(Date(MILLIS)).build()

        assertThat(fromDate).isEqualTo(fromInstant)
        assertThat(fromInstant.created()).isEqualTo(Date(MILLIS))
    }

    @Test
    @Suppress("DEPRECATION")
    fun clear_created_with_a_typed_null() {
        val fromInstant = builder().created(null as Instant?).build()
        val fromDate = builder().created(null as Date?).build()

        assertThat(fromInstant.created).isNull()
        assertThat(fromDate.created).isNull()
        assertThat(fromInstant.created()).isNull()
    }

    private fun builder(): D2Error.Builder = D2Error.builder().errorDescription("description")

    private companion object {
        const val MILLIS = 1_710_250_527_123
    }
}
