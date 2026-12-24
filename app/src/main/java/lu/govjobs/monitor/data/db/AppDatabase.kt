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
        FavoriteEntity::class,
        ScanEntity::class,
        SnapshotEntryEntity::class,
        LogEntryEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun jobDao(): JobDao
    abstract fun scanDao(): ScanDao
    abstract fun logDao(): LogDao

    companion object {
        private const val NAME = "govjobs-monitor.db"

        fun build(context: Context, name: String = NAME): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()

        /** v1 -> v2: "seen" marker. Purely additive, every existing row and snapshot is kept. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE jobs ADD COLUMN seenAt INTEGER")
            }
        }

        /** v2 -> v3: table of favourites. Purely additive, every existing row and snapshot is kept. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favorites` (`identityKey` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`identityKey`), FOREIGN KEY(`identityKey`) REFERENCES `jobs`(`identityKey`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
            }
        }
    }
}
