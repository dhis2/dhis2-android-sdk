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
package org.hisp.dhis.android.core.dataset

import com.google.common.truth.Truth.assertThat
import org.hisp.dhis.android.core.common.Access
import org.hisp.dhis.android.core.common.BaseIdentifiableObject
import org.hisp.dhis.android.core.common.CoreObjectShould
import org.hisp.dhis.android.core.common.DataAccess
import org.hisp.dhis.android.core.common.FormType
import org.hisp.dhis.android.core.common.ObjectStyle
import org.hisp.dhis.android.core.common.ObjectWithUid
import org.hisp.dhis.android.core.indicator.Indicator
import org.hisp.dhis.android.core.period.PeriodType
import org.hisp.dhis.android.core.visualization.DisplayDensity
import org.hisp.dhis.android.network.dataset.DataSetDTO
import org.junit.Test

internal class DataSetShould : CoreObjectShould<DataSetDTO>("dataset/data_set.json", DataSetDTO.serializer()) {

    @Test
    override fun map_from_json_string() {
        val dataSetDTO = deserialize()
        val dataSet = dataSetDTO.toDomain(defaultCategoryComboUid)

        assertThat(dataSet.code()).isEqualTo("DS_394131")
        assertThat(dataSet.lastUpdated()).isEqualTo(
            BaseIdentifiableObject.parseDate("2015-08-09T12:35:36.743"),
        )
        assertThat(dataSet.uid()).isEqualTo("lyLU2wR22tC")
        assertThat(dataSet.created()).isEqualTo(
            BaseIdentifiableObject.DATE_FORMAT.parse("2012-06-10T00:36:10.036"),
        )
        assertThat(dataSet.name()).isEqualTo("ART monthly summary")
        assertThat(dataSet.shortName()).isEqualTo("ART 2010")
        assertThat(dataSet.validCompleteOnly()).isFalse()
        assertThat(dataSet.dataElementDecoration()).isFalse()
        assertThat(dataSet.notifyCompletingUser()).isFalse()
        assertThat(dataSet.noValueRequiresComment()).isFalse()
        assertThat(dataSet.skipOffline()).isFalse()
        assertThat(dataSet.displayShortName()).isEqualTo("ART 2010")
        assertThat(dataSet.fieldCombinationRequired()).isFalse()
        assertThat(dataSet.renderHorizontally()).isFalse()
        assertThat(dataSet.renderAsTabs()).isTrue()
        assertThat(dataSet.mobile()).isFalse()
        assertThat(dataSet.version()).isEqualTo(22)
        assertThat(dataSet.timelyDays()).isEqualTo(0.0)
        assertThat(dataSet.periodType()).isEqualTo(PeriodType.Monthly)
        assertThat(dataSet.openFuturePeriods()).isEqualTo(0)
        assertThat(dataSet.expiryDays()).isEqualTo(0.0)
        assertThat(dataSet.workflow()?.uid()).isEqualTo("R22tClyLU2w")
        assertThat(dataSet.categoryCombo().uid()).isEqualTo("O4VaNks6tta")
        assertThat(dataSet.dataSetElements()!!.size).isEqualTo(3)
        assertThat(dataSet.dataInputPeriods()!!.size).isEqualTo(1)
        assertThat(dataSet.dataInputPeriods()!![0].period()).isEqualTo(ObjectWithUid.create("201801"))
        assertThat(dataSet.indicators()!![0]).isEqualTo(Indicator.builder().uid("OEWO2PpiUKx").build())
        assertThat(dataSet.sections()!!.size).isEqualTo(1)
        assertThat(dataSet.sections()!![0].uid()).isEqualTo("Y2rk0vzgvAx")
        assertThat(dataSet.compulsoryDataElementOperands()!!.size).isEqualTo(1)
        assertThat(dataSet.compulsoryDataElementOperands()!![0].uid()).isEqualTo("NJnhOzjaLYk.rCMUTmcreqP")
        assertThat(dataSet.displayOptions()?.customText()?.header()).isEqualTo("Title")
        assertThat(dataSet.displayOptions()?.customText()?.subHeader()).isEqualTo("Subtitle")
        assertThat(dataSet.displayOptions()?.customText()?.align()).isEqualTo(TextAlign.LINE_END)
        assertThat(dataSet.displayOptions()?.tabsDirection()).isEqualTo(TabsDirection.VERTICAL)
        assertThat(dataSet.access()).isEqualTo(
            Access.create(
                true,
                true,
                DataAccess.create(true, true),
            ),
        )
        assertThat(dataSet.style()).isEqualTo(ObjectStyle.builder().color("#000").icon("my-icon-name").build())
    }

    @Test
    fun map_custom_form_from_json_string() {
        val dataSet = deserialize().toDomain(defaultCategoryComboUid)

        assertThat(dataSet.formType()).isEqualTo(FormType.CUSTOM)
        assertThat(dataSet.dataEntryForm()).isEqualTo(ObjectWithUid.create("DiszpKrYNg8"))

        val dataEntryForm = dataSet.dataEntryFormContent()!!
        assertThat(dataEntryForm.uid()).isEqualTo("DiszpKrYNg8")
        assertThat(dataEntryForm.name()).isEqualTo("ART monthly summary form")
        assertThat(dataEntryForm.lastUpdated()).isEqualTo(
            BaseIdentifiableObject.parseDate("2016-02-03T09:12:41.208"),
        )
        assertThat(dataEntryForm.style()).isEqualTo(DisplayDensity.NORMAL)
        assertThat(dataEntryForm.format()).isEqualTo(2)
        assertThat(dataEntryForm.htmlCode()).startsWith("<table>")
        assertThat(dataEntryForm.htmlCode()).contains("id=\"n91IylSb1JQ-Prlt0C1RF0s-val\"")
    }
}
