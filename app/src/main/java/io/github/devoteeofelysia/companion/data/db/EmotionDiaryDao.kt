package io.github.devoteeofelysia.companion.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EmotionDiaryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: EmotionDiaryEntity): Long

    @Query("SELECT * FROM emotion_diary WHERE auto_key = :key LIMIT 1")
    suspend fun byAutoKey(key: String): EmotionDiaryEntity?

    @Query("SELECT * FROM emotion_diary WHERE id = :id")
    suspend fun byId(id: Long): EmotionDiaryEntity?

    @Query("SELECT * FROM emotion_diary ORDER BY diary_date DESC, created_at DESC")
    fun observeAll(): Flow<List<EmotionDiaryEntity>>

    @Query("SELECT * FROM emotion_diary ORDER BY diary_date ASC")
    suspend fun all(): List<EmotionDiaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<EmotionDiaryEntity>)

    @Query("DELETE FROM emotion_diary")
    suspend fun clear()

    @Query("UPDATE emotion_diary SET mood_label = :label, mood_intensity = :intensity, note = :note, updated_at = :now, user_edited = 1 WHERE id = :id")
    suspend fun updateContent(id: Long, label: String, intensity: Int, note: String, now: Long)

    @Query("DELETE FROM emotion_diary WHERE id = :id")
    suspend fun delete(id: Long)
}
