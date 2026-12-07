package com.bentogram.app.data.local.room

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FoodItemEntity::class,
        FoodLogEntity::class,
        BowlPresetEntity::class,
        HydrationLogEntity::class,
        SupplementEntity::class,
        SupplementLogEntity::class,
        RecipeEntity::class,
        WeightLogEntity::class,
        ProgressPhotoEntity::class,
        OfflineAiQueueEntity::class,
        UserProfileEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class BentoDatabase : RoomDatabase() {
    abstract fun foodItemDao(): FoodItemDao
    abstract fun foodLogDao(): FoodLogDao
    abstract fun bowlPresetDao(): BowlPresetDao
    abstract fun hydrationLogDao(): HydrationLogDao
    abstract fun supplementDao(): SupplementDao
    abstract fun supplementLogDao(): SupplementLogDao
    abstract fun recipeDao(): RecipeDao
    abstract fun weightLogDao(): WeightLogDao
    abstract fun progressPhotoDao(): ProgressPhotoDao
    abstract fun offlineAiQueueDao(): OfflineAiQueueDao
    abstract fun userProfileDao(): UserProfileDao

    companion object {
        @Volatile
        private var INSTANCE: BentoDatabase? = null

        fun getInstance(context: Context): BentoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BentoDatabase::class.java,
                    "bentogram_db"
                ).fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
