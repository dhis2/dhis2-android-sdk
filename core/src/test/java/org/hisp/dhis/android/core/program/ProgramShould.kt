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
package org.hisp.dhis.android.core.program

import com.google.common.truth.Truth.assertThat
import org.hisp.dhis.android.core.arch.helpers.DateUtils
import org.hisp.dhis.android.core.common.CoreObjectShould
import org.hisp.dhis.android.core.common.FeatureType
import org.hisp.dhis.android.network.program.ProgramDTO
import org.junit.Test

internal class ProgramShould : CoreObjectShould<ProgramDTO>("program/program.json", ProgramDTO.serializer()) {

    @Test
    override fun map_from_json_string() {
        val programDTO = deserialize()
        val program = programDTO.toDomain(defaultCategoryComboUid)

        assertThat(program.lastUpdated()).isEqualTo(DateUtils.DATE_FORMAT.parse("2015-10-15T11:32:27.242"))
        assertThat(program.created()).isEqualTo(DateUtils.DATE_FORMAT.parse("2014-06-06T20:44:21.375"))
        assertThat(program.uid()).isEqualTo("WSGAb5XwJ3Y")
        assertThat(program.name()).isEqualTo("WHO RMNCH Tracker")
        assertThat(program.displayName()).isEqualTo("WHO RMNCH Tracker")
        assertThat(program.shortName()).isEqualTo("WHO RMNCH Tracker")
        assertThat(program.displayShortName()).isEqualTo("WHO RMNCH Tracker")
        assertThat(program.ignoreOverdueEvents()).isFalse()
        assertThat(program.dataEntryMethod()).isFalse()
        assertThat(program.displayEnrollmentDateLabel()).isEqualTo("Date of first visit")
        assertThat(program.onlyEnrollOnce()).isFalse()
        assertThat(program.version()).isEqualTo(11)
        assertThat(program.selectIncidentDatesInFuture()).isTrue()
        assertThat(program.displayIncidentDateLabel()).isEqualTo("Date of incident")
        assertThat(program.selectEnrollmentDatesInFuture()).isFalse()
        assertThat(program.registration()).isTrue()
        assertThat(program.useFirstStageDuringRegistration()).isFalse()
        assertThat(program.minAttributesRequiredToSearch()).isEqualTo(3)
        assertThat(program.maxTeiCountToReturn()).isEqualTo(2)
        assertThat(program.featureType()).isEqualTo(FeatureType.MULTI_POLYGON)
        assertThat(program.accessLevel()).isEqualTo(AccessLevel.PROTECTED)
        assertThat(program.displayEnrollmentLabel()).isEqualTo("Enrollment Label")
        assertThat(program.displayFollowUpLabel()).isEqualTo("Follow up Label")
        assertThat(program.displayOrgUnitLabel()).isEqualTo("OrgUnit Label")
        assertThat(program.displayRelationshipLabel()).isEqualTo("Relationship Label")
        assertThat(program.displayRelationshipsLabel()).isEqualTo("Relationships Label")
        assertThat(program.displayNoteLabel()).isEqualTo("Note Label")
        assertThat(program.displayTrackedEntityAttributeLabel()).isEqualTo("TrackedEntityAttribute Label")
        assertThat(program.displayProgramStageLabel()).isEqualTo("ProgramStage Label")
        assertThat(program.displayEventLabel()).isEqualTo("Event Label")
        assertThat(program.displayFrontPageList()).isFalse()
        assertThat(program.programType()).isEqualTo(ProgramType.WITH_REGISTRATION)
        assertThat(program.displayIncidentDate()).isFalse()
        assertThat(program.categoryCombo().uid()).isEqualTo("p0KPaWEg3cf")
        assertThat(program.trackedEntityType()!!.uid()).isEqualTo("nEenWmSyUEp")
        assertThat(program.relatedProgram()!!.uid()).isEqualTo("IpHINAT79UW")
        assertThat(program.programRuleVariables()!![0].uid()).isEqualTo("varonrw1032")
        assertThat(program.programRuleVariables()!![1].uid()).isEqualTo("idLCptBEOF9")
        assertThat(program.programTrackedEntityAttributes()!![0].uid()).isEqualTo("YGMlKXYa5xF")
        assertThat(program.programTrackedEntityAttributes()!![1].uid()).isEqualTo("WZWEBrkJSAm")
        assertThat(program.programSections()!![0].uid()).isEqualTo("FdpWnXhl7c1")
        assertThat(program.displayEnrollmentsLabel()).isEqualTo("Enrollments Label")
        assertThat(program.displayEventsLabel()).isEqualTo("Events Label")
        assertThat(program.displayProgramStagesLabel()).isEqualTo("Program Stages Label")

        val categoryMappings = program.categoryMappings()!!
        assertThat(categoryMappings.size).isEqualTo(1)
        assertThat(categoryMappings[0].uid()).isEqualTo("catMapping001")
        assertThat(categoryMappings[0].program()).isEqualTo("WSGAb5XwJ3Y")
        assertThat(categoryMappings[0].categoryId()).isEqualTo("GLevLNI9wkl")
        assertThat(categoryMappings[0].mappingName()).isEqualTo("Default mapping")
        assertThat(categoryMappings[0].optionMappings().size).isEqualTo(1)
        assertThat(categoryMappings[0].optionMappings()[0].categoryMapping()).isEqualTo("catMapping001")
        assertThat(categoryMappings[0].optionMappings()[0].optionId()).isEqualTo("xYerKDKCefk")
        assertThat(categoryMappings[0].optionMappings()[0].filter()).isEqualTo("#{condition1}")
    }
}
