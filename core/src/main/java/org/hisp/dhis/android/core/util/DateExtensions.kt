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
@file:Suppress("TooManyFunctions")

package org.hisp.dhis.android.core.util

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.hisp.dhis.android.core.arch.dateformat.internal.FixedDateFormat
import org.hisp.dhis.android.core.arch.helpers.DateUtils
import org.hisp.dhis.android.core.arch.helpers.DateUtils.atEndOfDay
import org.hisp.dhis.android.core.arch.helpers.DateUtils.toJavaDate
import java.util.Date
import kotlin.time.Instant

internal fun String?.toJavaSimpleDate(): Date? {
    return this?.let { DateUtils.SIMPLE_DATE_FORMAT.parse(it) }
}

internal fun Date?.simpleDateFormat(): String? {
    return this?.let { DateUtils.SIMPLE_DATE_FORMAT.format(it) }
}

internal fun String?.toJavaDate(): Date? {
    return this?.let { DateUtils.DATE_FORMAT.parse(it) }
}

internal fun Date?.dateFormat(): String? {
    return this?.let { DateUtils.DATE_FORMAT.format(it) }
}

internal fun String.toJavaSimpleDateNonNull(): Date {
    return DateUtils.SIMPLE_DATE_FORMAT.parse(this)
}

internal fun Date.simpleDateFormatNonNull(): String {
    return DateUtils.SIMPLE_DATE_FORMAT.format(this)
}

internal fun String.toJavaDateNonNull(): Date {
    return DateUtils.DATE_FORMAT.parse(this)
}

internal fun Date.dateFormatNonNull(): String {
    return DateUtils.DATE_FORMAT.format(this)
}

/**
 * Like [toJavaDate], but a trailing `Z`, `±hhmm` or `±hh:mm` offset is honoured instead of ignored.
 */
internal fun String?.toJavaDateHonouringOffset(): Date? {
    return this?.toKtxInstantHonouringOffset()?.toJavaDate()
}

/**
 * `yyyy-MM-dd'T'HH:mm:ss.SSS` in the device time zone.
 */
internal fun String?.toKtxInstant(): Instant? {
    return this?.let { DateUtils.DATE_FORMAT.parseInstant(it) }
}

internal fun String.toKtxInstantNonNull(): Instant {
    return DateUtils.DATE_FORMAT.parseInstant(this)
}

/**
 * `yyyy-MM-dd'T'HH:mm:ss.SSS`, with or without a `Z`, `±hhmm` or `±hh:mm` offset. Without one, the device time zone
 * is used.
 */
internal fun String?.toKtxInstantHonouringOffset(): Instant? {
    return this?.let { FixedDateFormat.parseOffsetDateTime(it) ?: DateUtils.DATE_FORMAT.parseInstant(it) }
}

/**
 * `yyyy-MM-dd'T'HH:mm:ss.SSS` read with no time zone.
 */
internal fun String?.toKtxLocalDateTime(): LocalDateTime? {
    return this?.let { DateUtils.DATE_FORMAT.parseLocalDateTime(it) }
}

/**
 * The date part of `yyyy-MM-dd'T'HH:mm:ss.SSS`.
 */
internal fun String?.toKtxLocalDate(): LocalDate? {
    return this?.let { DateUtils.DATE_FORMAT.parseLocalDate(it) }
}

internal fun String?.toKtxSimpleDate(): LocalDate? {
    return this?.let { DateUtils.SIMPLE_DATE_FORMAT.parseLocalDate(it) }
}

internal fun Instant?.dateFormat(): String? {
    return this?.let { DateUtils.DATE_FORMAT.format(it) }
}

internal fun Instant.dateFormatNonNull(): String {
    return DateUtils.DATE_FORMAT.format(this)
}

internal fun LocalDateTime?.dateFormat(): String? {
    return this?.let { DateUtils.DATE_FORMAT.format(it) }
}

/**
 * `yyyy-MM-dd'T'00:00:00.000`.
 */
internal fun LocalDate?.dateFormat(): String? {
    return this?.let { DateUtils.DATE_FORMAT.format(it) }
}

/**
 * `yyyy-MM-dd'T'23:59:59.999`, the stored end of a period.
 */
internal fun LocalDate?.endOfDayDateFormat(): String? {
    return this?.let { DateUtils.DATE_FORMAT.format(it.atEndOfDay()) }
}

internal fun LocalDate?.simpleDateFormat(): String? {
    return this?.let { DateUtils.SIMPLE_DATE_FORMAT.format(it) }
}
