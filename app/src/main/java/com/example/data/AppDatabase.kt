package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BetHistoryDao {
    @Query("SELECT * FROM bet_history ORDER BY id DESC LIMIT 500")
    fun observeRecentBets(): Flow<List<BetRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBet(bet: BetRecordEntity): Long

    @Query("DELETE FROM bet_history")
    suspend fun clearAll()
}

@Dao
interface StrategyDao {
    @Query("SELECT * FROM strategies ORDER BY isCustom DESC, id ASC")
    fun observeStrategies(): Flow<List<StrategyEntity>>

    @Query("SELECT COUNT(*) FROM strategies")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<StrategyEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: StrategyEntity): Long

    @Update
    suspend fun update(item: StrategyEntity)

    @Query("DELETE FROM strategies WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ScriptDao {
    @Query("SELECT * FROM saved_scripts ORDER BY updatedAt DESC")
    fun observeScripts(): Flow<List<SavedScriptEntity>>

    @Query("SELECT COUNT(*) FROM saved_scripts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SavedScriptEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SavedScriptEntity): Long

    @Query("DELETE FROM saved_scripts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [BetRecordEntity::class, StrategyEntity::class, SavedScriptEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun betHistoryDao(): BetHistoryDao
    abstract fun strategyDao(): StrategyDao
    abstract fun scriptDao(): ScriptDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "dicebot_database.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
