package org.hisp.dhis.android.persistence.trackedentity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import org.hisp.dhis.android.core.trackedentity.internal.TrackedEntityInstanceSync
import org.hisp.dhis.android.core.util.dateFormatNonNull
import org.hisp.dhis.android.core.util.toJavaDateNonNull
import org.hisp.dhis.android.persistence.common.EntityDB
import org.hisp.dhis.android.persistence.program.ProgramDB

@Entity(
    tableName = "TrackedEntityInstanceSync",
    foreignKeys = [
        ForeignKey(
            entity = ProgramDB::class,
            parentColumns = ["uid"],
            childColumns = ["program"],
            onDelete = ForeignKey.CASCADE,
            deferred = true,
        ),
    ],
    indices = [
        Index(
            name = "teisync_program_orgunit_workinglists",
            value = ["program", "organisationUnitIdsHash", "workingListsHash"],
            unique = true,
        ),
    ],
)
internal data class TrackedEntityInstanceSyncDB(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "_id")
    val id: Int = 0,
    val program: String?,
    val organisationUnitIdsHash: Int,
    val downloadLimit: Int,
    val lastUpdated: String,
    val workingListsHash: Int?,
    val eventLimitsHash: Int?,
) : EntityDB<TrackedEntityInstanceSync> {
    override fun toDomain(): TrackedEntityInstanceSync {
        return TrackedEntityInstanceSync.builder()
            .program(program)
            .organisationUnitIdsHash(organisationUnitIdsHash)
            .downloadLimit(downloadLimit)
            .workingListsHash(workingListsHash)
            .eventLimitsHash(eventLimitsHash)
            .lastUpdated(lastUpdated.toJavaDateNonNull())
            .build()
    }
}

internal fun TrackedEntityInstanceSync.toDB(): TrackedEntityInstanceSyncDB {
    return TrackedEntityInstanceSyncDB(
        program = program(),
        organisationUnitIdsHash = organisationUnitIdsHash(),
        downloadLimit = downloadLimit(),
        workingListsHash = workingListsHash(),
        eventLimitsHash = eventLimitsHash(),
        lastUpdated = lastUpdated().dateFormatNonNull(),
    )
}
