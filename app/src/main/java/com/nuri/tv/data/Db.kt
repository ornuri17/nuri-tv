package com.nuri.tv.data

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String
) {
    fun toModel() = Category(id, name, kind)
    companion object { fun of(c: Category) = CategoryEntity(c.id, c.name, c.kind) }
}

@Entity(tableName = "channels")
data class ChannelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryId: String,
    val categoryName: String,
    val logo: String,
    val epgId: String,
    val streamUrl: String,
    val number: Int
) {
    fun toModel() = Channel(id, name, categoryId, categoryName, logo, epgId, streamUrl, number)
    companion object {
        fun of(c: Channel) = ChannelEntity(
            c.id, c.name, c.categoryId, c.categoryName, c.logo, c.epgId, c.streamUrl, c.number
        )
    }
}

@Entity(tableName = "vod")
data class VodEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryId: String,
    val categoryName: String,
    val poster: String,
    val streamUrl: String,
    val extension: String,
    val rating: String,
    val isSeries: Boolean
) {
    fun toModel() = VodItem(id, name, categoryId, categoryName, poster, streamUrl, extension, rating, isSeries)
    companion object {
        fun of(v: VodItem) = VodEntity(
            v.id, v.name, v.categoryId, v.categoryName, v.poster, v.streamUrl,
            v.extension, v.rating, v.isSeries
        )
    }
}

@Entity(tableName = "epg", primaryKeys = ["channelEpgId", "startMs"])
data class EpgEntity(
    val channelEpgId: String,
    val title: String,
    val description: String,
    val startMs: Long,
    val endMs: Long
) {
    fun toModel() = EpgProgram(channelEpgId, title, description, startMs, endMs)
    companion object {
        fun of(p: EpgProgram) = EpgEntity(p.channelEpgId, p.title, p.description, p.startMs, p.endMs)
    }
}

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val channelId: String,
    val sortOrder: Int,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recents")
data class RecentEntity(
    @PrimaryKey val channelId: String,
    val watchedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "continue_watching")
data class ContinueEntity(
    @PrimaryKey val itemKey: String, // vod id or episode stream url hash key
    val title: String,
    val poster: String,
    val streamUrl: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface NuriDao {
    @Query("SELECT * FROM categories ORDER BY name")
    fun categories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM channels ORDER BY number, name")
    fun channels(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM vod ORDER BY name")
    fun vod(): Flow<List<VodEntity>>

    @Query("SELECT * FROM favorites ORDER BY sortOrder")
    fun favorites(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM recents ORDER BY watchedAt DESC LIMIT 30")
    fun recents(): Flow<List<RecentEntity>>

    @Query("SELECT * FROM continue_watching ORDER BY updatedAt DESC LIMIT 30")
    fun continueWatching(): Flow<List<ContinueEntity>>

    @Query(
        "SELECT * FROM epg WHERE endMs > :fromMs AND startMs < :toMs ORDER BY channelEpgId, startMs"
    )
    fun epgWindow(fromMs: Long, toMs: Long): Flow<List<EpgEntity>>

    @Query("SELECT * FROM epg WHERE channelEpgId = :epgId AND endMs > :fromMs ORDER BY startMs LIMIT 100")
    suspend fun epgForChannel(epgId: String, fromMs: Long): List<EpgEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(items: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannels(items: List<ChannelEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVod(items: List<VodEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEpg(items: List<EpgEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(item: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecent(item: RecentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContinue(item: ContinueEntity)

    @Query("DELETE FROM categories")
    suspend fun clearCategories()

    @Query("DELETE FROM channels")
    suspend fun clearChannels()

    @Query("DELETE FROM vod")
    suspend fun clearVod()

    @Query("DELETE FROM epg WHERE endMs < :beforeMs")
    suspend fun pruneEpg(beforeMs: Long)

    @Query("DELETE FROM favorites WHERE channelId = :id")
    suspend fun deleteFavorite(id: String)

    @Query("DELETE FROM continue_watching WHERE itemKey = :key")
    suspend fun deleteContinue(key: String)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM favorites")
    suspend fun maxFavoriteOrder(): Int

    @Query("SELECT COUNT(*) FROM channels")
    suspend fun channelCount(): Int
}

@Database(
    entities = [
        CategoryEntity::class, ChannelEntity::class, VodEntity::class, EpgEntity::class,
        FavoriteEntity::class, RecentEntity::class, ContinueEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NuriDb : RoomDatabase() {
    abstract fun dao(): NuriDao

    companion object {
        @Volatile private var instance: NuriDb? = null
        fun get(context: Context): NuriDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, NuriDb::class.java, "nuri-tv.db")
                .fallbackToDestructiveMigration()
                .build().also { instance = it }
        }
    }
}
