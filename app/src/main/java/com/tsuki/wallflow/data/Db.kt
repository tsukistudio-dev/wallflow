package com.tsuki.wallflow.data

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
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "wallpapers")
data class WallpaperEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val type: String,
    val filePath: String?,
    val shaderId: String?,
    val mime: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val frameRate: Float,
    val codec: String?,
    val sizeBytes: Long,
    val category: String,
    val tags: String,
    val favorite: Boolean = false,
    val importedAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long = 0L,
    val builtIn: Boolean = false,
    val configJson: String = ""
) {
    fun toModel() = Wallpaper(
        id, title, runCatching { WallpaperType.valueOf(type) }.getOrDefault(WallpaperType.IMAGE),
        filePath, shaderId, mime, width, height, durationMs, frameRate, codec, sizeBytes, category,
        tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }, favorite, importedAt, lastUsedAt,
        builtIn, WallpaperConfig.fromJson(configJson)
    )
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val intervalMinutes: Int = 60,
    val random: Boolean = true,
    val enabled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlist_items", primaryKeys = ["playlistId", "wallpaperId"])
data class PlaylistItemEntity(
    val playlistId: Long,
    val wallpaperId: Long,
    val position: Int
)

@Dao
interface WallpaperDao {
    @Query("SELECT * FROM wallpapers ORDER BY importedAt DESC")
    fun observeAll(): Flow<List<WallpaperEntity>>

    @Query("SELECT * FROM wallpapers WHERE favorite = 1 ORDER BY importedAt DESC")
    fun observeFavorites(): Flow<List<WallpaperEntity>>

    @Query("SELECT * FROM wallpapers WHERE id = :id")
    fun observe(id: Long): Flow<WallpaperEntity?>

    @Query("SELECT * FROM wallpapers WHERE id = :id")
    suspend fun get(id: Long): WallpaperEntity?

    @Query("SELECT * FROM wallpapers WHERE builtIn = 1")
    suspend fun builtIns(): List<WallpaperEntity>

    @Query("SELECT COUNT(*) FROM wallpapers")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: WallpaperEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<WallpaperEntity>): List<Long>

    @Query("UPDATE wallpapers SET favorite = :fav WHERE id = :id")
    suspend fun setFavorite(id: Long, fav: Boolean)

    @Query("UPDATE wallpapers SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query("UPDATE wallpapers SET configJson = :json WHERE id = :id")
    suspend fun setConfig(id: Long, json: String)

    @Query("UPDATE wallpapers SET lastUsedAt = :ts WHERE id = :id")
    suspend fun markUsed(id: Long, ts: Long)

    @Query("UPDATE wallpapers SET category = :category, tags = :tags WHERE id = :id")
    suspend fun setCategory(id: Long, category: String, tags: String)

    @Query("DELETE FROM wallpapers WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM wallpapers WHERE filePath IS NOT NULL AND filePath = :path")
    suspend fun byPath(path: String): WallpaperEntity?
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun get(id: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE enabled = 1")
    suspend fun enabled(): List<PlaylistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(p: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE playlists SET intervalMinutes = :minutes, random = :random, enabled = :enabled WHERE id = :id")
    suspend fun update(id: Long, minutes: Int, random: Boolean, enabled: Boolean)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeItems(playlistId: Long): Flow<List<PlaylistItemEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun items(playlistId: Long): List<PlaylistItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addItem(item: PlaylistItemEntity)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND wallpaperId = :wallpaperId")
    suspend fun removeItem(playlistId: Long, wallpaperId: Long)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun clear(playlistId: Long)

    @Transaction
    suspend fun reorder(playlistId: Long, ordered: List<Long>) {
        clear(playlistId)
        ordered.forEachIndexed { index, id -> addItem(PlaylistItemEntity(playlistId, id, index)) }
    }
}

@Database(
    entities = [WallpaperEntity::class, PlaylistEntity::class, PlaylistItemEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun wallpapers(): WallpaperDao
    abstract fun playlists(): PlaylistDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "wallflow.db")
                .fallbackToDestructiveMigration()
                .build().also { instance = it }
        }
    }
}
