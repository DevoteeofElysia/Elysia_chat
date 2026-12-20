package io.github.devoteeofelysia.companion.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ElysiaLetterDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ElysiaLetterEntity): Long

    @Update
    suspend fun update(item: ElysiaLetterEntity)

    @Query("SELECT * FROM elysia_letter ORDER BY opened ASC, created_at DESC")
    fun observeAll(): Flow<List<ElysiaLetterEntity>>

    @Query("SELECT * FROM elysia_letter ORDER BY created_at DESC")
    suspend fun listAll(): List<ElysiaLetterEntity>

    @Query("SELECT * FROM elysia_letter WHERE id = :id")
    suspend fun byId(id: Long): ElysiaLetterEntity?

    @Query("SELECT * FROM elysia_letter WHERE opened = 0 AND unlock_at <= :now ORDER BY unlock_at ASC")
    suspend fun listUnlockedUnread(now: Long): List<ElysiaLetterEntity>

    @Query("SELECT * FROM elysia_letter WHERE opened = 0 AND unlock_at > :now ORDER BY unlock_at ASC")
    suspend fun listLockedFuture(now: Long): List<ElysiaLetterEntity>

    @Query("DELETE FROM elysia_letter WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SpecialDayDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SpecialDayEntity): Long

    @Update
    suspend fun update(item: SpecialDayEntity)

    @Query("SELECT * FROM special_day ORDER BY is_builtin DESC, date_iso ASC")
    fun observeAll(): Flow<List<SpecialDayEntity>>

    @Query("SELECT * FROM special_day ORDER BY date_iso ASC")
    suspend fun listAll(): List<SpecialDayEntity>

    @Query("SELECT * FROM special_day WHERE id = :id")
    suspend fun byId(id: Long): SpecialDayEntity?

    @Query("SELECT COUNT(*) FROM special_day WHERE is_builtin = 1")
    suspend fun countBuiltin(): Int

    @Query("DELETE FROM special_day WHERE id = :id")
    suspend fun deleteById(id: Long)
}
