package io.github.devoteeofelysia.companion.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
@Dao
interface SummaryWindowDao {
    @Insert
    suspend fun insert(window: SummaryWindowEntity)

    @Update
    suspend fun update(window: SummaryWindowEntity)

    @Query("SELECT * FROM summary_window WHERE id = :id")
    suspend fun byId(id: String): SummaryWindowEntity?

    @Query("SELECT * FROM summary_window WHERE status = 'open' ORDER BY window_end DESC LIMIT 1")
    suspend fun openWindow(): SummaryWindowEntity?

    @Query("SELECT * FROM summary_window WHERE status = 'closed' ORDER BY window_end ASC")
    suspend fun closedWindows(): List<SummaryWindowEntity>

    @Query("SELECT * FROM summary_window ORDER BY window_end DESC")
    fun observeAll(): Flow<List<SummaryWindowEntity>>

    @Query("UPDATE summary_window SET status = :status WHERE id = :id")
    suspend fun setStatus(id: String, status: String)

    @Query("UPDATE summary_window SET message_count = message_count + 1, last_message_at = :now WHERE id = :id")
    suspend fun touch(id: String, now: Long)

    @Query("DELETE FROM summary_window")
    suspend fun clear()
}

@Dao
interface SummaryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(summary: SummaryEntity)

    @Query("SELECT * FROM summary WHERE window_id = :windowId")
    suspend fun byWindow(windowId: String): SummaryEntity?

    @Query("SELECT * FROM summary ORDER BY window_end DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<SummaryEntity>

    @Query("SELECT * FROM summary ORDER BY window_end ASC")
    suspend fun all(): List<SummaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SummaryEntity>)

    @Query("SELECT * FROM summary ORDER BY window_end DESC")
    fun observeAll(): Flow<List<SummaryEntity>>

    @Query("SELECT * FROM summary WHERE window_end > :from AND window_end <= :to ORDER BY window_end ASC")
    suspend fun between(from: Long, to: Long): List<SummaryEntity>

    @Query("SELECT * FROM summary WHERE summary_text LIKE '%' || :query || '%' ORDER BY window_end DESC LIMIT :limit")
    suspend fun search(query: String, limit: Int): List<SummaryEntity>

    @Query("DELETE FROM summary")
    suspend fun clear()
}

@Dao
interface FactDao {
    @Insert
    suspend fun insert(fact: FactEntity): Long

    @Update
    suspend fun update(fact: FactEntity)

    @Query("SELECT * FROM fact WHERE id = :id")
    suspend fun byId(id: Long): FactEntity?

    @Query("DELETE FROM fact WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM fact WHERE status = 'active' AND (expires_at IS NULL OR expires_at > :now) ORDER BY last_confirmed_at DESC LIMIT :limit")
    suspend fun active(now: Long, limit: Int): List<FactEntity>

    @Query("SELECT * FROM fact ORDER BY last_confirmed_at DESC")
    fun observeAll(): Flow<List<FactEntity>>

    @Query("SELECT * FROM fact ORDER BY id ASC")
    suspend fun all(): List<FactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<FactEntity>)

    @Query("SELECT * FROM fact WHERE subject = :subject AND predicate = :predicate AND status = 'active'")
    suspend fun activeByKey(subject: String, predicate: String): List<FactEntity>

    @Query(
        "SELECT * FROM fact WHERE status = 'active' AND (expires_at IS NULL OR expires_at > :now) AND " +
            "(subject LIKE '%' || :query || '%' OR predicate LIKE '%' || :query || '%' OR " +
            "`object` LIKE '%' || :query || '%') ORDER BY last_confirmed_at DESC LIMIT :limit"
    )
    suspend fun search(query: String, now: Long, limit: Int): List<FactEntity>

    @Query("DELETE FROM fact WHERE source_message_id = :messageId")
    suspend fun deleteBySourceMessage(messageId: Long)

    @Query("DELETE FROM fact")
    suspend fun clear()
}
