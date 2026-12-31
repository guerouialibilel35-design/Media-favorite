package com.example.data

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
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.coroutines.flow.Flow

private const val TAG_DELIMITER = "\u001F"

class ClipothequeConverters {
    @TypeConverter
    fun fromStringList(list: List<String>): String =
        list.joinToString(TAG_DELIMITER)

    @TypeConverter
    fun toStringList(raw: String): List<String> =
        if (raw.isBlank()) emptyList() else raw.split(TAG_DELIMITER).filter { it.isNotBlank() }
}

@Entity(tableName = "videos")
data class VideoEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val platform: String,
    val creator: String,
    val genre: String,
    val notes: String,
    val tags: List<String>,
    val durationLabel: String,
    val watchStatus: String,
    val favorite: Boolean,
    val sortOrder: Long,
    val createdAt: Long,
    val updatedAt: Long,
) {
    fun toDomain(): SavedVideo = SavedVideo(
        id = id,
        title = title,
        url = url,
        platform = platform,
        creator = creator,
        genre = genre,
        notes = notes,
        tags = tags,
        durationLabel = durationLabel,
        watchStatus = watchStatus,
        favorite = favorite,
        sortOrder = sortOrder,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}

@Entity(tableName = "meta_items")
data class MetaEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val name: String,
    val colorHex: String,
    val createdAt: Long,
    val updatedAt: Long,
) {
    fun toDomain(): MetaItem = MetaItem(
        id = id,
        kind = kind,
        name = name,
        colorHex = colorHex,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}

@Dao
interface ClipothequeDao {
    @Query("SELECT * FROM videos ORDER BY createdAt DESC")
    fun observeVideos(): Flow<List<VideoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVideo(video: VideoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVideos(videos: List<VideoEntity>)

    @Query("UPDATE videos SET favorite = :favorite, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateFavorite(id: String, favorite: Boolean, updatedAt: Long)

    @Query("UPDATE videos SET watchStatus = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateWatchStatus(id: String, status: String, updatedAt: Long)

    @Query("UPDATE videos SET sortOrder = :sortOrder, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Long, updatedAt: Long)

    @Transaction
    suspend fun swapVideoOrders(
        firstId: String,
        firstNewOrder: Long,
        secondId: String,
        secondNewOrder: Long,
        updatedAt: Long,
    ) {
        updateSortOrder(firstId, firstNewOrder, updatedAt)
        updateSortOrder(secondId, secondNewOrder, updatedAt)
    }

    @Query("UPDATE videos SET genre = :newGenre, updatedAt = :updatedAt WHERE LOWER(genre) = LOWER(:oldGenre)")
    suspend fun renameVideoGenre(oldGenre: String, newGenre: String, updatedAt: Long)

    @Query("UPDATE videos SET genre = :genre, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateVideoGenre(id: String, genre: String, updatedAt: Long)

    @Query("UPDATE videos SET genre = :genre, updatedAt = :updatedAt WHERE id IN (:ids)")
    suspend fun updateVideosGenre(ids: List<String>, genre: String, updatedAt: Long)

    @Query("DELETE FROM videos WHERE id = :id")
    suspend fun deleteVideoById(id: String)

    @Query("SELECT * FROM meta_items ORDER BY createdAt DESC")
    fun observeMetaItems(): Flow<List<MetaEntity>>

    @Query("SELECT COUNT(*) FROM meta_items WHERE kind = :kind")
    suspend fun countMetaByKind(kind: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetaItem(item: MetaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetaItems(items: List<MetaEntity>)

    @Query("UPDATE meta_items SET name = :name, colorHex = :colorHex, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateMetaItem(id: String, name: String, colorHex: String, updatedAt: Long)

    @Query("DELETE FROM meta_items WHERE id = :id")
    suspend fun deleteMetaItemById(id: String)
}

@Database(
    entities = [VideoEntity::class, MetaEntity::class],
    version = 1,
    exportSchema = false,
)
@TypeConverters(ClipothequeConverters::class)
abstract class LocalDatabase : RoomDatabase() {
    abstract fun clipothequeDao(): ClipothequeDao

    companion object {
        @Volatile
        private var instance: LocalDatabase? = null

        fun getInstance(context: Context): LocalDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalDatabase::class.java,
                    "clipotheque_local.db",
                ).build().also { instance = it }
            }
    }
}
