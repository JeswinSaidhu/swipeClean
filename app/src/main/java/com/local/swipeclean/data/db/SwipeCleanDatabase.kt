package com.local.swipeclean.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [KeptFileEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SwipeCleanDatabase : RoomDatabase() {
    abstract fun keptFileDao(): KeptFileDao

    companion object {
        fun create(context: Context): SwipeCleanDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                SwipeCleanDatabase::class.java,
                "swipeclean.db"
            ).build()
        }
    }
}
