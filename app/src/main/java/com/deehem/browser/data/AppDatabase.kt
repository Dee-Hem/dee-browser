package com.deehem.browser.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "history")
data class HistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val visitedAt: Long
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val folderId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val pinned: Boolean = false
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tab_groups")
data class TabGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Int
)

@Entity(tableName = "downloads")
data class DownloadRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val fileName: String,
    val mime: String,
    val size: Long,
    val status: String,
    val dmId: Long?,
    val localPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class VisitedUrl(val url: String, val title: String, val visits: Int)

@Dao
interface HistoryDao {
    @Insert
    suspend fun insert(entry: HistoryEntry): Long

    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT :limit")
    fun recent(limit: Int = 500): Flow<List<HistoryEntry>>

    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT :limit")
    suspend fun recentOnce(limit: Int = 500): List<HistoryEntry>

    @Query("SELECT * FROM history WHERE url LIKE :q OR title LIKE :q ORDER BY visitedAt DESC LIMIT 200")
    suspend fun search(q: String): List<HistoryEntry>

    @Query("SELECT url, title, COUNT(*) AS visits FROM history GROUP BY url ORDER BY visits DESC LIMIT :limit")
    suspend fun mostVisited(limit: Int = 12): List<VisitedUrl>

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("DELETE FROM history WHERE visitedAt BETWEEN :from AND :to")
    suspend fun deleteRange(from: Long, to: Long)

    @Query("DELETE FROM history")
    suspend fun clear()
}

@Dao
interface BookmarkDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Update
    suspend fun update(bookmark: BookmarkEntity)

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun all(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    suspend fun allOnce(): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks WHERE folderId IS NULL ORDER BY createdAt DESC")
    suspend fun rootBookmarks(): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks WHERE pinned = 1 ORDER BY createdAt DESC LIMIT 8")
    suspend fun pinned(): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): BookmarkEntity?

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE bookmarks SET folderId = :folderId WHERE id = :id")
    suspend fun moveToFolder(id: Long, folderId: Long?)

    @Query("UPDATE bookmarks SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("DELETE FROM bookmarks")
    suspend fun clear()
}

@Dao
interface FolderDao {
    @Insert
    suspend fun insert(folder: FolderEntity): Long

    @Query("SELECT * FROM folders ORDER BY name")
    fun all(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY name")
    suspend fun allOnce(): List<FolderEntity>

    @Query("UPDATE folders SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface GroupDao {
    @Insert
    suspend fun insert(group: TabGroupEntity): Long

    @Query("SELECT * FROM tab_groups ORDER BY id")
    fun all(): Flow<List<TabGroupEntity>>

    @Query("SELECT * FROM tab_groups ORDER BY id")
    suspend fun allOnce(): List<TabGroupEntity>

    @Query("DELETE FROM tab_groups WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface DownloadDao {
    @Insert
    suspend fun insert(row: DownloadRow): Long

    @Update
    suspend fun update(row: DownloadRow)

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun all(): Flow<List<DownloadRow>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun byId(id: Long): DownloadRow?

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM downloads")
    suspend fun clear()
}

@Database(
    entities = [
        HistoryEntry::class,
        BookmarkEntity::class,
        FolderEntity::class,
        TabGroupEntity::class,
        DownloadRow::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao
    abstract fun bookmarks(): BookmarkDao
    abstract fun folders(): FolderDao
    abstract fun groups(): GroupDao
    abstract fun downloads(): DownloadDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "dee-browser.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
    }
}
