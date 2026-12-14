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
package org.hisp.dhis.android.core.payload

import com.google.common.truth.Truth.assertThat
import org.hisp.dhis.android.core.common.Access
import org.hisp.dhis.android.core.common.CoreObjectShould
import org.hisp.dhis.android.core.common.DataAccess
import org.hisp.dhis.android.core.program.Program
import org.hisp.dhis.android.network.program.ProgramDTO
import org.hisp.dhis.android.network.program.ProgramPayload
import org.junit.Test

internal class ProgramPayloadShould : CoreObjectShould<ProgramPayload>(
    "program/program_payload.json",
    ProgramPayload.serializer(),
) {

    @Test
    override fun map_from_json_string() {
        val payloadDTO = deserialize()
        val payload = payloadDTO.mapItems { it.toDomain(defaultCategoryComboUid) }

        val programs: List<Program?> = payload.items()

        assertThat(programs).isNotNull()
        assertThat(programs).isNotEmpty()
        assertThat(programs.size).isEqualTo(2)

        val program = programs[0]
        assertThat(program!!.uid()).isEqualTo("IpHINAT79UW")
        assertThat(program.version()).isEqualTo(3)
        assertThat(program.access()).isEqualTo(
            Access.create(
                true,
                false,
                DataAccess.create(false, false),
            ),
        )
        assertThat(program.categoryCombo().uid()).isEqualTo("default_cc_uid")

        val program1 = programs[1]
        assertThat(program1!!.uid()).isEqualTo("q04UBOqq3rp")
        assertThat(program1.version()).isEqualTo(1)
        val defaultAccess = Access.create(true, true, DataAccess(true, true))
        assertThat(program1.access()).isEqualTo(defaultAccess)
    }
}
