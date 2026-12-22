/*
 *  Copyright (c) 2004-2023, University of Oslo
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
package org.hisp.dhis.android.core.category

import io.reactivex.Single
import kotlinx.coroutines.rx2.rxSingle
import kotlinx.datetime.LocalDate
import org.hisp.dhis.android.core.arch.helpers.internal.runBlockingOnIO
import org.hisp.dhis.android.core.arch.javadate.internal.DATE_PARAM_AS_LOCAL_DATE
import org.hisp.dhis.android.core.arch.javadate.internal.JAVA_DATE_DEPRECATION
import org.hisp.dhis.android.core.arch.javadate.internal.toKotlinLocalDate
import org.koin.core.annotation.Singleton
import java.util.Date

@Singleton
@Suppress("TooManyFunctions")
class CategoryOptionComboService(
    private val categoryOptionRepository: CategoryOptionCollectionRepository,
) {

    @Deprecated(
        "Use blockingHasAccess(String, LocalDate, String?), or blockingHasAccess(String) and " +
            "blockingHasAccess(String, String) without a date. " + JAVA_DATE_DEPRECATION,
        ReplaceWith(
            "blockingHasAccess(categoryOptionComboUid, " + DATE_PARAM_AS_LOCAL_DATE + ", orgUnitUid)",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun blockingHasAccess(categoryOptionComboUid: String, date: Date?, orgUnitUid: String? = null): Boolean {
        return runBlockingOnIO { checkAccess(categoryOptionComboUid, date?.toKotlinLocalDate(), orgUnitUid) }
    }

    fun blockingHasAccess(categoryOptionComboUid: String, date: LocalDate, orgUnitUid: String? = null): Boolean {
        return runBlockingOnIO { suspendHasAccess(categoryOptionComboUid, date, orgUnitUid) }
    }

    /**
     * Access without checking the date range of the category options.
     */
    fun blockingHasAccess(categoryOptionComboUid: String): Boolean {
        return runBlockingOnIO { suspendHasAccess(categoryOptionComboUid) }
    }

    /**
     * Access without checking the date range of the category options.
     */
    fun blockingHasAccess(categoryOptionComboUid: String, orgUnitUid: String): Boolean {
        return runBlockingOnIO { suspendHasAccess(categoryOptionComboUid, orgUnitUid) }
    }

    @Deprecated(
        message = "Use rxHasAccess instead",
        ReplaceWith(
            "rxHasAccess(categoryOptionComboUid, " + DATE_PARAM_AS_LOCAL_DATE + ")",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun hasAccess(categoryOptionComboUid: String, date: Date?): Single<Boolean> {
        return rxSingle { checkAccess(categoryOptionComboUid, date?.toKotlinLocalDate(), null) }
    }

    @Deprecated(
        "Use rxHasAccess(String, LocalDate), or rxHasAccess(String) without a date. " + JAVA_DATE_DEPRECATION,
        ReplaceWith(
            "rxHasAccess(categoryOptionComboUid, " + DATE_PARAM_AS_LOCAL_DATE + ")",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun rxHasAccess(categoryOptionComboUid: String, date: Date?): Single<Boolean> {
        return rxSingle { checkAccess(categoryOptionComboUid, date?.toKotlinLocalDate(), null) }
    }

    fun rxHasAccess(categoryOptionComboUid: String, date: LocalDate): Single<Boolean> {
        return rxSingle { suspendHasAccess(categoryOptionComboUid, date) }
    }

    /**
     * Access without checking the date range of the category options.
     */
    fun rxHasAccess(categoryOptionComboUid: String): Single<Boolean> {
        return rxSingle { suspendHasAccess(categoryOptionComboUid) }
    }

    @Deprecated(
        "Use suspendHasAccess(String, LocalDate, String?), or suspendHasAccess(String) and " +
            "suspendHasAccess(String, String) without a date. " + JAVA_DATE_DEPRECATION,
        ReplaceWith(
            "suspendHasAccess(categoryOptionComboUid, " + DATE_PARAM_AS_LOCAL_DATE + ", orgUnitUid)",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    suspend fun suspendHasAccess(categoryOptionComboUid: String, date: Date?, orgUnitUid: String? = null): Boolean {
        return checkAccess(categoryOptionComboUid, date?.toKotlinLocalDate(), orgUnitUid)
    }

    suspend fun suspendHasAccess(categoryOptionComboUid: String, date: LocalDate, orgUnitUid: String? = null): Boolean {
        return checkAccess(categoryOptionComboUid, date, orgUnitUid)
    }

    /**
     * Access without checking the date range of the category options.
     */
    suspend fun suspendHasAccess(categoryOptionComboUid: String): Boolean {
        return checkAccess(categoryOptionComboUid, null, null)
    }

    /**
     * Access without checking the date range of the category options.
     */
    suspend fun suspendHasAccess(categoryOptionComboUid: String, orgUnitUid: String): Boolean {
        return checkAccess(categoryOptionComboUid, null, orgUnitUid)
    }

    private suspend fun checkAccess(categoryOptionComboUid: String, date: LocalDate?, orgUnitUid: String?): Boolean {
        val categoryOptions = categoryOptionRepository
            .byCategoryOptionComboUid(categoryOptionComboUid)
            .suspendGet()

        return suspendIsAssignedToOrgUnit(categoryOptionComboUid, orgUnitUid) &&
            hasWriteAccess(categoryOptions) &&
            (date == null || isInOptionRange(categoryOptions, date))
    }

    fun blockingHasWriteAccess(
        categoryOptions: List<CategoryOption>,
    ): Boolean {
        return hasWriteAccess(categoryOptions)
    }

    fun hasWriteAccess(
        categoryOptions: List<CategoryOption>,
    ): Boolean {
        return categoryOptions.none { it.access().data().write() == false }
    }

    fun blockingIsAssignedToOrgUnit(
        categoryOptionComboUid: String,
        orgUnitUid: String?,
    ): Boolean {
        return runBlockingOnIO { suspendIsAssignedToOrgUnit(categoryOptionComboUid, orgUnitUid) }
    }

    suspend fun suspendIsAssignedToOrgUnit(
        categoryOptionComboUid: String,
        orgUnitUid: String?,
    ): Boolean {
        return orgUnitUid?.let {
            val categoryOptions = categoryOptionRepository
                .byCategoryOptionComboUid(categoryOptionComboUid)
                .withOrganisationUnits()
                .suspendGet()

            categoryOptions.all { categoryOption ->
                categoryOption.organisationUnits()?.any {
                    it.uid() == orgUnitUid
                } ?: true
            }
        } ?: true
    }

    @Deprecated(
        "Use isInOptionRange(List<CategoryOption>, LocalDate). " + JAVA_DATE_DEPRECATION,
        ReplaceWith(
            "isInOptionRange(options, " + DATE_PARAM_AS_LOCAL_DATE + ")",
            "kotlin.time.Instant", "kotlinx.datetime.TimeZone", "kotlinx.datetime.toLocalDateTime",
        ),
    )
    fun isInOptionRange(options: List<CategoryOption>, date: Date?): Boolean {
        return date?.let { isInOptionRange(options, it.toKotlinLocalDate()) } ?: true
    }

    /**
     * Whether the date is in the range of every option. The start day is included and the end day is not. This is
     * stricter than the server, which accepts an event at 00:00 of the end day and the days allowed by
     * `openDaysAfterCoEndDate`.
     */
    fun isInOptionRange(options: List<CategoryOption>, date: LocalDate): Boolean {
        return options.all { option ->
            option.startDate?.let { it <= date } ?: true && option.endDate?.let { date < it } ?: true
        }
    }
}
