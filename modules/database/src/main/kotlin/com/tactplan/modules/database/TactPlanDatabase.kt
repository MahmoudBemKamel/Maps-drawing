package com.tactplan.modules.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.tactplan.modules.database.dao.*
import com.tactplan.modules.database.entities.*

@Database(
    entities = [
        ProjectEntity::class,
        LayerEntity::class,
        ElementEntity::class,
        CustomSymbolEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(TactPlanTypeConverters::class)
abstract class TactPlanDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun layerDao(): LayerDao
    abstract fun elementDao(): ElementDao
    abstract fun customSymbolDao(): CustomSymbolDao

    companion object {
        @Volatile
        private var INSTANCE: TactPlanDatabase? = null

        fun getInstance(context: Context): TactPlanDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TactPlanDatabase::class.java,
                    "tactplan_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
