package com.example.kasir.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LocalTransactionEntity::class,
        LocalMenuItemEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class JudesKasirDatabase : RoomDatabase() {
    abstract fun localTransactionDao(): LocalTransactionDao

    companion object {
        private const val DB_NAME = "judes_kasir_local.db"

        @Volatile
        private var INSTANCE: JudesKasirDatabase? = null

        fun getInstance(context: Context): JudesKasirDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JudesKasirDatabase::class.java,
                    DB_NAME
                ).build().also { INSTANCE = it }
            }
        }
    }
}
