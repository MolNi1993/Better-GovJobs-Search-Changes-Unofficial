package lu.govjobs.monitor.data.repo

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import lu.govjobs.monitor.data.db.AppDatabase
import lu.govjobs.monitor.data.db.JobWithDetail
import lu.govjobs.monitor.data.db.LogEntryEntity
import lu.govjobs.monitor.data.db.ScanEntity
import java.time.LocalDate
import java.time.ZoneId

/** Read access to the local dataset plus the few write operations the UI needs. */
class JobRepository(private val db: AppDatabase) {

    fun observeJobs(): Flow<List<JobWithDetail>> = db.jobDao().observeAll()

    fun observeJob(identityKey: String): Flow<JobWithDetail?> = db.jobDao().observeOne(identityKey)

    fun observeActiveCount(): Flow<Int> = db.jobDao().observeActiveCount()

    fun observeLastSuccessfulScan(): Flow<ScanEntity?> = db.scanDao().observeLastSuccessful()

    fun observeRecentScans(limit: Int = 100): Flow<List<ScanEntity>> = db.scanDao().observeRecent(limit)

    fun observeLogs(scanId: Long): Flow<List<LogEntryEntity>> = db.logDao().observeForScan(scanId)

    suspend fun logsFor(scanId: Long): List<LogEntryEntity> = db.logDao().forScan(scanId)

    suspend fun scanById(scanId: Long): ScanEntity? = db.scanDao().findById(scanId)

    suspend fun lastSuccessfulScan(): ScanEntity? = db.scanDao().lastSuccessful()

    /** True when a fully successful scan already happened on the current calendar day. */
    suspend fun hasSuccessfulScanToday(zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val startOfDay = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        val startOfNextDay = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return db.scanDao().countSuccessfulBetween(startOfDay, startOfNextDay) > 0
    }

    suspend fun markSeen(identityKey: String) =
        db.jobDao().markSeen(identityKey, System.currentTimeMillis())

    suspend fun markUnseen(identityKey: String) = db.jobDao().markUnseen(identityKey)

    /** [addedAt] only differs from now when a removal is undone: the original date comes back. */
    suspend fun addFavorite(identityKey: String, addedAt: Long = System.currentTimeMillis()) =
        db.jobDao().addFavorite(identityKey, addedAt)

    suspend fun removeFavorite(identityKey: String) = db.jobDao().removeFavorite(identityKey)

    /** Closes scan rows that were left in RUNNING state by a killed process. */
    suspend fun recoverInterruptedScans(message: String) {
        db.scanDao().failAllRunning(System.currentTimeMillis(), message)
    }

    /** Full reset. Only ever called after an explicit confirmation dialog. */
    suspend fun resetEverything() {
        db.withTransaction {
            db.logDao().deleteAll()
            db.scanDao().deleteAllSnapshots()
            db.scanDao().deleteAllScans()
            db.jobDao().deleteAll()
        }
    }
}
