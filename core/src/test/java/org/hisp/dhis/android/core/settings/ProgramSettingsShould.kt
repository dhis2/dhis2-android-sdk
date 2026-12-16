/*
 *  Copyright (c) 2004-2025, University of Oslo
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
package org.hisp.dhis.android.core.settings

import com.google.common.truth.Truth.assertThat
import org.hisp.dhis.android.core.common.BaseIdentifiableObject
import org.hisp.dhis.android.core.common.CoreObjectShould
import org.hisp.dhis.android.core.fileresource.internal.UploadQuality
import org.hisp.dhis.android.network.settings.ProgramSettingsDTO
import org.junit.Test

internal class ProgramSettingsShould : CoreObjectShould<ProgramSettingsDTO>(
    "settings/program_settings.json",
    ProgramSettingsDTO.serializer(),
) {

    @Test
    override fun map_from_json_string() {
        val programSettingsDTO = deserialize()
        val programSettings = programSettingsDTO.toDomain()

        val global = programSettings.globalSettings()
        assertThat(global.uid()).isNull()
        assertThat(global.name()).isNull()
        assertThat(global.lastUpdated())
            .isEqualTo(BaseIdentifiableObject.parseDate("2020-02-01T20:02:46.145Z"))
        assertThat(global.teiDownload()).isEqualTo(500)
        assertThat(global.teiDBTrimming()).isEqualTo(500)
        assertThat(global.eventsDownload()).isEqualTo(1000)
        assertThat(global.eventsDBTrimming()).isEqualTo(1000)
        assertThat(global.updateDownload()).isEqualTo(DownloadPeriod.ANY)
        assertThat(global.updateDBTrimming()).isEqualTo(DownloadPeriod.ANY)
        assertThat(global.settingDownload()).isEqualTo(LimitScope.PER_ORG_UNIT)
        assertThat(global.settingDBTrimming()).isEqualTo(LimitScope.GLOBAL)
        assertThat(global.enrollmentDownload()).isEqualTo(EnrollmentScope.ALL)
        assertThat(global.enrollmentDBTrimming()).isEqualTo(EnrollmentScope.ALL)
        assertThat(global.eventDateDownload()).isEqualTo(DownloadPeriod.ANY)
        assertThat(global.eventDateDBTrimming()).isEqualTo(DownloadPeriod.ANY)
        assertThat(global.enrollmentDateDownload()).isEqualTo(DownloadPeriod.ANY)
        assertThat(global.enrollmentDateDBTrimming()).isEqualTo(DownloadPeriod.ANY)
        assertThat(global.repeatableEventsDownload()).isNull()
        assertThat(global.repeatableEventDateDownload()).isNull()

        val childProgramme = programSettings.specificSettings()["IpHINAT79UW"]
        assertThat(childProgramme).isNotNull()
        assertThat(childProgramme!!.uid()).isEqualTo("IpHINAT79UW")
        assertThat(childProgramme.name()).isEqualTo("Child Programme")
        assertThat(childProgramme.filters()).hasSize(2)
        assertThat(childProgramme.filters()?.getOrNull(0)?.uid()).isEqualTo("uidFilter1")
        assertThat(childProgramme.lastUpdated())
            .isEqualTo(BaseIdentifiableObject.parseDate("2020-02-01T19:55:32.002Z"))
        assertThat(childProgramme.teiDownload()).isEqualTo(40)
        assertThat(childProgramme.teiDBTrimming()).isEqualTo(20)
        assertThat(childProgramme.eventsDownload()).isEqualTo(30)
        assertThat(childProgramme.eventsDBTrimming()).isEqualTo(20)
        assertThat(childProgramme.updateDownload()).isEqualTo(DownloadPeriod.ANY)
        assertThat(childProgramme.updateDBTrimming()).isEqualTo(DownloadPeriod.LAST_3_MONTHS)
        assertThat(childProgramme.settingDownload()).isEqualTo(LimitScope.ALL_ORG_UNITS)
        assertThat(childProgramme.settingDBTrimming()).isEqualTo(LimitScope.PER_ORG_UNIT)
        assertThat(childProgramme.enrollmentDownload()).isEqualTo(EnrollmentScope.ALL)
        assertThat(childProgramme.enrollmentDBTrimming())
            .isEqualTo(EnrollmentScope.ONLY_ACTIVE)
        assertThat(childProgramme.eventDateDownload()).isEqualTo(DownloadPeriod.ANY)
        assertThat(childProgramme.eventDateDBTrimming()).isEqualTo(DownloadPeriod.LAST_MONTH)
        assertThat(childProgramme.enrollmentDateDownload()).isEqualTo(DownloadPeriod.ANY)
        assertThat(childProgramme.enrollmentDateDBTrimming())
            .isEqualTo(DownloadPeriod.LAST_MONTH)
        assertThat(childProgramme.repeatableEventsDownload()).isEqualTo(5)
        assertThat(childProgramme.repeatableEventDateDownload()).isEqualTo(DownloadPeriod.LAST_12_MONTHS)
        assertThat(childProgramme.imageSettings()).isEqualTo(
            mapOf(
                "aJK3Dfn45Ol" to mapOf("uploadQuality" to UploadQuality.ORIGINAL),
                "bJK3Dfn45Ol" to mapOf("uploadQuality" to UploadQuality.DEFAULT),
            ),
        )
    }
}
