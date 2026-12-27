package com.cursedarmy.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao interface VmDao {
    @Query("SELECT * FROM vm_profiles ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<VmProfile>>
    @Query("SELECT * FROM vm_profiles WHERE id=:id")
    suspend fun get(id: String): VmProfile?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: VmProfile)
    @Delete suspend fun delete(profile: VmProfile)
    @Update suspend fun update(profile: VmProfile)
}
