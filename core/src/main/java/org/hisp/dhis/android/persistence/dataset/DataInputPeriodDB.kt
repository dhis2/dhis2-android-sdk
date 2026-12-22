package org.hisp.dhis.android.persistence.dataset

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey
import org.hisp.dhis.android.core.common.ObjectWithUid
import org.hisp.dhis.android.core.dataset.DataInputPeriod
import org.hisp.dhis.android.core.util.dateFormat
import org.hisp.dhis.android.core.util.toKtxLocalDate
import org.hisp.dhis.android.persistence.common.EntityDB
import org.hisp.dhis.android.persistence.period.PeriodDB
import org.hisp.dhis.android.processor.ParentColumn

@Entity(
    tableName = "DataInputPeriod",
    foreignKeys = [
        ForeignKey(
            entity = DataSetDB::class,
            parentColumns = ["uid"],
            childColumns = ["dataSet"],
            onDelete = ForeignKey.CASCADE,
            deferred = true,
        ),
        ForeignKey(
            entity = PeriodDB::class,
            parentColumns = ["periodId"],
            childColumns = ["period"],
            onDelete = ForeignKey.CASCADE,
            deferred = true,
        ),
    ],
)
internal data class DataInputPeriodDB(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "_id")
    val id: Int = 0,
    @ParentColumn val dataSet: String,
    val period: String,
    val openingDate: String?,
    val closingDate: String?,
) : EntityDB<DataInputPeriod> {

    override fun toDomain(): DataInputPeriod {
        return DataInputPeriod.builder()
            .dataSet(ObjectWithUid.create(dataSet))
            .period(ObjectWithUid.create(period))
            .openingDate(openingDate.toKtxLocalDate())
            .closingDate(closingDate.toKtxLocalDate())
            .build()
    }
}

internal fun DataInputPeriod.toDB(): DataInputPeriodDB {
    return DataInputPeriodDB(
        dataSet = dataSet()!!.uid(),
        period = period().uid(),
        openingDate = openingDate.dateFormat(),
        closingDate = closingDate.dateFormat(),
    )
}
