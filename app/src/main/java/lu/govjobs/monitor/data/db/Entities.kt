package lu.govjobs.monitor.data.db

import androidx.room.Entity
import androidx.room.Embedded
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "jobs",
    indices = [
        Index("active"),
        Index("lastChangeState"),
        Index("lastChangeScanId"),
        Index("normalizedCareerGroup")
    ]
)
data class JobEntity(
    @PrimaryKey val identityKey: String,
    /** All GovJobs reference numbers of this offer, comma separated, sorted. */
    val references: String,
    val title: String,
    val canonicalUrl: String,
    val studyLevel: String?,
    val jobCategory: String?,
    val status: String?,
    val workload: String?,
    val ministry: String?,
    val administration: String?,
    val municipality: String?,
    val region: String?,
    val applicationDeadline: String?,
    /** Which GovJobs label the remuneration came from ("Groupe de traitement", ...). */
    val remunerationType: String?,
    /** The untouched original value. Never replaced by the normalised form. */
    val remunerationRaw: String?,
    val normalizedCareerGroup: String?,
    val nationality: String?,
    val vacancies: String?,
    val contractType: String?,
    val place: String?,
    /** Optional YYYY-MM-DD hint taken from the URL. Not a publication date. */
    val urlDateHint: String?,
    val extraFieldsJson: String,
    /** When this app first discovered the offer. Explicitly not the GovJobs publication date. */
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val lastChangedAt: Long,
    val active: Boolean,
    val contentHash: String,
    val lastChangeState: String,
    val lastChangeScanId: Long,
    val detailFetchedAt: Long?,
    /** When the user first opened this offer in the app. Null = not yet seen. Added in DB v2. */
    val seenAt: Long? = null
)

@Entity(
    tableName = "job_details",
    foreignKeys = [
        ForeignKey(
            entity = JobEntity::class,
            parentColumns = ["identityKey"],
            childColumns = ["identityKey"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class JobDetailEntity(
    @PrimaryKey val identityKey: String,
    val sourceUrl: String,
    val fetchedAt: Long,
    val informationsGenerales: String?,
    val quiRecrute: String?,
    val missions: String?,
    val profil: String?,
    val competencesTechniques: String?,
    val competencesComportementales: String?,
    val atouts: String?,
    val conditionsAdmission: String?,
    val niveauEtudes: String?,
    val langues: String?,
    val nationalite: String?,
    val documentsAFournir: String?,
    val contactName: String?,
    val contactEmail: String?,
    val contactPhone: String?,
    val extraFieldsJson: String
)

@Entity(tableName = "scans")
data class ScanEntity(
    @PrimaryKey(autoGenerate = true) val scanId: Long = 0L,
    val startedAt: Long,
    val finishedAt: Long?,
    /** RUNNING | SUCCESS | INCOMPLETE | FAILED */
    val status: String,
    /** MANUAL | AUTO_ON_OPEN | BACKGROUND */
    val trigger: String,
    val pagesLoaded: Int = 0,
    val jobsParsed: Int = 0,
    val totalReported: Int? = null,
    val newCount: Int = 0,
    val changedCount: Int = 0,
    val reappearedCount: Int = 0,
    val removedCount: Int = 0,
    val unchangedCount: Int = 0,
    val detailsFetched: Int = 0,
    val isBaseline: Boolean = false,
    val errorMessage: String? = null,
    val warningsJson: String = "[]"
)

/**
 * Membership of the snapshot produced by one *successful* scan. This is what a later scan compares
 * against, which is why a failed or incomplete scan never writes rows here.
 */
@Entity(
    tableName = "snapshot_entries",
    primaryKeys = ["scanId", "identityKey"],
    indices = [Index("scanId"), Index("identityKey")]
)
data class SnapshotEntryEntity(
    val scanId: Long,
    val identityKey: String,
    val contentHash: String
)

@Entity(tableName = "scan_logs", indices = [Index("scanId")])
data class LogEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val scanId: Long,
    val timestamp: Long,
    /** DEBUG | INFO | WARN | ERROR */
    val level: String,
    val message: String
)

/**
 * One offer the user marked as a favourite. Added in DB v3.
 *
 * Deliberately a table of its own instead of a column in "jobs": a scan rewrites the job rows from
 * the state it read when it started, so a mark set while a scan is running could get lost there.
 */
@Entity(
    tableName = "favorites",
    foreignKeys = [
        ForeignKey(
            entity = JobEntity::class,
            parentColumns = ["identityKey"],
            childColumns = ["identityKey"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class FavoriteEntity(
    @PrimaryKey val identityKey: String,
    /** When the user marked the offer. */
    val addedAt: Long
)

/**
 * A job together with its (optional) detail-page content and favourite mark, used by the UI and the
 * full-text search.
 */
data class JobWithDetail(
    @Embedded val job: JobEntity,
    @Relation(parentColumn = "identityKey", entityColumn = "identityKey")
    val detail: JobDetailEntity?,
    /** Null = not a favourite. */
    @Relation(parentColumn = "identityKey", entityColumn = "identityKey")
    val favorite: FavoriteEntity? = null
)
