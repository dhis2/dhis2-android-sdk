/*
 *  Copyright (c) 2004-2024, University of Oslo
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

package org.hisp.dhis.android.network.dataset

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.hisp.dhis.android.core.arch.json.internal.KotlinxJsonParser
import org.hisp.dhis.android.core.common.FormType
import org.hisp.dhis.android.core.common.ObjectWithUid
import org.hisp.dhis.android.core.dataset.DataSet
import org.hisp.dhis.android.core.dataset.DataSetDisplayOptions
import org.hisp.dhis.android.core.dataset.TabsDirection
import org.hisp.dhis.android.core.indicator.Indicator
import org.hisp.dhis.android.core.period.PeriodType
import org.hisp.dhis.android.network.common.PayloadJson
import org.hisp.dhis.android.network.common.dto.AccessDTO
import org.hisp.dhis.android.network.common.dto.BaseNameableObjectDTO
import org.hisp.dhis.android.network.common.dto.CategoryComboWithFallbackDTO
import org.hisp.dhis.android.network.common.dto.ObjectWithStyleDTO
import org.hisp.dhis.android.network.common.dto.ObjectWithUidDTO
import org.hisp.dhis.android.network.common.dto.PagerDTO
import org.hisp.dhis.android.network.common.dto.applyBaseNameableFields
import org.hisp.dhis.android.network.dataentryform.DataEntryFormDTO

@Serializable
internal data class DataSetDTO(
    override val id: String,
    override val code: String?,
    override val name: String?,
    override val displayName: String?,
    override val created: String?,
    override val lastUpdated: String?,
    override val deleted: Boolean?,
    override val shortName: String?,
    override val displayShortName: String?,
    override val description: String?,
    override val displayDescription: String?,
    val periodType: String?,
    val categoryCombo: CategoryComboWithFallbackDTO = CategoryComboWithFallbackDTO(null),
    val mobile: Boolean?,
    val version: Int?,
    val expiryDays: Double?,
    val timelyDays: Double?,
    val notifyCompletingUser: Boolean?,
    val openFuturePeriods: Int?,
    val fieldCombinationRequired: Boolean?,
    val validCompleteOnly: Boolean?,
    val noValueRequiresComment: Boolean?,
    val skipOffline: Boolean?,
    val dataElementDecoration: Boolean?,
    val renderAsTabs: Boolean?,
    val renderHorizontally: Boolean?,
    val workflow: ObjectWithUidDTO?,
    val dataSetElements: List<DataSetElementDTO> = emptyList(),
    val indicators: List<ObjectWithUidDTO> = emptyList(),
    val sections: List<SectionDTO> = emptyList(),
    val compulsoryDataElementOperands: List<DataElementOperandDTO> = emptyList(),
    val dataInputPeriods: List<DataInputPeriodDTO> = emptyList(),
    val displayOptions: String?,
    val access: AccessDTO?,
    val style: ObjectWithStyleDTO?,
    val formType: String?,
    val dataEntryForm: DataEntryFormDTO?,
) : BaseNameableObjectDTO {
    fun toDomain(defaultCategoryComboUid: String?): DataSet {
        return DataSet.builder().apply {
            applyBaseNameableFields(this@DataSetDTO)
            periodType?.let { periodType(PeriodType.valueOf(periodType)) }
            categoryCombo(categoryCombo.toDomain(defaultCategoryComboUid))
            mobile(mobile)
            version(version)
            expiryDays(expiryDays)
            timelyDays(timelyDays)
            notifyCompletingUser(notifyCompletingUser)
            openFuturePeriods(openFuturePeriods)
            fieldCombinationRequired(fieldCombinationRequired)
            validCompleteOnly(validCompleteOnly)
            noValueRequiresComment(noValueRequiresComment)
            skipOffline(skipOffline)
            dataElementDecoration(dataElementDecoration)
            renderAsTabs(renderAsTabs)
            renderHorizontally(renderHorizontally)
            workflow(workflow?.toDomain())
            dataSetElements(dataSetElements.map { it.toDomain(id) })
            indicators(indicators.map { Indicator.builder().uid(it.id).build() })
            sections(sections.map { it.toDomain(id) })
            compulsoryDataElementOperands(compulsoryDataElementOperands.map { it.toDomain() })
            dataInputPeriods(dataInputPeriods.map { it.toDomain(ObjectWithUidDTO(id)) })
            displayOptions(
                displayOptions?.let {
                    KotlinxJsonParser.instance.decodeFromString(DataSetDisplayOptionsDTO.serializer(), it).toDomain()
                } ?: DataSetDisplayOptions.builder().apply {
                    renderAsTabs?.let { tabsDirection(TabsDirection.HORIZONTAL) }
                }.build(),
            )
            access?.let { access(access.toDomain()) }
            style?.let { style(style.toDomain()) }
            formType(formType?.let { FormType.valueOf(it) })
            dataEntryForm(dataEntryForm?.let { ObjectWithUid.create(it.id) })
            dataEntryFormContent(dataEntryForm?.toDomain())
        }.build()
    }
}

@Serializable
internal class DataSetPayload(
    override val pager: PagerDTO?,
    @SerialName("dataSets") override val items: List<DataSetDTO> = emptyList(),
) : PayloadJson<DataSetDTO>(pager, items)
