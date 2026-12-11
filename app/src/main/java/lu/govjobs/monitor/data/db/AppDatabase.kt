package lu.govjobs.monitor.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        JobEntity::class,
        JobDetailEntity::class,
        ScanEntity::class,
        SnapshotEntryEntity::class,
        LogEntryEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun jobDao(): JobDao
    abstract fun scanDao(): ScanDao
    abstract fun logDao(): LogDao

    companion object {
        private const val NAME = "govjobs-monitor.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2)
                .build()

        /** v1 -> v2: "seen" marker. Purely additive, every existing row and snapshot is kept. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE jobs ADD COLUMN seenAt INTEGER")
            }
        }
    }
}
