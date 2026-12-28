package dev.facilita.sigaadebolso.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CourseEntity::class,
        SyncMetaEntity::class,
        CalendarSnapshotEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class SigaaDatabase : RoomDatabase() {
    abstract fun sigaaDao(): SigaaDao

    companion object {
        private const val DB_NAME = "sigaa_de_bolso.db"

        @Volatile
        private var instance: SigaaDatabase? = null

        fun getInstance(context: Context): SigaaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SigaaDatabase::class.java,
                    DB_NAME,
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
