package io.github.devoteeofelysia.companion.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DdlDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: DdlEntity): Long

    @Update
    suspend fun update(item: DdlEntity)

    @Query("SELECT * FROM ddl_item ORDER BY done ASC, due_at ASC")
    fun observeAll(): Flow<List<DdlEntity>>

    @Query("SELECT * FROM ddl_item WHERE done = 0 ORDER BY due_at ASC")
    suspend fun listPending(): List<DdlEntity>

    @Query("SELECT * FROM ddl_item WHERE done = 0 AND due_at <= :until ORDER BY due_at ASC LIMIT :limit")
    suspend fun upcoming(until: Long, limit: Int = 8): List<DdlEntity>

    @Query("SELECT * FROM ddl_item WHERE id = :id")
    suspend fun byId(id: Long): DdlEntity?

    @Query("SELECT * FROM ddl_item WHERE calendar_event_id = :eventId LIMIT 1")
    suspend fun byCalendarEventId(eventId: Long): DdlEntity?

    @Query("DELETE FROM ddl_item WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CourseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(course: CourseEntity): Long

    @Update
    suspend fun update(course: CourseEntity)

    @Query("SELECT * FROM course_slot ORDER BY day_of_week ASC, start_period ASC")
    fun observeAll(): Flow<List<CourseEntity>>

    @Query("SELECT * FROM course_slot ORDER BY day_of_week ASC, start_period ASC")
    suspend fun listAll(): List<CourseEntity>

    @Query("SELECT * FROM course_slot WHERE id = :id")
    suspend fun byId(id: Long): CourseEntity?

    @Query("DELETE FROM course_slot WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM course_slot")
    suspend fun clearAll()
}

@Dao
interface FlashcardDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(card: FlashcardEntity): Long

    @Update
    suspend fun update(card: FlashcardEntity)

    @Query("SELECT * FROM flashcard ORDER BY next_review_at ASC")
    fun observeAll(): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcard WHERE next_review_at <= :now ORDER BY next_review_at ASC")
    suspend fun listDue(now: Long): List<FlashcardEntity>

    @Query("SELECT COUNT(*) FROM flashcard")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM flashcard WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ExpenseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ExpenseEntity): Long

    @Update
    suspend fun update(item: ExpenseEntity)

    @Query("SELECT * FROM expense_record WHERE month_key = :monthKey ORDER BY created_at DESC")
    fun observeByMonth(monthKey: String): Flow<List<ExpenseEntity>>

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM expense_record WHERE month_key = :monthKey")
    fun observeMonthTotal(monthKey: String): Flow<Double>

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM expense_record WHERE month_key = :monthKey")
    suspend fun monthTotal(monthKey: String): Double

    @Query("DELETE FROM expense_record WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CourseGradeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: CourseGradeEntity): Long

    @Update
    suspend fun update(item: CourseGradeEntity)

    @Query("SELECT * FROM course_grade ORDER BY created_at DESC")
    fun observeAll(): Flow<List<CourseGradeEntity>>

    @Query("SELECT * FROM course_grade ORDER BY created_at DESC")
    suspend fun listAll(): List<CourseGradeEntity>

    @Query("DELETE FROM course_grade WHERE id = :id")
    suspend fun deleteById(id: Long)
}
