package io.github.nevslie.easypub.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [LibraryEntity::class, BookEntity::class],
    version = 3,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun libraryDao(): LibraryDao

    abstract fun bookDao(): BookDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "easypub.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()

        /** Weiteste Lesestelle. Startwert ist die aktuelle Stelle, mehr ist nicht bekannt. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN furthestProgression REAL")
                db.execSQL("UPDATE books SET furthestProgression = progression")
            }
        }

        /** Papierkorb. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN trashedAt INTEGER")
                db.execSQL("ALTER TABLE books ADD COLUMN trashedFrom TEXT")
            }
        }
    }
}
