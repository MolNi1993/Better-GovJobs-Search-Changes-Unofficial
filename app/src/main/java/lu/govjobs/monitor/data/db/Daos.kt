package lu.govjobs.monitor.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface JobDao {

    @Transaction
    @Query("SELECT * FROM jobs ORDER BY lastSeenAt DESC")
    fun observeAll(): Flow<List<JobWithDetail>>

    @Transaction
    @Query("SELECT * FROM jobs WHERE identityKey = :identityKey LIMIT 1")
    fun observeOne(identityKey: String): Flow<JobWithDetail?>

    @Transaction
    @Query("SELECT * FROM jobs WHERE identityKey = :identityKey LIMIT 1")
    suspend fun findOne(identityKey: String): JobWithDetail?

    @Query("SELECT * FROM jobs")
    suspend fun allJobs(): List<JobEntity>

    @Query("SELECT identityKey FROM jobs")
    suspend fun allIdentityKeys(): List<String>

    @Query("SELECT COUNT(*) FROM jobs WHERE active = 1")
    fun observeActiveCount(): Flow<Int>

    @Upsert
    suspend fun upsertAll(jobs: List<JobEntity>)

    @Upsert
    suspend fun upsertDetail(detail: JobDetailEntity)

    @Query(
        "UPDATE jobs SET active = 0, lastChangeState = :state, lastChangeScanId = :scanId, " +
            "lastChangedAt = :timestamp WHERE identityKey IN (:identityKeys)"
    )
    suspend fun markRemoved(identityKeys: List<String>, state: String, scanId: Long, timestamp: Long)

    @Query("UPDATE jobs SET seenAt = :timestamp WHERE identityKey = :identityKey AND seenAt IS NULL")
    suspend fun markSeen(identityKey: String, timestamp: Long)

    @Query("UPDATE jobs SET seenAt = NULL WHERE identityKey = :identityKey")
    suspend fun markUnseen(identityKey: String)

    /**
     * Marks an offer as a favourite. An existing mark keeps its date, and an offer that is no longer
     * in the database is ignored.
     */
    @Query(
        "INSERT OR IGNORE INTO favorites (identityKey, addedAt) " +
            "SELECT identityKey, :addedAt FROM jobs WHERE identityKey = :identityKey"
    )
    suspend fun addFavorite(identityKey: String, addedAt: Long)

    @Query("DELETE FROM favorites WHERE identityKey = :identityKey")
    suspend fun removeFavorite(identityKey: String)

    /** Detail pages and favourite marks are deleted along with their jobs (foreign keys). */
    @Query("DELETE FROM jobs")
    suspend fun deleteAll()
}

@Dao
interface ScanDao {

    @Insert
    suspend fun insert(scan: ScanEntity): Long

    @Update
    suspend fun update(scan: ScanEntity)

    @Query("SELECT * FROM scans WHERE scanId = :scanId LIMIT 1")
    suspend fun findById(scanId: Long): ScanEntity?

    @Query("SELECT * FROM scans ORDER BY startedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ScanEntity>>

    @Query("SELECT * FROM scans WHERE status = 'SUCCESS' ORDER BY finishedAt DESC LIMIT 1")
    suspend fun lastSuccessful(): ScanEntity?

    @Query("SELECT * FROM scans WHERE status = 'SUCCESS' ORDER BY finishedAt DESC LIMIT 1")
    fun observeLastSuccessful(): Flow<ScanEntity?>

    @Query(
        "SELECT COUNT(*) FROM scans WHERE status = 'SUCCESS' " +
            "AND finishedAt >= :fromInclusive AND finishedAt < :toExclusive"
    )
    suspend fun countSuccessfulBetween(fromInclusive: Long, toExclusive: Long): Int

    @Query("UPDATE scans SET status = 'FAILED', finishedAt = :timestamp, errorMessage = :message WHERE status = 'RUNNING'")
    suspend fun failAllRunning(timestamp: Long, message: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshotEntries(entries: List<SnapshotEntryEntity>)

    @Query("SELECT * FROM snapshot_entries WHERE scanId = :scanId")
    suspend fun snapshotOf(scanId: Long): List<SnapshotEntryEntity>

    @Query("DELETE FROM snapshot_entries WHERE scanId NOT IN (SELECT scanId FROM scans WHERE status = 'SUCCESS' ORDER BY finishedAt DESC LIMIT :keep)")
    suspend fun pruneSnapshots(keep: Int)

    @Query("DELETE FROM scans")
    suspend fun deleteAllScans()

    @Query("DELETE FROM snapshot_entries")
    suspend fun deleteAllSnapshots()
}

@Dao
interface LogDao {

    @Insert
    suspend fun insert(entry: LogEntryEntity)

    @Insert
    suspend fun insertAll(entries: List<LogEntryEntity>)

    @Query("SELECT * FROM scan_logs WHERE scanId = :scanId ORDER BY id ASC")
    fun observeForScan(scanId: Long): Flow<List<LogEntryEntity>>

    @Query("SELECT * FROM scan_logs WHERE scanId = :scanId ORDER BY id ASC")
    suspend fun forScan(scanId: Long): List<LogEntryEntity>

    @Query("SELECT * FROM scan_logs ORDER BY id DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<LogEntryEntity>

    @Query("DELETE FROM scan_logs WHERE scanId NOT IN (SELECT scanId FROM scans ORDER BY startedAt DESC LIMIT :keep)")
    suspend fun pruneKeepingRecentScans(keep: Int)

    @Query("DELETE FROM scan_logs")
    suspend fun deleteAll()
}
