package com.local.swipeclean.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "kept_files",
    indices = [Index(value = ["folderPath"])]
)
data class KeptFileEntity(
    @PrimaryKey
    val absolutePath: String,
    val folderPath: String,
    val lastModified: Long,
    val sizeBytes: Long,
    val keptAtEpochMs: Long
)
