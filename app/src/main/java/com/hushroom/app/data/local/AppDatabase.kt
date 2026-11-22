package com.hushroom.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.hushroom.app.data.local.dao.MessageDao
import com.hushroom.app.data.local.entity.ConversationCursorEntity
import com.hushroom.app.data.local.entity.MessageEntity
import com.hushroom.app.data.local.entity.MessageReceiptEntity

@Database(
    entities = [
        MessageEntity::class,
        MessageReceiptEntity::class,
        ConversationCursorEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun messageDao(): MessageDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "hushroom_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
