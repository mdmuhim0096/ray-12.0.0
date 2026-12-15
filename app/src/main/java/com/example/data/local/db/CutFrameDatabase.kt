package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ProjectEntity::class, MediaAssetEntity::class],
    version = 1,
    exportSchema = false
)
abstract class CutFrameDatabase : RoomDatabase() {

    abstract fun projectDao(): ProjectDao

    companion object {
        @Volatile
        private var INSTANCE: CutFrameDatabase? = null

        fun getInstance(context: Context): CutFrameDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CutFrameDatabase::class.java,
                    "cutframe_studio.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
