package com.joking.jstudio_app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScreenSkillDao {

    @Query("SELECT * FROM screen_skills ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ScreenSkillEntity>>

    @Query("SELECT COUNT(*) FROM screen_skills")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM screen_skills ORDER BY updatedAt DESC")
    suspend fun getAll(): List<ScreenSkillEntity>

    @Query("SELECT * FROM screen_skills WHERE id = :id")
    suspend fun getById(id: String): ScreenSkillEntity?

    @Query(
        "SELECT * FROM screen_skills WHERE goal = :goal AND " +
            "((:packageName IS NOT NULL AND packageName = :packageName) OR " +
            "(:packageName IS NULL AND appLabel = :appLabel)) LIMIT 1",
    )
    suspend fun findSame(goal: String, packageName: String?, appLabel: String): ScreenSkillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(skill: ScreenSkillEntity)

    @Query("UPDATE screen_skills SET useCount = useCount + 1, lastUsedAt = :at WHERE id = :id")
    suspend fun markUsed(id: String, at: Long)

    @Query("DELETE FROM screen_skills WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM screen_skills")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM screen_skills")
    suspend fun count(): Int

    @Query(
        "DELETE FROM screen_skills WHERE id NOT IN " +
            "(SELECT id FROM screen_skills ORDER BY updatedAt DESC LIMIT :keep)",
    )
    suspend fun prune(keep: Int)
}
