package io.github.devoteeofelysia.companion.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface MemoryVectorDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MemoryVectorEntity>)

    @Query("SELECT * FROM memory_vector ORDER BY id ASC")
    suspend fun all(): List<MemoryVectorEntity>

    @Query("SELECT COUNT(*) FROM memory_vector")
    fun observeCount(): kotlinx.coroutines.flow.Flow<Int>

    @Query("DELETE FROM memory_vector")
    suspend fun clear()
}
