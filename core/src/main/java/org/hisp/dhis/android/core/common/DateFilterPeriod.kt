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
package org.hisp.dhis.android.core.common

import kotlinx.datetime.LocalDate
import org.hisp.dhis.android.annotations.ModelBuilder
import org.hisp.dhis.android.core.arch.javadate.internal.JAVA_DATE_DEPRECATION
import org.hisp.dhis.android.core.arch.javadate.internal.toJavaDate
import org.hisp.dhis.android.core.arch.javadate.internal.toJavaEndOfDayDate
import java.util.Date

@ModelBuilder
data class DateFilterPeriod(
    val startBuffer: Int?,
    val endBuffer: Int?,
    val startDate: LocalDate?,
    val endDate: LocalDate?,
    val period: RelativePeriod?,
    val type: DatePeriodType?,
) {
    fun startBuffer(): Int? = startBuffer
    fun endBuffer(): Int? = endBuffer

    @Deprecated("Use the startDate property (LocalDate). " + JAVA_DATE_DEPRECATION, ReplaceWith("startDate"))
    fun startDate(): Date? = startDate?.toJavaDate()

    /**
     * The last millisecond of the end day.
     */
    @Deprecated("Use the endDate property (LocalDate). " + JAVA_DATE_DEPRECATION, ReplaceWith("endDate"))
    fun endDate(): Date? = endDate?.toJavaEndOfDayDate()
    fun period(): RelativePeriod? = period
    fun type(): DatePeriodType? = type

    fun toBuilder(): Builder = DateFilterPeriodBuilder.from(this)

    class Builder : DateFilterPeriodBuilder()

    companion object {
        @JvmStatic
        fun builder(): Builder = Builder()
    }
}
