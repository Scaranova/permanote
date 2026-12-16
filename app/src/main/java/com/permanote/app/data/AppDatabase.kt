package com.permanote.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY triggerAt IS NULL, triggerAt, createdAt DESC")
    fun observeAll(): Flow<List<Note>>

    @Query("SELECT DISTINCT tag FROM notes WHERE tag IS NOT NULL AND tag != '' ORDER BY tag")
    fun observeTags(): Flow<List<String>>

    @Query("SELECT * FROM notes")
    suspend fun all(): List<Note>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun get(id: Long): Note?

    @Query("SELECT * FROM notes WHERE status = 'SHOWING' AND enabled = 1")
    suspend fun showing(): List<Note>

    @Insert
    suspend fun insert(note: Note): Long

    @Update
    suspend fun update(note: Note)

    @Delete
    suspend fun delete(note: Note)
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name")
    fun observeAll(): Flow<List<Folder>>

    @Insert
    suspend fun insert(folder: Folder): Long

    @Delete
    suspend fun delete(folder: Folder)
}

@Database(entities = [Note::class, Folder::class], version = 2, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun folderDao(): FolderDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "permanote.db")
                .addMigrations(MIGRATION_1_2)
                .build()

        /** Adds completedAt; notes that already went off in the past count as done. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN completedAt INTEGER")
                db.execSQL(
                    "UPDATE notes SET completedAt = triggerAt WHERE status = 'IDLE' AND triggerAt IS NOT NULL " +
                        "AND triggerAt < CAST(strftime('%s', 'now') AS INTEGER) * 1000",
                )
            }
        }
    }
}
