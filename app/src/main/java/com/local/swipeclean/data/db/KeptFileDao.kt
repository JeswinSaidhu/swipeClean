package com.local.swipeclean.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface KeptFileDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: KeptFileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<KeptFileEntity>)

    @Query("SELECT * FROM kept_files WHERE absolutePath = :absolutePath LIMIT 1")
    suspend fun getByPath(absolutePath: String): KeptFileEntity?

    @Query("SELECT * FROM kept_files WHERE folderPath = :folderPath")
    suspend fun getByFolder(folderPath: String): List<KeptFileEntity>

    @Query("DELETE FROM kept_files WHERE absolutePath = :absolutePath")
    suspend fun deleteByPath(absolutePath: String)

    @Query("DELETE FROM kept_files WHERE folderPath = :folderPath")
    suspend fun deleteByFolder(folderPath: String): Int

    @Query("SELECT COUNT(*) FROM kept_files WHERE folderPath = :folderPath")
    suspend fun countByFolder(folderPath: String): Int
}
