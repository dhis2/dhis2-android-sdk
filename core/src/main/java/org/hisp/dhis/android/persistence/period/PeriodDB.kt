package org.hisp.dhis.android.persistence.period

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import org.hisp.dhis.android.core.period.Period
import org.hisp.dhis.android.core.period.PeriodType
import org.hisp.dhis.android.core.util.dateFormat
import org.hisp.dhis.android.core.util.endOfDayDateFormat
import org.hisp.dhis.android.core.util.toKtxLocalDate
import org.hisp.dhis.android.persistence.common.EntityDB

@Entity(tableName = "Period")
internal data class PeriodDB(
    @PrimaryKey
    val periodId: String,
    val periodType: String?,
    val startDate: String?,
    val endDate: String?,
) : EntityDB<Period> {

    override fun toDomain(): Period {
        return Period.builder()
            .periodId(periodId)
            .periodType(periodType?.let { PeriodType.valueOf(it) })
            .startDate(startDate.toKtxLocalDate())
            .endDate(endDate.toKtxLocalDate())
            .build()
    }
}

internal fun Period.toDB(): PeriodDB {
    return PeriodDB(
        periodId = periodId()!!,
        periodType = periodType()?.name,
        startDate = startDate.dateFormat(),
        endDate = endDate.endOfDayDateFormat(),
    )
}
