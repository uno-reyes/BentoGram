package com.bentogram.app.data.local.room

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FoodItemDao {
    @Query("SELECT * FROM food_items ORDER BY isFavorite DESC, name ASC")
    fun observeAll(): Flow<List<FoodItemEntity>>

    @Query("SELECT * FROM food_items WHERE name LIKE '%' || :query || '%' OR localName LIKE '%' || :query || '%' OR category LIKE '%' || :query || '%' ORDER BY isFavorite DESC, name ASC")
    fun search(query: String): Flow<List<FoodItemEntity>>

    @Query("SELECT * FROM food_items")
    suspend fun getAllOnce(): List<FoodItemEntity>

    @Query("SELECT * FROM food_items WHERE barcode = :barcode LIMIT 1")
    suspend fun findByBarcode(barcode: String): FoodItemEntity?

    @Query("SELECT COUNT(*) FROM food_items")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<FoodItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: FoodItemEntity): Long

    @Update
    suspend fun update(item: FoodItemEntity)
}

@Dao
interface FoodLogDao {
    @Query("SELECT * FROM food_logs WHERE dateEpochDay = :day ORDER BY timestampMs DESC")
    fun observeByDay(day: Long): Flow<List<FoodLogEntity>>

    @Query("SELECT * FROM food_logs WHERE dateEpochDay BETWEEN :startDay AND :endDay ORDER BY dateEpochDay ASC, timestampMs ASC")
    fun observeRange(startDay: Long, endDay: Long): Flow<List<FoodLogEntity>>

    @Query("SELECT * FROM food_logs WHERE dateEpochDay = :day")
    suspend fun getByDayOnce(day: Long): List<FoodLogEntity>

    @Query("SELECT * FROM food_logs ORDER BY timestampMs DESC")
    suspend fun getAllOnce(): List<FoodLogEntity>

    @Query("SELECT * FROM food_logs GROUP BY foodName ORDER BY COUNT(*) DESC LIMIT 8")
    fun observeFrequentFoods(): Flow<List<FoodLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: FoodLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<FoodLogEntity>)

    @Delete
    suspend fun delete(log: FoodLogEntity)

    @Query("DELETE FROM food_logs")
    suspend fun deleteAll()
}

@Dao
interface BowlPresetDao {
    @Query("SELECT * FROM bowl_presets ORDER BY name ASC")
    fun observeAll(): Flow<List<BowlPresetEntity>>

    @Query("SELECT * FROM bowl_presets")
    suspend fun getAllOnce(): List<BowlPresetEntity>

    @Query("SELECT COUNT(*) FROM bowl_presets")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(preset: BowlPresetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(presets: List<BowlPresetEntity>)

    @Delete
    suspend fun delete(preset: BowlPresetEntity)
}

@Dao
interface HydrationLogDao {
    @Query("SELECT * FROM hydration_logs WHERE dateEpochDay = :day ORDER BY timestampMs DESC")
    fun observeByDay(day: Long): Flow<List<HydrationLogEntity>>

    @Query("SELECT * FROM hydration_logs")
    suspend fun getAllOnce(): List<HydrationLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: HydrationLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<HydrationLogEntity>)

    @Query("DELETE FROM hydration_logs")
    suspend fun deleteAll()
}

@Dao
interface SupplementDao {
    @Query("SELECT * FROM supplements ORDER BY isInDailyStack DESC, name ASC")
    fun observeAll(): Flow<List<SupplementEntity>>

    @Query("SELECT * FROM supplements")
    suspend fun getAllOnce(): List<SupplementEntity>

    @Query("SELECT COUNT(*) FROM supplements")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SupplementEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SupplementEntity>)

    @Update
    suspend fun update(item: SupplementEntity)

    @Delete
    suspend fun delete(item: SupplementEntity)
}

@Dao
interface SupplementLogDao {
    @Query("SELECT * FROM supplement_logs WHERE dateEpochDay = :day ORDER BY timestampMs DESC")
    fun observeByDay(day: Long): Flow<List<SupplementLogEntity>>

    @Query("SELECT * FROM supplement_logs")
    suspend fun getAllOnce(): List<SupplementLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: SupplementLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<SupplementLogEntity>)

    @Delete
    suspend fun delete(log: SupplementLogEntity)

    @Query("DELETE FROM supplement_logs")
    suspend fun deleteAll()
}

@Dao
interface RecipeDao {
    @Query("SELECT * FROM recipes ORDER BY isCustom DESC, name ASC")
    fun observeAll(): Flow<List<RecipeEntity>>

    @Query("SELECT * FROM recipes")
    suspend fun getAllOnce(): List<RecipeEntity>

    @Query("SELECT COUNT(*) FROM recipes")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(recipe: RecipeEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(recipes: List<RecipeEntity>)

    @Delete
    suspend fun delete(recipe: RecipeEntity)
}

@Dao
interface WeightLogDao {
    @Query("SELECT * FROM weight_logs ORDER BY dateEpochDay ASC")
    fun observeAll(): Flow<List<WeightLogEntity>>

    @Query("SELECT * FROM weight_logs ORDER BY dateEpochDay ASC")
    suspend fun getAllOnce(): List<WeightLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: WeightLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(logs: List<WeightLogEntity>)

    @Query("DELETE FROM weight_logs")
    suspend fun deleteAll()
}

@Dao
interface ProgressPhotoDao {
    @Query("SELECT * FROM progress_photos ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<ProgressPhotoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(photo: ProgressPhotoEntity): Long

    @Delete
    suspend fun delete(photo: ProgressPhotoEntity)
}

@Dao
interface OfflineAiQueueDao {
    @Query("SELECT * FROM offline_ai_queue ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<OfflineAiQueueEntity>>

    @Query("SELECT * FROM offline_ai_queue WHERE status = 'PENDING' ORDER BY createdAtMs ASC")
    suspend fun getPending(): List<OfflineAiQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: OfflineAiQueueEntity): Long

    @Update
    suspend fun update(item: OfflineAiQueueEntity)
}

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1")
    suspend fun getProfileOnce(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)
}
